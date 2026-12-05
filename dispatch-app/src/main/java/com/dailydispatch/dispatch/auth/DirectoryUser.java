package com.dailydispatch.dispatch.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** A user as published by auth-service (never contains a password). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DirectoryUser(
        @JsonProperty("username") String username,
        @JsonProperty("role") String role,
        @JsonProperty("display_name") String displayName,
        @JsonProperty("phone") String phone) {

    public String phoneOrEmpty() {
        return phone == null ? "" : phone;
    }
}
