package com.dailydispatch.dispatch.auth;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Thin HTTP client for the auth-service. Holds no state. */
@Component
public class AuthServiceClient {

    public enum Outcome { OK, REJECTED, LOCKED, UNAVAILABLE }

    public record AuthResult(Outcome outcome, DirectoryUser user) {
        static AuthResult of(Outcome o) { return new AuthResult(o, null); }
    }

    private final RestClient client;

    public AuthServiceClient(@Qualifier("authClient") RestClient client) {
        this.client = client;
    }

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

    /** @return the full directory, or {@code null} if auth-service couldn't be reached. */
    public List<DirectoryUser> fetchUsers() {
        try {
            return client.get().uri("/api/users").retrieve()
                    .body(new ParameterizedTypeReference<List<DirectoryUser>>() {});
        } catch (RestClientException e) {
            return null;
        }
    }
}
