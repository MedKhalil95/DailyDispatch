package com.dailydispatch.dispatch;

import com.dailydispatch.dispatch.auth.LoginAttemptTracker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class LoginAttemptTrackerLocalTest {

    /** A clock the test can move forward. */
    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-05T10:00:00Z");

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private final TestClock clock = new TestClock();
    private final LoginAttemptTracker tracker = new LoginAttemptTracker(5, Duration.ofSeconds(60), clock);

    @Test
    void locksOnlyAfterTheFifthFailure() {
        for (int i = 0; i < 4; i++) tracker.recordFailure("manager");
        assertEquals(0, tracker.lockedSecondsRemaining("manager"));
        tracker.recordFailure("manager");
        assertTrue(tracker.lockedSecondsRemaining("manager") > 0);
    }

    @Test
    void lockExpiresAfterTheWindowAndCountingRestarts() {
        for (int i = 0; i < 5; i++) tracker.recordFailure("manager");
        clock.advance(Duration.ofSeconds(61));
        assertEquals(0, tracker.lockedSecondsRemaining("manager"));

        tracker.recordFailure("manager"); // fresh count of 1, not an instant re-lock
        assertEquals(0, tracker.lockedSecondsRemaining("manager"));
    }

    @Test
    void successClearsTheCounter() {
        for (int i = 0; i < 4; i++) tracker.recordFailure("hossam");
        tracker.recordSuccess("hossam");
        tracker.recordFailure("hossam");
        assertEquals(0, tracker.lockedSecondsRemaining("hossam"));
    }

    @Test
    void usernamesAreTrackedIndependently() {
        for (int i = 0; i < 5; i++) tracker.recordFailure("a");
        assertTrue(tracker.lockedSecondsRemaining("a") > 0);
        assertEquals(0, tracker.lockedSecondsRemaining("b"));
    }

    @Test
    void remainingSecondsNeverReportsZeroWhileLocked() {
        for (int i = 0; i < 5; i++) tracker.recordFailure("x");
        clock.advance(Duration.ofMillis(59_900));
        assertTrue(tracker.lockedSecondsRemaining("x") >= 1);
    }
}
