package com.dailydispatch.dispatch.realtime;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Just enough of Engine.IO v4 / Socket.IO v4 to keep the unmodified browser
 * {@code socket.io-client} working: connect, heartbeat, and server-to-client
 * broadcast over WebSocket and HTTP long-polling. The frontend only ever
 * listens (it never emits), so client events are not dispatched.
 *
 * <p>Framework-free on purpose (plain JDK): the Spring classes in this
 * package only adapt servlet/WebSocket I/O to it, and it can be unit-tested
 * and exercised with the real client without starting Spring.
 *
 * <p>Every connection has a bounded outbox. WebSocket connections drain it
 * on a dedicated virtual thread, polling connections drain it per request —
 * so a slow client can never stall a broadcast, and each client sees events
 * in order. A client whose outbox overflows is dropped (it reconnects).
 *
 * <p>Not implemented (not needed here): the polling→WebSocket upgrade probe
 * (no upgrades are advertised) and non-default namespaces.
 */
public final class SocketIoHub implements AutoCloseable {

    /** Where a WebSocket connection's packets go. */
    public interface PacketSink {
        boolean isOpen();

        void send(String packet) throws IOException;

        void close();
    }

    private static final int OUTBOX_CAPACITY = 1000;
    private static final char RECORD_SEPARATOR = '\u001e';
    private static final String PING = "2";

    private static final class Connection {
        final String sid;
        final PacketSink sink; // null for HTTP long-polling
        final LinkedBlockingQueue<String> outbox = new LinkedBlockingQueue<>(OUTBOX_CAPACITY);
        volatile boolean namespaceConnected;
        volatile boolean pollActive;
        volatile long lastSeenMs = System.currentTimeMillis();
        volatile Thread writer;

        Connection(String sid, PacketSink sink) {
            this.sid = sid;
            this.sink = sink;
        }
    }

    private final long pingIntervalMs;
    private final long pingTimeoutMs;
    private final ConcurrentMap<String, Connection> connections = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler;

    public SocketIoHub() {
        this(25_000, 20_000);
    }

    public SocketIoHub(long pingIntervalMs, long pingTimeoutMs) {
        this.pingIntervalMs = pingIntervalMs;
        this.pingTimeoutMs = pingTimeoutMs;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "socketio-heartbeat");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(this::heartbeat, pingIntervalMs, pingIntervalMs, TimeUnit.MILLISECONDS);
    }

    public int connectionCount() {
        return connections.size();
    }

    // ------------------------------------------------------------- packets

    private static String newSid() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String openPacket(String sid) {
        return "0{\"sid\":\"" + sid + "\",\"upgrades\":[],\"pingInterval\":" + pingIntervalMs
                + ",\"pingTimeout\":" + pingTimeoutMs + ",\"maxPayload\":1000000}";
    }

    private static String connectAckPacket(String sid) {
        return "40{\"sid\":\"" + sid + "\"}";
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    // --------------------------------------------------------- long-polling

    /** First request of a polling client (no sid yet): registers it and returns the Engine.IO OPEN packet. */
    public String openPolling() {
        String sid = newSid();
        connections.put(sid, new Connection(sid, null));
        return openPacket(sid);
    }

    /**
     * Long-poll: waits up to one ping interval for queued packets and returns them
     * (a bare ping if none arrived, as a keep-alive).
     *
     * @return the response body, or {@code null} if the sid is unknown
     */
    public String poll(String sid) throws InterruptedException {
        Connection conn = connections.get(sid);
        if (conn == null || conn.sink != null) return null;

        conn.pollActive = true;
        try {
            String first = conn.outbox.poll(pingIntervalMs, TimeUnit.MILLISECONDS);
            List<String> packets = new ArrayList<>();
            packets.add(first == null ? PING : first);
            conn.outbox.drainTo(packets);
            return String.join(String.valueOf(RECORD_SEPARATOR), packets);
        } finally {
            conn.pollActive = false;
            conn.lastSeenMs = System.currentTimeMillis();
        }
    }

    /** @return false if the sid is unknown */
    public boolean receivePolling(String sid, String body) {
        Connection conn = connections.get(sid);
        if (conn == null || conn.sink != null) return false;
        if (body != null) {
            for (String packet : body.split(String.valueOf(RECORD_SEPARATOR))) {
                if (!packet.isEmpty()) handleIncoming(conn, packet);
            }
        }
        return true;
    }

    // ------------------------------------------------------------ websocket

    /** Registers a WebSocket client and queues the OPEN packet; returns its sid. */
    public String openWebSocket(PacketSink sink) {
        String sid = newSid();
        Connection conn = new Connection(sid, sink);
        connections.put(sid, conn);
        conn.outbox.offer(openPacket(sid));
        conn.writer = Thread.ofVirtual().name("sio-writer-" + sid).start(() -> writeLoop(conn));
        return sid;
    }

    public void receiveWebSocket(String sid, String text) {
        Connection conn = connections.get(sid);
        if (conn != null) handleIncoming(conn, text);
    }

    public void closeWebSocket(String sid) {
        Connection conn = connections.get(sid);
        if (conn != null) remove(conn);
    }

    private void writeLoop(Connection conn) {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                String packet = conn.outbox.take();
                if (!conn.sink.isOpen()) break;
                conn.sink.send(packet);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            // client went away mid-write — fall through to cleanup
        } finally {
            remove(conn);
        }
    }

    // -------------------------------------------------------------- shared

    private void handleIncoming(Connection conn, String text) {
        conn.lastSeenMs = System.currentTimeMillis();
        if (text.isEmpty()) return;

        char engineType = text.charAt(0);
        if (engineType == '1') { // Engine.IO close
            remove(conn);
        } else if (engineType == '4' && text.length() > 1) { // Engine.IO message → Socket.IO packet
            char socketType = text.charAt(1);
            if (socketType == '0') { // CONNECT to the default namespace
                conn.namespaceConnected = true;
                enqueue(conn, connectAckPacket(conn.sid));
            } else if (socketType == '1') { // DISCONNECT
                conn.namespaceConnected = false;
            }
        }
        // '3' (pong) and anything else: the lastSeen bump above is all that's needed.
    }

    private void enqueue(Connection conn, String packet) {
        if (!conn.outbox.offer(packet)) remove(conn); // client isn't draining — drop it, it will reconnect
    }

    private void remove(Connection conn) {
        if (!connections.remove(conn.sid, conn)) return;
        if (conn.sink != null) {
            Thread writer = conn.writer;
            if (writer != null) writer.interrupt();
            try {
                conn.sink.close();
            } catch (RuntimeException ignored) {
                // best effort
            }
        }
    }

    private void heartbeat() {
        long now = System.currentTimeMillis();
        long deadAfter = pingIntervalMs + pingTimeoutMs;
        for (Connection conn : connections.values()) {
            if (conn.pollActive) continue;
            if (now - conn.lastSeenMs > deadAfter) {
                remove(conn);
            } else if (conn.sink != null) {
                enqueue(conn, PING); // polling clients get theirs as the long-poll timeout response
            }
        }
    }

    // ------------------------------------------------------------ broadcast

    /**
     * Sends {@code event} with an already-serialised JSON payload to every connected
     * client (the equivalent of {@code io.emit(event, payload)}).
     */
    public void broadcast(String eventName, String payloadJson) {
        String packet = "42[" + quote(eventName) + "," + payloadJson + "]";
        for (Connection conn : connections.values()) {
            if (conn.namespaceConnected) enqueue(conn, packet);
        }
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
        for (Connection conn : connections.values()) remove(conn);
    }
}
