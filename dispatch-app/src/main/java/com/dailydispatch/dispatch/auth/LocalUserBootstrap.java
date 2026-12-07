package com.dailydispatch.dispatch.auth;

import com.dailydispatch.dispatch.config.DispatchProperties;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates / maintains the agency's accounts in {@code mode=local}.
 *
 * <p>Passwords are managed through environment variables so nothing secret lives in the repo:
 * {@code DISPATCH_AUTH_LOCAL_PASSWORDS_<USERNAME>} (min. 10 characters). They are applied on
 * every start — set one, restart, and that account's password changes. An account with no
 * variable gets a random password, printed once when it is first created.
 */
@Component
@ConditionalOnProperty(prefix = "dispatch.auth", name = "mode", havingValue = "local")
public class LocalUserBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalUserBootstrap.class);
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int MIN_PASSWORD_LENGTH = 10;
    private static final int MAX_PASSWORD_BYTES = 72;

    private record Seed(String username, String role, String displayName, String phone) {}

    // Same accounts as the auth-service module's UserBootstrap.
    private static final List<Seed> SEEDS = List.of(
            new Seed("manager", "manager", "المدير", ""),
            new Seed("hossam", "employee", "حسام", "+216 20 000 001"),
            new Seed("mohamed", "employee", "محمد", "+216 20 000 002"),
            new Seed("khalil", "employee", "خليل", "+216 20 000 003"),
            new Seed("wajdi", "employee", "وجدي", "+216 20 000 004"),
            new Seed("sadok", "employee", "الصادق", "+216 20 000 005"),
            new Seed("belgacem", "employee", "بلڤاسم", "+216 20 000 006"),
            new Seed("hosni", "employee", "حسني", "+216 20 000 007"),
            new Seed("moez", "employee", "معز", "+216 20 000 008"),
            new Seed("nizar", "employee", "نزار", "+216 20 000 009"),
            new Seed("delegation", "delegation", "الوفد الدبلوماسي", ""));

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final DispatchProperties props;
    private final SecureRandom random = new SecureRandom();

    public LocalUserBootstrap(JdbcClient jdbc, PasswordEncoder encoder, DispatchProperties props) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        Map<String, String> configured = props.auth().local().passwords();
        List<String> generated = new ArrayList<>();
        int created = 0;
        int updated = 0;

        for (Seed seed : SEEDS) {
            String wanted = configured == null ? null : configured.get(seed.username());
            if (wanted != null && !validPassword(wanted)) {
                log.warn("Ignoring DISPATCH_AUTH_LOCAL_PASSWORDS_{}: passwords must be {}–{} characters.",
                        seed.username().toUpperCase(), MIN_PASSWORD_LENGTH, MAX_PASSWORD_BYTES);
                wanted = null;
            }

            Optional<String> existingHash = jdbc.sql("select password_hash from app_users where username = :u")
                    .param("u", seed.username()).query(String.class).optional();

            if (existingHash.isEmpty()) {
                String password = wanted;
                if (password == null) {
                    password = randomPassword();
                    generated.add(seed.username() + " : " + password);
                }
                jdbc.sql("""
                                insert into app_users (username, password_hash, role, display_name, phone)
                                values (:u, :h, :r, :d, :p)""")
                        .param("u", seed.username()).param("h", encoder.encode(password))
                        .param("r", seed.role()).param("d", seed.displayName()).param("p", seed.phone())
                        .update();
                created++;
            } else if (wanted != null && !encoder.matches(wanted, existingHash.get())) {
                jdbc.sql("update app_users set password_hash = :h where username = :u")
                        .param("h", encoder.encode(wanted)).param("u", seed.username()).update();
                updated++;
            }
        }

        if (created > 0 || updated > 0) log.info("Accounts: {} created, {} password(s) updated.", created, updated);
        if (!generated.isEmpty()) {
            log.warn("""

                    ============ INITIAL CREDENTIALS (shown once — store them now) ============
                    {}
                    To choose your own, set DISPATCH_AUTH_LOCAL_PASSWORDS_<USERNAME> and restart.
                    ===========================================================================""",
                    String.join("\n", generated));
        }
    }

    private static boolean validPassword(String p) {
        return p.length() >= MIN_PASSWORD_LENGTH && p.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES;
    }

    private String randomPassword() {
        StringBuilder sb = new StringBuilder(20);
        for (int i = 0; i < 20; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return sb.toString();
    }
}
