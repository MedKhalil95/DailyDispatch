package com.dailydispatch.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    public static final int MIN_PASSWORD_LENGTH = 10;
    private static final int MAX_PASSWORD_BYTES = 72; // bcrypt's hard limit

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final LoginAttemptTracker attempts;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, AuthProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.attempts = new LoginAttemptTracker(
                props.lockout().maxAttempts(), props.lockout().window(), Clock.systemUTC());
        // Compared against when the username doesn't exist, so "unknown user"
        // and "wrong password" take the same time (no username enumeration).
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    public static PasswordEncoder newEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    /** @throws ResponseStatusException 401 on bad credentials, 429 while locked out. */
    @Transactional(readOnly = true)
    public PublicUser authenticate(String rawUsername, String password) {
        String username = normalize(rawUsername);
        String pw = password == null ? "" : password;

        long locked = attempts.lockedSecondsRemaining(username);
        if (locked > 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many attempts. Try again in " + locked + "s.");
        }

        Optional<UserAccount> account = users.findByUsername(username).filter(UserAccount::isEnabled);
        boolean tooLong = pw.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
        boolean ok;
        if (account.isPresent() && !tooLong) {
            ok = encoder.matches(pw, account.get().getPasswordHash());
        } else {
            encoder.matches("x", dummyHash);
            ok = false;
        }

        if (!ok) {
            attempts.recordFailure(username);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Incorrect username or password.");
        }
        attempts.recordSuccess(username);
        return PublicUser.of(account.get());
    }

    @Transactional(readOnly = true)
    public List<PublicUser> listUsers() {
        return users.findAllByEnabledTrueOrderByIdAsc().stream().map(PublicUser::of).toList();
    }

    @Transactional(readOnly = true)
    public Optional<PublicUser> find(String username) {
        return users.findByUsername(normalize(username)).filter(UserAccount::isEnabled).map(PublicUser::of);
    }

    @Transactional
    public void changePassword(String username, String newPassword) {
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH
                || newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be " + MIN_PASSWORD_LENGTH + "–" + MAX_PASSWORD_BYTES + " characters.");
        }
        UserAccount account = users.findByUsername(normalize(username))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown user."));
        account.setPasswordHash(encoder.encode(newPassword));
        attempts.recordSuccess(normalize(username));
    }
}
