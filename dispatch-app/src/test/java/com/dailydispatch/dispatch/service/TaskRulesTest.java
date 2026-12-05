package com.dailydispatch.dispatch.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TaskRulesTest {

    @Test
    void statusMustBeOneOfTheKnownValues() {
        assertEquals("en_route", TaskRules.requireStatus("en_route"));
        ApiException e = assertThrows(ApiException.class, () -> TaskRules.requireStatus("flying"));
        assertEquals(400, e.getStatus());
        assertEquals("status must be one of [assigned, en_route, done, cancelled]", e.getMessage());
    }

    @Test
    void timeAcceptsHhMmOrBlankOnly() {
        assertEquals("09:30", TaskRules.normalizeTime(" 09:30 "));
        assertNull(TaskRules.normalizeTime(""));
        assertNull(TaskRules.normalizeTime(null));
        assertThrows(ApiException.class, () -> TaskRules.normalizeTime("24:00"));
        assertThrows(ApiException.class, () -> TaskRules.normalizeTime("9:30"));
        assertThrows(ApiException.class, () -> TaskRules.normalizeTime("noon"));
    }

    @Test
    void requiredTextTrimsAndRejectsBlankOrOversized() {
        assertEquals("Ahmed", TaskRules.requiredText("  Ahmed ", "needed", 10));
        ApiException blank = assertThrows(ApiException.class, () -> TaskRules.requiredText("  ", "Person's name is required.", 10));
        assertEquals("Person's name is required.", blank.getMessage());
        assertThrows(ApiException.class, () -> TaskRules.requiredText("12345678901", "needed", 10));
    }

    @Test
    void optionalTextBecomesNullWhenBlank() {
        assertNull(TaskRules.optionalText("   ", 10));
        assertEquals("note", TaskRules.optionalText(" note ", 10));
    }

    @Test
    void sameFromAndToIsRejected() {
        ApiException e = assertThrows(ApiException.class, () -> TaskRules.requireDifferentLocations("Hotel", "Hotel"));
        assertEquals("From and to locations can't be the same.", e.getMessage());
        TaskRules.requireDifferentLocations("Hotel", "Airport");
    }

    @Test
    void dateFallsBackToTodayWhenMissingOrInvalid() {
        LocalDate today = LocalDate.of(2026, 12, 5);
        assertEquals(LocalDate.of(2026, 12, 25), TaskRules.parseDateOrToday("2026-12-25", today));
        assertEquals(today, TaskRules.parseDateOrToday("", today));
        assertEquals(today, TaskRules.parseDateOrToday("not-a-date", today));
        assertEquals(today, TaskRules.parseDateOrToday(null, today));
    }

    @Test
    void coordinatesMustBePresentAndInRange() {
        TaskRules.requireCoordinates(36.8, 10.18, "missing");
        assertThrows(ApiException.class, () -> TaskRules.requireCoordinates(null, 10.0, "missing"));
        assertThrows(ApiException.class, () -> TaskRules.requireCoordinates(91.0, 10.0, "missing"));
        assertThrows(ApiException.class, () -> TaskRules.requireCoordinates(10.0, -181.0, "missing"));
        assertThrows(ApiException.class, () -> TaskRules.requireCoordinates(Double.NaN, 10.0, "missing"));
    }
}
