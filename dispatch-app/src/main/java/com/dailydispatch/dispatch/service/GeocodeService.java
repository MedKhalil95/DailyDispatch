package com.dailydispatch.dispatch.service;

import com.dailydispatch.dispatch.config.DispatchProperties;
import com.dailydispatch.dispatch.web.Dtos.GeocodeResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Place search for the manager's destination picker, backed by Nominatim
 * (OpenStreetMap). Results are cached and outbound calls are spaced at least a
 * second apart to respect Nominatim's usage policy; point
 * {@code dispatch.geocoding.base-url} at a self-hosted instance for heavy use.
 */
@Service
public class GeocodeService {

    private static final Logger log = LoggerFactory.getLogger(GeocodeService.class);
    private static final long MIN_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final RestClient client;
    private final DispatchProperties.Geocoding settings;
    private final Cache<String, List<GeocodeResult>> cache = Caffeine.newBuilder()
            .maximumSize(500)
            .expireAfterWrite(Duration.ofHours(6))
            .build();
    private final ReentrantLock throttle = new ReentrantLock();
    private long lastCallNanos = System.nanoTime() - MIN_INTERVAL_NANOS;

    public GeocodeService(@Qualifier("geocodingClient") RestClient client, DispatchProperties props) {
        this.client = client;
        this.settings = props.geocoding();
    }

    public List<GeocodeResult> search(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        if (q.length() < 2 || q.length() > 200) return List.of();

        String key = q.toLowerCase(Locale.ROOT);
        List<GeocodeResult> hit = cache.getIfPresent(key);
        if (hit != null) return hit;

        try {
            awaitSlot();
            String countries = settings.countryCodes() == null ? "" : settings.countryCodes().replace(" ", "");
            JsonNode body = client.get()
                    .uri(b -> {
                        var u = b.path("/search")
                                .queryParam("format", "jsonv2")
                                .queryParam("addressdetails", 1)
                                .queryParam("limit", 6)
                                .queryParam("q", "{q}");
                        if (!countries.isEmpty()) u = u.queryParam("countrycodes", "{cc}");
                        return u.build(Map.of("q", q, "cc", countries));
                    })
                    .retrieve()
                    .body(JsonNode.class);

            List<GeocodeResult> results = parse(body);
            cache.put(key, results);
            return results;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (RestClientException e) {
            log.warn("Geocode search failed for '{}': {}", q, e.getMessage());
            return List.of();
        }
    }

    private void awaitSlot() throws InterruptedException {
        throttle.lockInterruptibly();
        try {
            long wait = MIN_INTERVAL_NANOS - (System.nanoTime() - lastCallNanos);
            if (wait > 0) TimeUnit.NANOSECONDS.sleep(wait);
            lastCallNanos = System.nanoTime();
        } finally {
            throttle.unlock();
        }
    }

    static List<GeocodeResult> parse(JsonNode body) {
        List<GeocodeResult> out = new ArrayList<>();
        if (body == null || !body.isArray()) return out;
        for (JsonNode el : body) {
            try {
                double lat = Double.parseDouble(el.path("lat").asText());
                double lng = Double.parseDouble(el.path("lon").asText());
                out.add(new GeocodeResult(el.path("display_name").asText(""), shortName(el), lat, lng));
            } catch (NumberFormatException ignored) {
                // skip malformed rows
            }
        }
        return out;
    }

    /** The place's own name when Nominatim has one; otherwise the first part of its address. */
    static String shortName(JsonNode el) {
        String name = el.path("name").asText("").trim();
        if (!name.isEmpty()) return name;
        String display = el.path("display_name").asText("");
        int comma = display.indexOf(',');
        return (comma > 0 ? display.substring(0, comma) : display).trim();
    }
}
