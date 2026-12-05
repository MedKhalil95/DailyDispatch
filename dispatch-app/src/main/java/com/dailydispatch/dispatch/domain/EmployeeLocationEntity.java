package com.dailydispatch.dispatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Latest live GPS fix for an employee; the row is deleted when they sign out. */
@Entity
@Table(name = "employee_locations")
public class EmployeeLocationEntity {

    @Id
    @Column(length = 64)
    private String username;

    @Column(nullable = false)
    private double lat;

    @Column(nullable = false)
    private double lng;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EmployeeLocationEntity() {}

    public EmployeeLocationEntity(String username, double lat, double lng, Instant updatedAt) {
        this.username = username;
        this.lat = lat;
        this.lng = lng;
        this.updatedAt = updatedAt;
    }

    public String getUsername() { return username; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public Instant getUpdatedAt() { return updatedAt; }
}
