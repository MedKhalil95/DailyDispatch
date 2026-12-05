package com.dailydispatch.dispatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "tasks")
public class TaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Optimistic locking: two people editing the same task can't silently overwrite each other. */
    @Version
    private long version;

    @Column(name = "employee_username", nullable = false, length = 64)
    private String employeeUsername;

    @Column(name = "person_name", nullable = false, length = 200)
    private String personName;

    @Column(name = "from_location", nullable = false, length = 400)
    private String fromLocation;

    @Column(name = "to_location", nullable = false, length = 400)
    private String toLocation;

    @Column(nullable = false, length = 20)
    private String status = "assigned";

    @Column(length = 2000)
    private String notes;

    @Column(name = "task_date", nullable = false)
    private LocalDate taskDate;

    /** "HH:mm", optional. */
    @Column(name = "task_time", length = 5)
    private String taskTime;

    @Column(name = "created_by", nullable = false, length = 64)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TaskEntity() {}

    public TaskEntity(String employeeUsername, String personName, String fromLocation, String toLocation,
                      String notes, LocalDate taskDate, String taskTime, String createdBy, Instant now) {
        this.employeeUsername = employeeUsername;
        this.personName = personName;
        this.fromLocation = fromLocation;
        this.toLocation = toLocation;
        this.notes = notes;
        this.taskDate = taskDate;
        this.taskTime = taskTime;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getEmployeeUsername() { return employeeUsername; }
    public void setEmployeeUsername(String v) { this.employeeUsername = v; }
    public String getPersonName() { return personName; }
    public void setPersonName(String v) { this.personName = v; }
    public String getFromLocation() { return fromLocation; }
    public void setFromLocation(String v) { this.fromLocation = v; }
    public String getToLocation() { return toLocation; }
    public void setToLocation(String v) { this.toLocation = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public String getNotes() { return notes; }
    public void setNotes(String v) { this.notes = v; }
    public LocalDate getTaskDate() { return taskDate; }
    public String getTaskTime() { return taskTime; }
    public void setTaskTime(String v) { this.taskTime = v; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}
