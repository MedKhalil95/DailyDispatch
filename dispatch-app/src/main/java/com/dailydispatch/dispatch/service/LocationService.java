package com.dailydispatch.dispatch.service;

import com.dailydispatch.dispatch.config.DispatchProperties;
import com.dailydispatch.dispatch.domain.LocationEntity;
import com.dailydispatch.dispatch.domain.LocationRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class LocationService {

    public record AddResult(LocationEntity location, boolean created) {}

    private final LocationRepository repo;
    private final DispatchProperties props;

    public LocationService(LocationRepository repo, DispatchProperties props) {
        this.repo = repo;
        this.props = props;
    }

    public List<LocationEntity> list() {
        return repo.findAll(Sort.by("name"));
    }

    public Optional<LocationEntity> findByName(String name) {
        return repo.findByNameKey(LocationEntity.keyOf(name));
    }

    /** {lat, lng} of the agency, falling back to central Tunis if it was deleted. */
    public double[] agencyCoordinates() {
        return findByName(props.agencyLocationName())
                .map(l -> new double[] {l.getLat(), l.getLng()})
                .orElse(new double[] {DispatchProperties.DEFAULT_AGENCY_LAT, DispatchProperties.DEFAULT_AGENCY_LNG});
    }

    /**
     * Adds a location. With {@code upsert}, naming an existing place (any capitalisation)
     * just returns it instead of failing. Deliberately not @Transactional: a unique-index
     * race must be caught here, outside the failed save's own transaction.
     */
    public AddResult add(String rawName, Double lat, Double lng, boolean upsert) {
        String missing = "name, lat and lng are required";
        String name = TaskRules.requiredText(rawName, missing, 200);
        TaskRules.requireCoordinates(lat, lng, missing);

        Optional<LocationEntity> existing = findByName(name);
        if (existing.isPresent()) return duplicate(existing.get(), upsert);

        try {
            return new AddResult(repo.saveAndFlush(new LocationEntity(name, lat, lng)), true);
        } catch (DataIntegrityViolationException race) {
            return findByName(name)
                    .map(e -> duplicate(e, upsert))
                    .orElseThrow(() -> race);
        }
    }

    private static AddResult duplicate(LocationEntity existing, boolean upsert) {
        if (upsert) return new AddResult(existing, false);
        throw ApiException.conflict("A location with that name already exists");
    }
}
