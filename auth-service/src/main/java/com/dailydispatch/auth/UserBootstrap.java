package com.dailydispatch.auth;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the agency's accounts on first start (empty users table only).
 *
 * <p>Initial passwords never live in the repository: they come from
 * {@code AUTH_BOOTSTRAP_PASSWORDS_<USERNAME>} env vars, or are generated
 * randomly and printed once to the log. {@code auth.bootstrap.use-legacy-defaults}
 * restores the old demo passwords for local development only.
 */
@Component
public class UserBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UserBootstrap.class);
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private record Seed(String username, String role, String displayName, String phone, String legacyPassword) {}

    private static final List<Seed> SEEDS = List.of(
            new Seed("manager", "manager", "Manager", "", "Manager@2026"),
            new Seed("hossam", "employee", "Hossam", "+216 20 000 001", "Hossam@123"),
            new Seed("mohamed", "employee", "Mohamed", "+216 20 000 002", "Mohamed@123"),
            new Seed("khalil", "employee", "Khalil", "+216 20 000 003", "Khalil@123"),
            new Seed("wajdi", "employee", "Wajdi", "+216 20 000 004", "Wajdi@123"),
            new Seed("sadok", "employee", "Sadok", "+216 20 000 005", "Sadok@123"),
            new Seed("belgacem", "employee", "Belgacem", "+216 20 000 006", "Belgacem@123"),
            new Seed("hosni", "employee", "Hosni", "+216 20 000 007", "Hosni@123"),
            new Seed("moez", "employee", "Moez", "+216 20 000 008", "Moez@123"),
            new Seed("nizar", "employee", "Nizar", "+216 20 000 009", "Nizar@123"),
            new Seed("delegation", "delegation", "Delegation", "", "Delegation@2026"));

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthProperties props;
    private final SecureRandom random = new SecureRandom();

    public UserBootstrap(UserRepository users, PasswordEncoder encoder, AuthProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;

        List<String> generated = new ArrayList<>();
        for (Seed s : SEEDS) {
            String password = props.bootstrap().passwords() == null ? null
                    : props.bootstrap().passwords().get(s.username().toLowerCase(Locale.ROOT));
            if (password == null || password.isBlank()) {
                if (props.bootstrap().useLegacyDefaults()) {
                    password = s.legacyPassword();
                } else {
                    password = randomPassword();
                    generated.add(s.username() + " : " + password);
                }
            }
            users.save(new UserAccount(s.username(), encoder.encode(password), s.role(), s.displayName(), s.phone()));
        }
        log.info("Created {} initial accounts.", SEEDS.size());
        if (!generated.isEmpty()) {
            log.warn("""

                    ============ INITIAL CREDENTIALS (shown once — store them now) ============
                    {}
                    Change any of them with PUT /api/users/{username}/password.
                    ===========================================================================""",
                    String.join("\n", generated));
        }
    }

    private String randomPassword() {
        StringBuilder sb = new StringBuilder(20);
        for (int i = 0; i < 20; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return sb.toString();
    }
}
