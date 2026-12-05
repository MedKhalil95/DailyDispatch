package com.dailydispatch.dispatch.web;

import com.dailydispatch.dispatch.auth.AppUser;
import com.dailydispatch.dispatch.realtime.RealtimeEvents;
import com.dailydispatch.dispatch.service.TrackingService;
import com.dailydispatch.dispatch.web.Dtos.EmployeePositionDto;
import com.dailydispatch.dispatch.web.Dtos.FixRequest;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EmployeeLocationController {

    private final TrackingService tracking;
    private final RealtimeEvents events;

    public EmployeeLocationController(TrackingService tracking, RealtimeEvents events) {
        this.tracking = tracking;
        this.events = events;
    }

    /** Manager + delegation live map. */
    @GetMapping("/api/employee-locations")
    public List<EmployeePositionDto> all() {
        return tracking.allEmployeePositions();
    }

    /** An employee's phone reporting its GPS fix. */
    @PostMapping("/api/my-location")
    public EmployeePositionDto myLocation(@AuthenticationPrincipal AppUser user, @RequestBody FixRequest fix) {
        EmployeePositionDto dto = tracking.record(user.getUsername(), fix.lat(), fix.lng());
        events.broadcast("employee_location_updated", dto);
        return dto;
    }
}
