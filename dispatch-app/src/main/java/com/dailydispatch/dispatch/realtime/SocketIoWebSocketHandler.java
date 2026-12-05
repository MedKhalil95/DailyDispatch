package com.dailydispatch.dispatch.realtime;

import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** Adapts Spring's WebSocket API to {@link SocketIoHub}. */
@Component
public class SocketIoWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(SocketIoWebSocketHandler.class);
    private static final String SID = "sio.sid";

    private final SocketIoHub hub;

    public SocketIoWebSocketHandler(SocketIoHub hub) {
        this.hub = hub;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String sid = hub.openWebSocket(new SocketIoHub.PacketSink() {
            @Override
            public boolean isOpen() {
                return session.isOpen();
            }

            @Override
            public void send(String packet) throws IOException {
                session.sendMessage(new TextMessage(packet));
            }

            @Override
            public void close() {
                try {
                    session.close(CloseStatus.NORMAL);
                } catch (IOException ignored) {
                    // already gone
                }
            }
        });
        session.getAttributes().put(SID, sid);
        log.debug("Socket.IO client connected over WebSocket ({})", sid);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Object sid = session.getAttributes().get(SID);
        if (sid != null) hub.receiveWebSocket(sid.toString(), message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object sid = session.getAttributes().get(SID);
        if (sid != null) hub.closeWebSocket(sid.toString());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Object sid = session.getAttributes().get(SID);
        if (sid != null) hub.closeWebSocket(sid.toString());
    }
}
