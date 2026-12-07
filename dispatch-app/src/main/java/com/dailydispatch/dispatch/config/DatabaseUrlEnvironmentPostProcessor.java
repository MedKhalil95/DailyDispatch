package com.dailydispatch.dispatch.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Lets the database be configured with a single {@code DATABASE_URL} variable (what Render and most
 * platforms provide) and checks the older DB_HOST/DB_PORT/DB_NAME/DB_USER/DB_PASSWORD variables
 * for the classic copy-paste mistake, so a wrong value fails fast with an explanation instead of
 * a cryptic "driver claims to not accept jdbcUrl".
 *
 * <p>Precedence: an explicit {@code DB_URL} (full JDBC URL) wins, then {@code DATABASE_URL}, then the
 * individual DB_* variables read by application-render.yml.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE; // after application.yml and profile files are loaded
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getProperty("DB_URL") != null) return;

        String databaseUrl = environment.getProperty("DATABASE_URL");
        if (databaseUrl != null && !databaseUrl.isBlank()) {
            DatabaseUrl.parse(databaseUrl).ifPresent(parsed -> {
                Map<String, Object> props = new LinkedHashMap<>();
                props.put("spring.datasource.url", parsed.jdbcUrl());
                if (parsed.username() != null) props.put("spring.datasource.username", parsed.username());
                if (parsed.password() != null) props.put("spring.datasource.password", parsed.password());
                environment.getPropertySources().addFirst(new MapPropertySource("databaseUrl", props));
            });
            return;
        }

        // The individual variables are only used by the "render" profile; check them there.
        if (environment.acceptsProfiles(org.springframework.core.env.Profiles.of("render"))) {
            for (String name : new String[] {"DB_HOST", "DB_PORT", "DB_NAME", "DB_USER"}) {
                DatabaseUrl.suspiciousValue(name, environment.getProperty(name)).ifPresent(message -> {
                    throw new IllegalStateException(message);
                });
            }
        }
    }
}
