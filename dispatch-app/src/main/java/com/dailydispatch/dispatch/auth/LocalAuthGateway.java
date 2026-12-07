package com.dailydispatch.dispatch.auth;

import com.dailydispatch.dispatch.config.DispatchProperties;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Accounts stored in this app's own database ({@code dispatch.auth.mode=local}) so the whole
 * thing runs as ONE process — needed for hosts that give you a single small instance (Render free tier).
 * Same rules as the separate auth-service: BCrypt, constant-time unknown-user check, lockout.
 */
@Component
@ConditionalOnProperty(prefix = "dispatch.auth", name = "mode", havingValue = "local")
public class LocalAuthGateway implements AuthGateway {

    private static final int MAX_PASSWORD_BYTES = 72; // bcrypt's hard limit

    private record Account(DirectoryUser user, String passwordHash) {}

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final LoginAttemptTracker attempts;
    private final String dummyHash;

    public LocalAuthGateway(JdbcClient jdbc, PasswordEncoder encoder, DispatchProperties props) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        DispatchProperties.Local local = props.auth().local();
        this.attempts = new LoginAttemptTracker(local.maxAttempts(), local.lockoutWindow(), Clock.systemUTC());
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    @Override
    public AuthResult authenticate(String rawUsername, String password) {
        String username = rawUsername == null ? "" : rawUsername.trim().toLowerCase(Locale.ROOT);
        String pw = password == null ? "" : password;

        if (attempts.lockedSecondsRemaining(username) > 0) return AuthResult.of(Outcome.LOCKED);

        Optional<Account> account;
        try {
            account = jdbc.sql("""
                            select username, password_hash, role, display_name, phone
                            from app_users where username = :u and enabled = true""")
                    .param("u", username)
                    .query((rs, rowNum) -> new Account(
                            new DirectoryUser(rs.getString("username"), rs.getString("role"),
                                    rs.getString("display_name"), rs.getString("phone")),
                            rs.getString("password_hash")))
                    .optional();
        } catch (DataAccessException e) {
            return AuthResult.of(Outcome.UNAVAILABLE);
        }

        boolean tooLong = pw.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
        boolean ok;
        if (account.isPresent() && !tooLong) {
            ok = encoder.matches(pw, account.get().passwordHash());
        } else {
            encoder.matches("x", dummyHash); // same work whether or not the user exists
            ok = false;
        }

        if (!ok) {
            attempts.recordFailure(username);
            return AuthResult.of(Outcome.REJECTED);
        }
        attempts.recordSuccess(username);
        return new AuthResult(Outcome.OK, account.get().user());
    }

    @Override
    public List<DirectoryUser> fetchUsers() {
        try {
            return jdbc.sql("select username, role, display_name, phone from app_users where enabled = true order by id")
                    .query((rs, rowNum) -> new DirectoryUser(rs.getString("username"), rs.getString("role"),
                            rs.getString("display_name"), rs.getString("phone")))
                    .list();
        } catch (DataAccessException e) {
            return null;
        }
    }
}
