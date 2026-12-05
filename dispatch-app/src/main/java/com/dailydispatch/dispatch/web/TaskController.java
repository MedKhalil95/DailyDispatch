package com.dailydispatch.dispatch.web;

import com.dailydispatch.dispatch.auth.AppUser;
import com.dailydispatch.dispatch.domain.TaskEntity;
import com.dailydispatch.dispatch.realtime.RealtimeEvents;
import com.dailydispatch.dispatch.service.TaskRules;
import com.dailydispatch.dispatch.service.TaskService;
import com.dailydispatch.dispatch.web.Dtos.CreateTaskRequest;
import com.dailydispatch.dispatch.web.Dtos.TaskDeletedEvent;
import com.dailydispatch.dispatch.web.Dtos.TaskDto;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TaskController {

    private final TaskService tasks;
    private final DtoMapper mapper;
    private final RealtimeEvents events;

    public TaskController(TaskService tasks, DtoMapper mapper, RealtimeEvents events) {
        this.tasks = tasks;
        this.mapper = mapper;
        this.events = events;
    }

    @GetMapping("/api/tasks")
    public List<TaskDto> list(@AuthenticationPrincipal AppUser user, @RequestParam(required = false) String date) {
        var day = TaskRules.parseDateOrToday(date, tasks.today());
        return tasks.list(day, user).stream().map(mapper::task).toList();
    }

    @PostMapping("/api/tasks")
    public ResponseEntity<TaskDto> create(@AuthenticationPrincipal AppUser user, @RequestBody CreateTaskRequest req) {
        TaskDto dto = mapper.task(tasks.create(req, user));
        events.broadcast("task_created", dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @PatchMapping("/api/tasks/{id}")
    public TaskDto update(@AuthenticationPrincipal AppUser user, @PathVariable long id,
                          @RequestBody Map<String, Object> payload) {
        TaskEntity updated = tasks.update(id, payload, user);
        TaskDto dto = mapper.task(updated);
        events.broadcast("task_updated", dto);
        return dto;
    }

    @DeleteMapping("/api/tasks/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        String employee = tasks.delete(id);
        events.broadcast("task_deleted", new TaskDeletedEvent(id, employee));
        return ResponseEntity.noContent().build();
    }
}
