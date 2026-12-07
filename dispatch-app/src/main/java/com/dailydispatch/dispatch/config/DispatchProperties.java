package com.dailydispatch.dispatch.config;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under the {@code dispatch.*} prefix. */
@ConfigurationProperties(prefix = "dispatch")
public record DispatchProperties(
        /** "Today" is computed in this zone (containers default to UTC, which is wrong near midnight in Tunisia). */
        @DefaultValue("Africa/Tunis") ZoneId timezone,
        @DefaultValue("CMAI Tunisia (Agency)") String agencyLocationName,
        /** Comma-separated extra origins allowed to open the realtime WebSocket (same-origin is always allowed). */
        @DefaultValue("") String allowedOrigins,
        /** Optional path to the old .NET {@code dispatch-data.json}; imported once if the tasks table is empty. */
        @DefaultValue("") String legacyImportFile,
        @DefaultValue Auth auth,
        @DefaultValue Geocoding geocoding) {

    public static final double DEFAULT_AGENCY_LAT = 36.8065;
    public static final double DEFAULT_AGENCY_LNG = 10.1815;

    public record Auth(
            /** "remote" = separate auth-service (default); "local" = accounts in this app's own database. */
            @DefaultValue("remote") String mode,
            @DefaultValue Local local,
            @DefaultValue("http://localhost:5087") String baseUrl,
            @DefaultValue("") String serviceToken,
            @DefaultValue("3s") Duration connectTimeout,
            @DefaultValue("5s") Duration readTimeout,
            @DefaultValue("2m") Duration refreshInterval) {}

    /**
     * Settings for {@code mode=local}.
     *
     * @param bcryptStrength 10 keeps sign-in snappy on tiny CPUs (each +1 doubles the cost)
     * @param passwords      username → password, applied on EVERY start: a new account gets it,
     *                       an existing one is updated if it differs. Accounts without an entry
     *                       get a random password (printed once) when first created.
     */
    public record Local(
            @DefaultValue("10") int bcryptStrength,
            @DefaultValue("5") int maxAttempts,
            @DefaultValue("60s") Duration lockoutWindow,
            @DefaultValue Map<String, String> passwords) {}

    public record Geocoding(
            @DefaultValue("https://nominatim.openstreetmap.org") String baseUrl,
            @DefaultValue("DailyDispatch/1.0 (internal dispatch tool)") String userAgent,
            /** Restricts results to these countries (ISO 3166-1 alpha-2, comma-separated). Blank = worldwide. */
            @DefaultValue("tn") String countryCodes,
            @DefaultValue("5s") Duration timeout) {}
}
