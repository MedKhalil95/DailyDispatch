package com.dailydispatch.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dailydispatch.dispatch.config.DatabaseUrl;
import org.junit.jupiter.api.Test;

class DatabaseUrlTest {

    @Test
    void rendersInternalUrlBecomesJdbcPlusSeparateCredentials() {
        DatabaseUrl.Parsed p = DatabaseUrl.parse("postgresql://dispatch:s3cret@dpg-abc123-a/dispatch").orElseThrow();
        assertEquals("jdbc:postgresql://dpg-abc123-a:5432/dispatch", p.jdbcUrl()); // internal host: no TLS flag
        assertEquals("dispatch", p.username());
        assertEquals("s3cret", p.password());
    }

    @Test
    void externalHostGetsTlsAndKeepsItsPort() {
        DatabaseUrl.Parsed p = DatabaseUrl.parse("postgres://u:p@dpg-abc123-a.frankfurt-postgres.render.com:5433/db").orElseThrow();
        assertEquals("jdbc:postgresql://dpg-abc123-a.frankfurt-postgres.render.com:5433/db?sslmode=require", p.jdbcUrl());
    }

    @Test
    void explicitQueryIsKeptAndPasswordsArePercentDecoded() {
        DatabaseUrl.Parsed p = DatabaseUrl.parse("postgresql://me:p%40ss%3Aword@host.example.com/app?sslmode=verify-full").orElseThrow();
        assertEquals("jdbc:postgresql://host.example.com:5432/app?sslmode=verify-full", p.jdbcUrl());
        assertEquals("p@ss:word", p.password());
    }

    @Test
    void nonPostgresValuesAreIgnored() {
        assertFalse(DatabaseUrl.parse(null).isPresent());
        assertFalse(DatabaseUrl.parse("").isPresent());
        assertFalse(DatabaseUrl.parse("jdbc:postgresql://already/jdbc").isPresent());
    }

    @Test
    void aUrlWithoutADatabaseNameIsRejectedClearly() {
        assertThrows(IllegalStateException.class, () -> DatabaseUrl.parse("postgresql://u:p@host"));
    }

    @Test
    void pastedBlueprintYamlIsRecognisedAsSuspicious() {
        String complaint = DatabaseUrl.suspiciousValue("DB_HOST", "name: dispatch-db, property: host").orElseThrow();
        assertTrue(complaint.contains("DB_HOST"), complaint);
        assertTrue(complaint.contains("DATABASE_URL"), complaint);
        assertTrue(DatabaseUrl.suspiciousValue("DB_PASSWORD", "${DB_PASSWORD:password}").isPresent());
    }

    @Test
    void plainHostnamesPortsAndNamesAreFine() {
        assertFalse(DatabaseUrl.suspiciousValue("DB_HOST", "dpg-abc123-a").isPresent());
        assertFalse(DatabaseUrl.suspiciousValue("DB_PORT", "5432").isPresent());
        assertFalse(DatabaseUrl.suspiciousValue("DB_NAME", "dispatch_x1").isPresent());
        assertFalse(DatabaseUrl.suspiciousValue("DB_HOST", null).isPresent());
        assertNull(DatabaseUrl.parse("postgresql://u@host/db").orElseThrow().password());
    }
}
