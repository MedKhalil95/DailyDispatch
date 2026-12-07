package com.dailydispatch.dispatch.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection: after {@code maxAttempts} consecutive failures a
 * username is locked for {@code window}. In-memory, so it is per-instance —
 * fine for a single auth-service; move to a shared cache before scaling out.
 */
public final class LoginAttemptTracker {

    private record State(int count, Instant lockedUntil) {}

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();
    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;

    public LoginAttemptTracker(int maxAttempts, Duration window, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    /** Seconds left on the lock, or 0 if the username may try again. */
    public long lockedSecondsRemaining(String username) {
        State s = states.get(username);
        if (s == null || s.count() < maxAttempts) return 0;
        Instant now = clock.instant();
        if (!now.isBefore(s.lockedUntil())) return 0;
        return Math.max(1, Duration.between(now, s.lockedUntil()).toSeconds());
    }

    public void recordFailure(String username) {
        Instant now = clock.instant();
        states.compute(username, (k, prev) -> {
            // A previous lock that already expired starts a fresh count.
            int base = (prev == null || !now.isBefore(prev.lockedUntil())) ? 0 : prev.count();
            return new State(base + 1, now.plus(window));
        });
        if (states.size() > 1000) purgeExpired();
    }

    public void recordSuccess(String username) {
        states.remove(username);
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        states.entrySet().removeIf(e -> !now.isBefore(e.getValue().lockedUntil()));
    }
}
