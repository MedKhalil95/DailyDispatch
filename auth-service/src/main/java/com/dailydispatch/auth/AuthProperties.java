package com.dailydispatch.auth;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under the {@code auth.*} prefix.
 *
 * @param serviceToken shared secret DispatchApp must send in {@code X-Service-Token}.
 *                     Blank is allowed only outside the {@code prod} profile.
 */
@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        @DefaultValue("") String serviceToken,
        @DefaultValue Bootstrap bootstrap,
        @DefaultValue Lockout lockout) {

    /**
     * First-start account creation (only runs while the users table is empty).
     *
     * @param useLegacyDefaults dev convenience: use the documented demo passwords
     *                          (Manager@2026, ...). Never enable in production.
     * @param passwords         per-username initial passwords, e.g.
     *                          {@code AUTH_BOOTSTRAP_PASSWORDS_MANAGER=...}. Accounts
     *                          without one get a random password printed once in the log.
     */
    public record Bootstrap(
            @DefaultValue("false") boolean useLegacyDefaults,
            @DefaultValue Map<String, String> passwords) {}

    public record Lockout(
            @DefaultValue("5") int maxAttempts,
            @DefaultValue("60s") Duration window) {}
}
