package com.dailydispatch.dispatch.realtime;

import com.dailydispatch.dispatch.config.DispatchProperties;
import java.util.Arrays;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistration;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class SocketIoConfig implements WebSocketConfigurer {

    private final SocketIoWebSocketHandler handler;
    private final DispatchProperties props;

    public SocketIoConfig(SocketIoWebSocketHandler handler, DispatchProperties props) {
        this.handler = handler;
        this.props = props;
    }

    /** static: the handler (needed to build this config) itself needs the hub, so the hub can't depend on this instance. */
    @Bean(destroyMethod = "close")
    static SocketIoHub socketIoHub() {
        return new SocketIoHub();
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        WebSocketHandlerRegistration registration = registry.addHandler(handler, "/socket.io/", "/socket.io");
        String extra = props.allowedOrigins();
        if (extra != null && !extra.isBlank()) {
            // Same-origin is Spring's default; this only widens it for explicitly listed origins.
            registration.setAllowedOrigins(Arrays.stream(extra.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toArray(String[]::new));
        }
    }
}
