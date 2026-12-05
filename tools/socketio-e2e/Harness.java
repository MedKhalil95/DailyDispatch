import com.dailydispatch.dispatch.realtime.SocketIoHub;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Minimal HTTP + RFC6455 server so the real socket.io-client can talk to SocketIoHub. */
public class Harness {
    static final SocketIoHub hub = new SocketIoHub(1000, 2000);

    public static void main(String[] args) throws Exception {
        ServerSocket server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        System.out.println("PORT " + server.getLocalPort());
        System.out.flush();
        Thread.ofVirtual().start(() -> {
            try { while (true) { Socket s = server.accept(); Thread.ofVirtual().start(() -> handle(s)); } } catch (IOException ignored) {}
        });

        // wait for a client, then broadcast across several heartbeat intervals
        long t0 = System.currentTimeMillis();
        while (hub.connectionCount() == 0 && System.currentTimeMillis() - t0 < 8000) Thread.sleep(50);
        Thread.sleep(500);
        hub.broadcast("task_created", "{\"id\":1,\"person_name\":\"أحمد\"}");
        Thread.sleep(2500);   // > 2 ping intervals: client must have answered pings to still be here
        hub.broadcast("task_updated", "{\"id\":1,\"status\":\"done\"}");
        Thread.sleep(2500);
        hub.broadcast("locations_changed", "{\"id\":9,\"name\":\"The Residence Tunis\",\"lat\":36.9,\"lng\":10.3}");
        Thread.sleep(1500);
        System.out.println("CONNECTIONS_AT_END " + hub.connectionCount());
        hub.close();
        System.exit(0);
    }

    static void handle(Socket s) {
        try (s) {
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            String requestLine = readLine(in);
            if (requestLine == null) return;
            Map<String, String> h = new HashMap<>();
            for (String l; (l = readLine(in)) != null && !l.isEmpty(); ) {
                int i = l.indexOf(':');
                h.put(l.substring(0, i).trim().toLowerCase(), l.substring(i + 1).trim());
            }
            String[] parts = requestLine.split(" ");
            String method = parts[0], target = parts[1];
            Map<String, String> q = new HashMap<>();
            int qi = target.indexOf('?');
            if (qi >= 0) for (String kv : target.substring(qi + 1).split("&")) { String[] p = kv.split("=", 2); q.put(p[0], p.length > 1 ? URLDecoder.decode(p[1], StandardCharsets.UTF_8) : ""); }

            if ("websocket".equalsIgnoreCase(h.get("upgrade"))) { websocket(s, in, out, h); return; }

            // ---- long-polling, same routing as SocketIoPollingController
            String body = method.equals("POST") ? new String(in.readNBytes(Integer.parseInt(h.getOrDefault("content-length", "0"))), StandardCharsets.UTF_8) : null;
            String sid = q.get("sid");
            int status = 200; String resp;
            if (method.equals("GET")) {
                if (sid == null || sid.isBlank()) resp = hub.openPolling();
                else { resp = hub.poll(sid); if (resp == null) { status = 400; resp = "{\"code\":1,\"message\":\"Session ID unknown\"}"; } }
            } else {
                if (sid == null || !hub.receivePolling(sid, body)) { status = 400; resp = "{\"code\":1,\"message\":\"Session ID unknown\"}"; } else resp = "ok";
            }
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            out.write(("HTTP/1.1 " + status + (status == 200 ? " OK" : " Bad Request") + "\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(bytes); out.flush();
        } catch (Exception e) { /* connection ended */ }
    }

    static void websocket(Socket s, InputStream in, OutputStream out, Map<String, String> h) throws Exception {
        String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                .digest((h.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.UTF_8)));
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        String[] sidRef = new String[1];
        sidRef[0] = hub.openWebSocket(new SocketIoHub.PacketSink() {
            public boolean isOpen() { return !s.isClosed(); }
            public void send(String packet) throws IOException { synchronized (out) { writeFrame(out, packet); } }
            public void close() { try { s.close(); } catch (IOException ignored) {} }
        });
        try {
            while (true) {
                int b0 = in.read(); if (b0 < 0) break;
                int opcode = b0 & 0x0f;
                int b1 = in.read(); boolean masked = (b1 & 0x80) != 0; long len = b1 & 0x7f;
                if (len == 126) len = (in.read() << 8) | in.read();
                else if (len == 127) { len = 0; for (int i = 0; i < 8; i++) len = (len << 8) | in.read(); }
                byte[] mask = masked ? in.readNBytes(4) : new byte[4];
                byte[] payload = in.readNBytes((int) len);
                if (masked) for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i % 4];
                if (opcode == 8) break;
                if (opcode == 1) hub.receiveWebSocket(sidRef[0], new String(payload, StandardCharsets.UTF_8));
            }
        } finally { hub.closeWebSocket(sidRef[0]); }
    }

    static void writeFrame(OutputStream out, String text) throws IOException {
        byte[] p = text.getBytes(StandardCharsets.UTF_8);
        out.write(0x81);
        if (p.length < 126) out.write(p.length);
        else if (p.length < 65536) { out.write(126); out.write(p.length >> 8); out.write(p.length & 0xff); }
        else { out.write(127); for (int i = 7; i >= 0; i--) out.write((int) ((long) p.length >> (8 * i)) & 0xff); }
        out.write(p); out.flush();
    }

    static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int c; (c = in.read()) >= 0; ) { if (c == '\n') break; if (c != '\r') sb.append((char) c); }
        return sb.length() == 0 && false ? null : sb.toString();
    }
}
