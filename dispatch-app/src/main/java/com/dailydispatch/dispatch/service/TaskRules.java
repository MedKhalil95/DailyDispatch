package com.dailydispatch.dispatch.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;

/** Pure validation helpers shared by the task, location and tracking services. */
public final class TaskRules {

    private TaskRules() {}

    public static final List<String> STATUSES = List.of("assigned", "en_route", "done", "cancelled");

    private static final Pattern TIME = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    public static String requireStatus(String status) {
        if (status == null || !STATUSES.contains(status)) {
            throw ApiException.badRequest("status must be one of [" + String.join(", ", STATUSES) + "]");
        }
        return status;
    }

    /** Trimmed, non-empty text of at most {@code maxLen} characters, else 400 with {@code message}. */
    public static String requiredText(String raw, String message, int maxLen) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) throw ApiException.badRequest(message);
        if (v.length() > maxLen) throw ApiException.badRequest("Text is too long (max " + maxLen + " characters).");
        return v;
    }

    /** Trimmed text, or null when blank. */
    public static String optionalText(String raw, int maxLen) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) return null;
        if (v.length() > maxLen) throw ApiException.badRequest("Text is too long (max " + maxLen + " characters).");
        return v;
    }

    /** "HH:mm" or null when blank; anything else is a 400. */
    public static String normalizeTime(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) return null;
        if (!TIME.matcher(v).matches()) throw ApiException.badRequest("Time must be HH:mm (24-hour).");
        return v;
    }

    public static void requireDifferentLocations(String from, String to) {
        if (from.equals(to)) throw ApiException.badRequest("From and to locations can't be the same.");
    }

    public static LocalDate parseDateOrToday(String raw, LocalDate today) {
        if (raw == null || raw.isBlank()) return today;
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return today;
        }
    }

    public static void requireCoordinates(Double lat, Double lng, String missingMessage) {
        if (lat == null || lng == null || lat.isNaN() || lng.isNaN()) throw ApiException.badRequest(missingMessage);
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw ApiException.badRequest("lat must be within ±90 and lng within ±180.");
        }
    }
}
