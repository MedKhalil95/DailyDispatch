package com.dailydispatch.dispatch.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;

/**
 * Converts the connection string hosting platforms hand out
 * ({@code postgresql://user:password@host:5432/dbname} — Render's "Internal Database URL",
 * Heroku-style {@code DATABASE_URL}) into the pieces JDBC needs. JDBC can't take credentials
 * inside the URL the same way, so they are split out.
 */
public final class DatabaseUrl {

    public record Parsed(String jdbcUrl, String username, String password) {}

    private DatabaseUrl() {}

    /** @return empty if {@code raw} isn't a postgres:// or postgresql:// URL */
    public static Optional<Parsed> parse(String raw) {
        if (raw == null) return Optional.empty();
        String value = raw.trim();
        if (!value.startsWith("postgres://") && !value.startsWith("postgresql://")) return Optional.empty();

        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("DATABASE_URL is not a valid URL (is the password URL-encoded?)", e);
        }
        String host = uri.getHost();
        String path = uri.getPath();
        if (host == null || path == null || path.length() < 2) {
            throw new IllegalStateException("DATABASE_URL must look like postgresql://user:password@host:5432/database");
        }

        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String userInfo = uri.getUserInfo(); // already percent-decoded
        String username = null;
        String password = null;
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            username = colon < 0 ? userInfo : userInfo.substring(0, colon);
            password = colon < 0 ? null : userInfo.substring(colon + 1);
        }

        String query = uri.getRawQuery();
        if (query == null && host.contains(".")) {
            // A fully-qualified host is the EXTERNAL address, which requires TLS.
            // (Internal hostnames, e.g. "dpg-abc123-a", don't contain a dot.)
            query = "sslmode=require";
        }
        String jdbc = "jdbc:postgresql://" + host + ":" + port + path + (query == null ? "" : "?" + query);
        return Optional.of(new Parsed(jdbc, username, password));
    }

    /**
     * Detects a value that was pasted from somewhere it shouldn't have been — e.g. Blueprint YAML
     * such as {@code name: dispatch-db, property: host}, or a leftover {@code ${...}} placeholder.
     *
     * @return a human-readable complaint, or empty if the value looks like a plain hostname/port/name
     */
    public static Optional<String> suspiciousValue(String variable, String value) {
        if (value == null) return Optional.empty();
        String v = value.trim();
        if (v.isEmpty() || v.matches("[A-Za-z0-9._-]+")) return Optional.empty();
        return Optional.of(variable + " is set to \"" + v + "\", which is not a plain value. "
                + "This usually means YAML or a ${...} placeholder was pasted into the variable. "
                + "Delete DB_HOST / DB_PORT / DB_NAME / DB_USER / DB_PASSWORD and set ONE variable instead: "
                + "DATABASE_URL = the database's \"Internal Database URL\" from the Render dashboard.");
    }
}
