package com.dailydispatch.dispatch.auth;

import com.dailydispatch.dispatch.config.DispatchProperties;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * In-memory copy of auth-service's user list (display names, phones, roles),
 * so pages and task payloads render without a network hop and survive a
 * brief auth-service outage. Refreshed in the background.
 */
@Component
public class UserDirectory {

    private static final Logger log = LoggerFactory.getLogger(UserDirectory.class);

    private final AuthServiceClient client;
    private final DispatchProperties props;
    private volatile Map<String, DirectoryUser> byUsername = Collections.emptyMap();
    private volatile Instant lastRefresh = Instant.EPOCH;

    public UserDirectory(AuthServiceClient client, DispatchProperties props) {
        this.client = client;
        this.props = props;
    }

    /** Polls often while the cache is empty (auth-service still starting), then every refresh-interval. */
    @Scheduled(initialDelay = 0, fixedDelayString = "PT15S")
    public void tick() {
        if (byUsername.isEmpty() || Instant.now().isAfter(lastRefresh.plus(props.auth().refreshInterval()))) {
            refresh();
        }
    }

    public synchronized void refresh() {
        List<DirectoryUser> users = client.fetchUsers();
        if (users == null) {
            log.warn("Could not refresh the user directory from auth-service; keeping the cached copy.");
            return;
        }
        Map<String, DirectoryUser> next = new LinkedHashMap<>();
        for (DirectoryUser u : users) next.put(u.username(), u);
        byUsername = Collections.unmodifiableMap(next);
        lastRefresh = Instant.now();
    }

    public void remember(DirectoryUser user) {
        Map<String, DirectoryUser> next = new LinkedHashMap<>(byUsername);
        next.put(user.username(), user);
        byUsername = Collections.unmodifiableMap(next);
    }

    public DirectoryUser get(String username) {
        return byUsername.get(username);
    }

    public String displayNameFor(String username) {
        DirectoryUser u = get(username);
        return u == null || u.displayName() == null ? username : u.displayName();
    }

    public String phoneFor(String username) {
        DirectoryUser u = get(username);
        return u == null ? "" : u.phoneOrEmpty();
    }

    /** username → display name for every employee, in auth-service order. */
    public Map<String, String> employeeDirectory() {
        if (byUsername.isEmpty()) refresh();
        Map<String, String> out = new LinkedHashMap<>();
        for (DirectoryUser u : byUsername.values()) {
            if (AppUser.EMPLOYEE.equals(u.role())) out.put(u.username(), u.displayName());
        }
        return out;
    }
}
