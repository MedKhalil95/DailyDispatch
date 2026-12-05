package com.dailydispatch.dispatch.realtime;

import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP long-polling transport (the browser falls back to it when a WebSocket
 * can't be opened). Only {@code transport=polling} requests land here, so
 * WebSocket upgrades fall through to the handler registered in SocketIoConfig.
 *
 * <p>A poll holds its request open for up to one ping interval; with
 * {@code spring.threads.virtual.enabled=true} that costs a virtual thread, not a pool thread.
 */
@RestController
public class SocketIoPollingController {

    private static final MediaType TEXT_UTF8 = new MediaType("text", "plain", StandardCharsets.UTF_8);

    private final SocketIoHub hub;

    public SocketIoPollingController(SocketIoHub hub) {
        this.hub = hub;
    }

    @GetMapping(path = {"/socket.io/", "/socket.io"}, params = "transport=polling")
    public ResponseEntity<String> poll(@RequestParam(name = "sid", required = false) String sid)
            throws InterruptedException {
        if (sid == null || sid.isBlank()) return text(hub.openPolling());
        String body = hub.poll(sid);
        return body == null ? unknownSession() : text(body);
    }

    @PostMapping(path = {"/socket.io/", "/socket.io"}, params = "transport=polling")
    public ResponseEntity<String> receive(@RequestParam(name = "sid", required = false) String sid,
                                          @RequestBody(required = false) String body) {
        if (sid == null || !hub.receivePolling(sid, body)) return unknownSession();
        return text("ok");
    }

    private static ResponseEntity<String> text(String body) {
        return ResponseEntity.ok().contentType(TEXT_UTF8).cacheControl(CacheControl.noStore()).body(body);
    }

    private static ResponseEntity<String> unknownSession() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"code\":1,\"message\":\"Session ID unknown\"}");
    }
}
