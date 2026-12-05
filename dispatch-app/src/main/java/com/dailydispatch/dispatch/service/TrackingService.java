package com.dailydispatch.dispatch.service;

import com.dailydispatch.dispatch.auth.UserDirectory;
import com.dailydispatch.dispatch.domain.EmployeeLocationEntity;
import com.dailydispatch.dispatch.domain.EmployeeLocationRepository;
import com.dailydispatch.dispatch.web.Dtos.EmployeePositionDto;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Live employee GPS positions: a real fix ("online") or the agency default ("at agency"). */
@Service
public class TrackingService {

    private final EmployeeLocationRepository repo;
    private final LocationService locations;
    private final UserDirectory directory;

    public TrackingService(EmployeeLocationRepository repo, LocationService locations, UserDirectory directory) {
        this.repo = repo;
        this.locations = locations;
        this.directory = directory;
    }

    @Transactional
    public EmployeePositionDto record(String username, Double lat, Double lng) {
        TaskRules.requireCoordinates(lat, lng, "lat and lng are required");
        EmployeeLocationEntity saved = repo.save(new EmployeeLocationEntity(username, lat, lng, Instant.now()));
        return online(saved);
    }

    /** Drops the live fix (employee signed out) and returns the "at agency" marker to broadcast. */
    @Transactional
    public EmployeePositionDto clear(String username) {
        if (repo.existsById(username)) repo.deleteById(username);
        return offline(username);
    }

    @Transactional(readOnly = true)
    public List<EmployeePositionDto> allEmployeePositions() {
        Map<String, String> employees = directory.employeeDirectory();
        Map<String, EmployeeLocationEntity> live = repo.findAllById(employees.keySet()).stream()
                .collect(Collectors.toMap(EmployeeLocationEntity::getUsername, e -> e));
        List<EmployeePositionDto> out = new ArrayList<>();
        for (String username : employees.keySet()) {
            EmployeeLocationEntity fix = live.get(username);
            out.add(fix != null ? online(fix) : offline(username));
        }
        return out;
    }

    private EmployeePositionDto online(EmployeeLocationEntity e) {
        return new EmployeePositionDto(e.getUsername(), directory.displayNameFor(e.getUsername()),
                directory.phoneFor(e.getUsername()), e.getLat(), e.getLng(), e.getUpdatedAt().toString(), true);
    }

    private EmployeePositionDto offline(String username) {
        double[] agency = locations.agencyCoordinates();
        return new EmployeePositionDto(username, directory.displayNameFor(username),
                directory.phoneFor(username), agency[0], agency[1], null, false);
    }
}
