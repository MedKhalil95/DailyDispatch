package com.dailydispatch.dispatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.util.Locale;

@Entity
@Table(name = "locations")
public class LocationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    /** Lower-cased name; a unique index on it makes "Residence" and "residence" the same place. */
    @Column(name = "name_key", nullable = false, length = 200)
    private String nameKey;

    @Column(nullable = false)
    private double lat;

    @Column(nullable = false)
    private double lng;

    protected LocationEntity() {}

    public LocationEntity(String name, double lat, double lng) {
        this.name = name;
        this.lat = lat;
        this.lng = lng;
        this.nameKey = keyOf(name);
    }

    public static String keyOf(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    @PrePersist
    @PreUpdate
    void syncKey() {
        this.nameKey = keyOf(name);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
}
