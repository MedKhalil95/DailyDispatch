package com.dailydispatch.dispatch.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Pushes an event (task_created, task_updated, ...) to every connected browser. */
@Component
public class RealtimeEvents {

    private static final Logger log = LoggerFactory.getLogger(RealtimeEvents.class);

    private final SocketIoHub hub;
    private final ObjectMapper mapper;

    public RealtimeEvents(SocketIoHub hub, ObjectMapper mapper) {
        this.hub = hub;
        this.mapper = mapper;
    }

    public void broadcast(String event, Object payload) {
        try {
            hub.broadcast(event, mapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            log.error("Could not serialise realtime event {}", event, e);
        }
    }
}
