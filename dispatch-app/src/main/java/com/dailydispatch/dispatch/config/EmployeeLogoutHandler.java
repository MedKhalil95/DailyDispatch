package com.dailydispatch.dispatch.config;

import com.dailydispatch.dispatch.auth.AppUser;
import com.dailydispatch.dispatch.realtime.RealtimeEvents;
import com.dailydispatch.dispatch.service.TrackingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;

/** When an employee signs out they drop off the live map and revert to "at agency". */
@Component
public class EmployeeLogoutHandler implements LogoutHandler {

    private static final Logger log = LoggerFactory.getLogger(EmployeeLogoutHandler.class);

    private final TrackingService tracking;
    private final RealtimeEvents events;

    public EmployeeLogoutHandler(TrackingService tracking, RealtimeEvents events) {
        this.tracking = tracking;
        this.events = events;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AppUser user) || !user.isEmployee()) return;
        try {
            events.broadcast("employee_location_updated", tracking.clear(user.getUsername()));
        } catch (RuntimeException e) {
            log.warn("Could not clear live location for {} on logout: {}", user.getUsername(), e.getMessage());
        }
    }
}
