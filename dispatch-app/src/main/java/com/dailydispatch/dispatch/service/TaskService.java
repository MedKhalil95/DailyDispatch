package com.dailydispatch.dispatch.service;

import com.dailydispatch.dispatch.auth.AppUser;
import com.dailydispatch.dispatch.auth.UserDirectory;
import com.dailydispatch.dispatch.config.DispatchProperties;
import com.dailydispatch.dispatch.domain.TaskEntity;
import com.dailydispatch.dispatch.domain.TaskRepository;
import com.dailydispatch.dispatch.web.Dtos.CreateTaskRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    /** What a manager may change on an existing task. */
    private static final Set<String> MANAGER_FIELDS =
            Set.of("status", "person_name", "from_location", "to_location", "notes", "employee_username", "task_time");

    private static final Set<String> EMPLOYEE_FIELDS = Set.of("status");

    private final TaskRepository repo;
    private final UserDirectory directory;
    private final DispatchProperties props;

    public TaskService(TaskRepository repo, UserDirectory directory, DispatchProperties props) {
        this.repo = repo;
        this.directory = directory;
        this.props = props;
    }

    public LocalDate today() {
        return LocalDate.now(props.timezone());
    }

    @Transactional(readOnly = true)
    public List<TaskEntity> list(LocalDate date, AppUser user) {
        return user.isEmployee()
                ? repo.findByTaskDateAndEmployeeUsernameOrderByCreatedAtAscIdAsc(date, user.getUsername())
                : repo.findByTaskDateOrderByCreatedAtAscIdAsc(date);
    }

    @Transactional
    public TaskEntity create(CreateTaskRequest req, AppUser user) {
        String employee = req.employeeUsername();
        if (employee == null || !directory.employeeDirectory().containsKey(employee)) {
            throw ApiException.badRequest("Unknown employee.");
        }
        String person = TaskRules.requiredText(req.personName(), "Person's name is required.", 200);
        String bothMissing = "Both from and to locations are required.";
        String from = TaskRules.requiredText(req.fromLocation(), bothMissing, 400);
        String to = TaskRules.requiredText(req.toLocation(), bothMissing, 400);
        TaskRules.requireDifferentLocations(from, to);

        TaskEntity task = new TaskEntity(
                employee, person, from, to,
                TaskRules.optionalText(req.notes(), 2000),
                TaskRules.parseDateOrToday(req.taskDate(), today()),
                TaskRules.normalizeTime(req.taskTime()),
                user.getUsername(), Instant.now());
        return repo.save(task);
    }

    /**
     * Partial update: only the keys present in {@code payload} change. Employees may touch
     * the status of their own tasks only; managers may edit the fields in MANAGER_FIELDS;
     * the read-only delegation role may not edit anything.
     */
    @Transactional
    public TaskEntity update(long id, Map<String, Object> payload, AppUser user) {
        TaskEntity task = repo.findById(id).orElseThrow(() -> ApiException.notFound("Task not found."));

        Set<String> allowed;
        if (user.isEmployee()) {
            if (!task.getEmployeeUsername().equals(user.getUsername())) throw ApiException.forbidden("Not your task.");
            allowed = EMPLOYEE_FIELDS;
        } else if (user.isManager()) {
            allowed = MANAGER_FIELDS;
        } else {
            throw ApiException.forbidden("Read-only account.");
        }

        for (String field : allowed) {
            if (!payload.containsKey(field)) continue;
            Object raw = payload.get(field);
            String value = raw instanceof String s ? s : null;
            switch (field) {
                case "status" -> { if (value != null) task.setStatus(TaskRules.requireStatus(value)); }
                case "person_name" -> { if (value != null) task.setPersonName(TaskRules.requiredText(value, "Person's name is required.", 200)); }
                case "from_location" -> { if (value != null) task.setFromLocation(TaskRules.requiredText(value, "Both from and to locations are required.", 400)); }
                case "to_location" -> { if (value != null) task.setToLocation(TaskRules.requiredText(value, "Both from and to locations are required.", 400)); }
                case "notes" -> task.setNotes(TaskRules.optionalText(value, 2000));
                case "task_time" -> task.setTaskTime(TaskRules.normalizeTime(value));
                case "employee_username" -> {
                    if (value != null) {
                        if (!directory.employeeDirectory().containsKey(value)) throw ApiException.badRequest("Unknown employee.");
                        task.setEmployeeUsername(value);
                    }
                }
                default -> { /* not an editable field */ }
            }
        }
        TaskRules.requireDifferentLocations(task.getFromLocation(), task.getToLocation());
        task.setUpdatedAt(Instant.now());
        return task;
    }

    /** @return the assignee's username (for the realtime event). */
    @Transactional
    public String delete(long id) {
        TaskEntity task = repo.findById(id).orElseThrow(() -> ApiException.notFound("Task not found."));
        repo.delete(task);
        return task.getEmployeeUsername();
    }
}
