package com.dailydispatch.dispatch.auth;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Thin HTTP client for the separate auth-service (the default, {@code dispatch.auth.mode=remote}). Holds no state. */
@Component
@ConditionalOnProperty(prefix = "dispatch.auth", name = "mode", havingValue = "remote", matchIfMissing = true)
public class AuthServiceClient implements AuthGateway {

    private final RestClient client;

    public AuthServiceClient(@Qualifier("authClient") RestClient client) {
        this.client = client;
    }

    @Override
    public AuthResult authenticate(String username, String password) {
        try {
            return client.post()
                    .uri("/api/authenticate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", username, "password", password))
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (response.getStatusCode().is2xxSuccessful()) {
                            DirectoryUser user = response.bodyTo(DirectoryUser.class);
                            return user == null ? AuthResult.of(Outcome.UNAVAILABLE) : new AuthResult(Outcome.OK, user);
                        }
                        if (status == 401) return AuthResult.of(Outcome.REJECTED);
                        if (status == 429) return AuthResult.of(Outcome.LOCKED);
                        return AuthResult.of(Outcome.UNAVAILABLE);
                    });
        } catch (RestClientException e) {
            return AuthResult.of(Outcome.UNAVAILABLE);
        }
    }

    @Override
    public List<DirectoryUser> fetchUsers() {
        try {
            return client.get().uri("/api/users").retrieve()
                    .body(new ParameterizedTypeReference<List<DirectoryUser>>() {});
        } catch (RestClientException e) {
            return null;
        }
    }
}
