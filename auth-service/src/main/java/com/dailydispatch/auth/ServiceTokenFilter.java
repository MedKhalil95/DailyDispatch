package com.dailydispatch.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Service-to-service authentication: every /api/** call must carry the shared
 * secret in {@code X-Service-Token}. In the {@code prod} profile the service
 * refuses to start without one configured.
 */
@Component
public class ServiceTokenFilter extends OncePerRequestFilter {

    private final byte[] token;

    public ServiceTokenFilter(AuthProperties props, Environment env) {
        String configured = props.serviceToken() == null ? "" : props.serviceToken();
        if (configured.isBlank() && env.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException(
                    "auth.service-token (AUTH_SERVICE_TOKEN) must be set when running with the prod profile");
        }
        this.token = configured.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return token.length == 0 || !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String presented = request.getHeader("X-Service-Token");
        byte[] bytes = presented == null ? new byte[0] : presented.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(token, bytes)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Invalid service token.\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
