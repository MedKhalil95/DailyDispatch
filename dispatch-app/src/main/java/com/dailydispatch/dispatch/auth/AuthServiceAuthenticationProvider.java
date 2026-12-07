package com.dailydispatch.dispatch.auth;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Plugs the account store (auth-service or the local table) into Spring Security.
 */
@Component
public class AuthServiceAuthenticationProvider implements AuthenticationProvider {

    private static final Set<String> ROLES = Set.of(AppUser.MANAGER, AppUser.EMPLOYEE, AppUser.DELEGATION);

    private final AuthGateway gateway;
    private final UserDirectory directory;

    public AuthServiceAuthenticationProvider(AuthGateway gateway, UserDirectory directory) {
        this.gateway = gateway;
        this.directory = directory;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getName() == null ? "" : authentication.getName().trim().toLowerCase(Locale.ROOT);
        Object credentials = authentication.getCredentials();
        String password = credentials == null ? "" : credentials.toString();

        AuthGateway.AuthResult result = gateway.authenticate(username, password);
        switch (result.outcome()) {
            case REJECTED -> throw new BadCredentialsException("Incorrect username or password.");
            case LOCKED -> throw new LockedException("Too many attempts. Try again shortly.");
            case UNAVAILABLE -> throw new AuthenticationServiceException("Sign-in service unavailable.");
            case OK -> { /* fall through */ }
        }

        DirectoryUser user = result.user();
        if (user.role() == null || !ROLES.contains(user.role())) {
            throw new BadCredentialsException("Account has no valid role.");
        }
        directory.remember(user);

        AppUser principal = new AppUser(user.username(), user.role(), user.displayName());
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().toUpperCase(Locale.ROOT))));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
