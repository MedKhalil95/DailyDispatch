package com.dailydispatch.dispatch.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SocketIoHubTest {

    private final SocketIoHub hub = new SocketIoHub(200, 200);

    @AfterEach
    void tearDown() {
        hub.close();
    }

    /** Collects what the hub writes to a "WebSocket". */
    private static final class RecordingSink implements SocketIoHub.PacketSink {
        final List<String> packets = new CopyOnWriteArrayList<>();
        final AtomicBoolean open = new AtomicBoolean(true);
        final AtomicBoolean closed = new AtomicBoolean(false);

        @Override public boolean isOpen() { return open.get(); }
        @Override public void send(String packet) throws IOException { packets.add(packet); }
        @Override public void close() { open.set(false); closed.set(true); }
    }

    private static String sidOf(String openPacket) {
        int start = openPacket.indexOf("\"sid\":\"") + 7;
        return openPacket.substring(start, openPacket.indexOf('"', start));
    }

    private static void awaitSize(List<String> list, int n) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (list.size() < n && System.currentTimeMillis() < deadline) Thread.sleep(10);
        assertTrue(list.size() >= n, "expected " + n + " packets but got " + list);
    }

    @Test
    void openPacketAdvertisesHeartbeatAndNoUpgrades() {
        String open = hub.openPolling();
        assertTrue(open.startsWith("0{"), open);
        assertTrue(open.contains("\"upgrades\":[]"), open);
        assertTrue(open.contains("\"pingInterval\":200"), open);
        assertEquals(1, hub.connectionCount());
    }

    @Test
    void pollingClientConnectsAndReceivesBroadcasts() throws Exception {
        String sid = sidOf(hub.openPolling());

        assertTrue(hub.receivePolling(sid, "40"));
        String ack = hub.poll(sid);
        assertTrue(ack.startsWith("40{\"sid\":\""), ack);

        hub.broadcast("task_created", "{\"id\":7}");
        assertEquals("42[\"task_created\",{\"id\":7}]", hub.poll(sid));
    }

    @Test
    void nothingIsDeliveredBeforeTheNamespaceConnect() throws Exception {
        String sid = sidOf(hub.openPolling());
        hub.broadcast("task_created", "{}");
        assertEquals("2", hub.poll(sid)); // only the keep-alive ping after the wait
    }

    @Test
    void queuedPacketsAreBatchedWithRecordSeparators() throws Exception {
        String sid = sidOf(hub.openPolling());
        hub.receivePolling(sid, "40");
        hub.broadcast("a", "1");
        hub.broadcast("b", "2");
        String body = hub.poll(sid);
        String[] parts = body.split("\u001e");
        assertEquals(3, parts.length, body); // connect ack + two events
        assertEquals("42[\"a\",1]", parts[1]);
        assertEquals("42[\"b\",2]", parts[2]);
    }

    @Test
    void unknownSessionsAreRejected() throws Exception {
        assertNull(hub.poll("nope"));
        assertFalse(hub.receivePolling("nope", "40"));
    }

    @Test
    void idlePollGetsAPingAsKeepAlive() throws Exception {
        String sid = sidOf(hub.openPolling());
        assertEquals("2", hub.poll(sid));
    }

    @Test
    void webSocketClientGetsOpenAckAndOrderedBroadcasts() throws Exception {
        RecordingSink sink = new RecordingSink();
        String sid = hub.openWebSocket(sink);
        awaitSize(sink.packets, 1);
        assertTrue(sink.packets.get(0).startsWith("0{"), sink.packets.toString());

        hub.receiveWebSocket(sid, "40");
        awaitSize(sink.packets, 2);
        assertTrue(sink.packets.get(1).startsWith("40{"));

        hub.broadcast("one", "1");
        hub.broadcast("two", "2");
        hub.broadcast("three", "3");
        awaitSize(sink.packets, 5);
        assertEquals("42[\"one\",1]", sink.packets.get(2));
        assertEquals("42[\"two\",2]", sink.packets.get(3));
        assertEquals("42[\"three\",3]", sink.packets.get(4));
    }

    @Test
    void closingAWebSocketRemovesItAndClosesTheSink() throws Exception {
        RecordingSink sink = new RecordingSink();
        String sid = hub.openWebSocket(sink);
        awaitSize(sink.packets, 1);
        assertEquals(1, hub.connectionCount());

        hub.closeWebSocket(sid);
        assertEquals(0, hub.connectionCount());
        assertTrue(sink.closed.get());
    }

    @Test
    void aClientThatNeverDrainsIsDroppedInsteadOfBlockingBroadcasts() throws Exception {
        String sid = sidOf(hub.openPolling());
        hub.receivePolling(sid, "40");
        for (int i = 0; i < 1100; i++) hub.broadcast("e", String.valueOf(i));
        assertEquals(0, hub.connectionCount());
        assertNull(hub.poll(sid));
    }

    @Test
    void silentPollingClientsAreSweptAfterTheHeartbeatDeadline() throws Exception {
        hub.openPolling();
        assertEquals(1, hub.connectionCount());
        long deadline = System.currentTimeMillis() + 3000;
        while (hub.connectionCount() > 0 && System.currentTimeMillis() < deadline) Thread.sleep(20);
        assertEquals(0, hub.connectionCount());
    }

    @Test
    void webSocketReceivesPingsOnTheHeartbeat() throws Exception {
        RecordingSink sink = new RecordingSink();
        String sid = hub.openWebSocket(sink);
        hub.receiveWebSocket(sid, "40");
        long deadline = System.currentTimeMillis() + 3000;
        while (!sink.packets.contains("2") && System.currentTimeMillis() < deadline) {
            hub.receiveWebSocket(sid, "3"); // keep it alive while we wait for a ping
            Thread.sleep(20);
        }
        assertTrue(sink.packets.contains("2"), sink.packets.toString());
        assertNotNull(sid);
    }
}
