package com.dailydispatch.auth;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Wire shape shared with DispatchApp — never contains the password hash. */
public record PublicUser(
        @JsonProperty("username") String username,
        @JsonProperty("role") String role,
        @JsonProperty("display_name") String displayName,
        @JsonProperty("phone") String phone) {

    public static PublicUser of(UserAccount u) {
        return new PublicUser(u.getUsername(), u.getRole(), u.getDisplayName(), u.getPhone());
    }
}
