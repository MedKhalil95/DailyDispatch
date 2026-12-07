package com.dailydispatch.dispatch.auth;

import java.util.List;

/**
 * Where accounts live. Two implementations, chosen with {@code dispatch.auth.mode}:
 * <ul>
 *   <li>{@code remote} (default) — the separate auth-service ({@link AuthServiceClient});</li>
 *   <li>{@code local} — a table in this app's own database ({@link LocalAuthGateway}), for
 *       single-process hosting such as Render's free tier.</li>
 * </ul>
 */
public interface AuthGateway {

    enum Outcome { OK, REJECTED, LOCKED, UNAVAILABLE }

    record AuthResult(Outcome outcome, DirectoryUser user) {
        public static AuthResult of(Outcome outcome) {
            return new AuthResult(outcome, null);
        }
    }

    AuthResult authenticate(String username, String password);

    /** @return every enabled account, or {@code null} if the account store couldn't be reached. */
    List<DirectoryUser> fetchUsers();
}
