package com.dailydispatch.dispatch.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Wire shapes. Property names are spelled out with @JsonProperty (snake_case)
 * so the JSON the existing frontend reads is explicit, not dependent on a
 * global naming-strategy setting.
 */
public final class Dtos {

    private Dtos() {}

    public record LocationDto(
            @JsonProperty("id") long id,
            @JsonProperty("name") String name,
            @JsonProperty("lat") double lat,
            @JsonProperty("lng") double lng) {}

    public record TaskDto(
            @JsonProperty("id") long id,
            @JsonProperty("employee_username") String employeeUsername,
            @JsonProperty("employee_name") String employeeName,
            @JsonProperty("employee_phone") String employeePhone,
            @JsonProperty("person_name") String personName,
            @JsonProperty("from_location") String fromLocation,
            @JsonProperty("to_location") String toLocation,
            @JsonProperty("status") String status,
            @JsonProperty("notes") String notes,
            @JsonProperty("task_date") String taskDate,
            @JsonProperty("task_time") String taskTime,
            @JsonProperty("created_at") String createdAt,
            @JsonProperty("updated_at") String updatedAt) {}

    public record EmployeePositionDto(
            @JsonProperty("username") String username,
            @JsonProperty("display_name") String displayName,
            @JsonProperty("phone") String phone,
            @JsonProperty("lat") double lat,
            @JsonProperty("lng") double lng,
            @JsonProperty("updated_at") String updatedAt,
            @JsonProperty("online") boolean online) {}

    public record GeocodeResult(
            @JsonProperty("name") String name,
            @JsonProperty("short_name") String shortName,
            @JsonProperty("lat") double lat,
            @JsonProperty("lng") double lng) {}

    public record TaskDeletedEvent(
            @JsonProperty("id") long id,
            @JsonProperty("employee_username") String employeeUsername) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CreateTaskRequest(
            @JsonProperty("employee_username") String employeeUsername,
            @JsonProperty("person_name") String personName,
            @JsonProperty("from_location") String fromLocation,
            @JsonProperty("to_location") String toLocation,
            @JsonProperty("notes") String notes,
            @JsonProperty("task_date") String taskDate,
            @JsonProperty("task_time") String taskTime) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LocationRequest(
            @JsonProperty("name") String name,
            @JsonProperty("lat") Double lat,
            @JsonProperty("lng") Double lng,
            @JsonProperty("upsert") Boolean upsert) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FixRequest(
            @JsonProperty("lat") Double lat,
            @JsonProperty("lng") Double lng) {}
}
