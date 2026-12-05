package com.dailydispatch.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AuthController {

    public record AuthRequest(@JsonProperty("username") String username, @JsonProperty("password") String password) {}

    public record PasswordRequest(@JsonProperty("password") String password) {}

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/api/authenticate")
    public PublicUser authenticate(@RequestBody AuthRequest req) {
        return service.authenticate(req.username(), req.password());
    }

    @GetMapping("/api/users")
    public List<PublicUser> users() {
        return service.listUsers();
    }

    @GetMapping("/api/users/{username}")
    public PublicUser user(@PathVariable String username) {
        return service.find(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown user."));
    }

    /** Administrative password reset (guarded by the service token like every /api call). */
    @PutMapping("/api/users/{username}/password")
    public ResponseEntity<Void> changePassword(@PathVariable String username, @RequestBody PasswordRequest req) {
        service.changePassword(username, req.password());
        return ResponseEntity.noContent().build();
    }

    /** Same {"error": "..."} body shape the old .NET service returned. */
    @org.springframework.web.bind.annotation.ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> onStatus(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", String.valueOf(e.getReason())));
    }
}
