package com.dailydispatch.dispatch.web;

import com.dailydispatch.dispatch.realtime.RealtimeEvents;
import com.dailydispatch.dispatch.service.LocationService;
import com.dailydispatch.dispatch.web.Dtos.GeocodeResult;
import com.dailydispatch.dispatch.web.Dtos.LocationDto;
import com.dailydispatch.dispatch.web.Dtos.LocationRequest;
import com.dailydispatch.dispatch.service.GeocodeService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LocationController {

    private final LocationService locations;
    private final GeocodeService geocoder;
    private final DtoMapper mapper;
    private final RealtimeEvents events;

    public LocationController(LocationService locations, GeocodeService geocoder, DtoMapper mapper, RealtimeEvents events) {
        this.locations = locations;
        this.geocoder = geocoder;
        this.mapper = mapper;
        this.events = events;
    }

    @GetMapping("/api/locations")
    public List<LocationDto> list() {
        return locations.list().stream().map(mapper::location).toList();
    }

    @PostMapping("/api/locations")
    public ResponseEntity<LocationDto> add(@RequestBody LocationRequest req) {
        LocationService.AddResult result = locations.add(req.name(), req.lat(), req.lng(), Boolean.TRUE.equals(req.upsert()));
        LocationDto dto = mapper.location(result.location());
        if (!result.created()) return ResponseEntity.ok(dto); // reused an existing place — nothing new to announce
        events.broadcast("locations_changed", dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    /** Hotel / address search used by the manager's destination picker. */
    @GetMapping("/api/geocode")
    public List<GeocodeResult> geocode(@RequestParam(name = "q", defaultValue = "") String q) {
        return geocoder.search(q);
    }
}
