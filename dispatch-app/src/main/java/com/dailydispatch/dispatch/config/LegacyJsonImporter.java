package com.dailydispatch.dispatch.config;

import com.dailydispatch.dispatch.domain.TaskEntity;
import com.dailydispatch.dispatch.domain.TaskRepository;
import com.dailydispatch.dispatch.service.ApiException;
import com.dailydispatch.dispatch.service.LocationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * One-time migration of the old .NET app's {@code dispatch-data.json}.
 * Set {@code DISPATCH_LEGACY_IMPORT_FILE=/path/to/dispatch-data.json}; locations are
 * merged by name and tasks are imported only while the tasks table is empty, so
 * leaving the variable set across restarts is harmless.
 */
@Component
public class LegacyJsonImporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyJsonImporter.class);

    private final DispatchProperties props;
    private final LocationService locations;
    private final TaskRepository tasks;
    private final ObjectMapper mapper;

    public LegacyJsonImporter(DispatchProperties props, LocationService locations, TaskRepository tasks, ObjectMapper mapper) {
        this.props = props;
        this.locations = locations;
        this.tasks = tasks;
        this.mapper = mapper;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        String file = props.legacyImportFile();
        if (file == null || file.isBlank()) return;

        Path path = Path.of(file);
        if (!Files.isRegularFile(path)) {
            log.warn("Legacy import skipped: {} not found.", path);
            return;
        }
        JsonNode root = mapper.readTree(path.toFile());

        int newLocations = 0;
        for (JsonNode l : root.path("Locations")) {
            try {
                if (locations.add(l.path("Name").asText(""), l.path("Lat").asDouble(), l.path("Lng").asDouble(), true).created()) newLocations++;
            } catch (ApiException e) {
                log.warn("Skipped legacy location '{}': {}", l.path("Name").asText(""), e.getMessage());
            }
        }

        if (tasks.count() > 0) {
            log.info("Legacy import: {} new locations; tasks not imported because the tasks table already has data.", newLocations);
            return;
        }
        List<TaskEntity> imported = new ArrayList<>();
        for (JsonNode t : root.path("Tasks")) {
            try {
                Instant created = parseInstant(t.path("CreatedAtUtc").asText(null));
                TaskEntity task = new TaskEntity(
                        t.path("EmployeeUsername").asText(), t.path("PersonName").asText(),
                        t.path("FromLocation").asText(), t.path("ToLocation").asText(),
                        blankToNull(t.path("Notes").asText(null)),
                        LocalDate.parse(t.path("TaskDate").asText()),
                        blankToNull(t.path("TaskTime").asText(null)),
                        t.path("CreatedBy").asText("import"), created);
                task.setStatus(t.path("Status").asText("assigned"));
                task.setUpdatedAt(parseInstant(t.path("UpdatedAtUtc").asText(null)));
                imported.add(task);
            } catch (RuntimeException e) {
                log.warn("Skipped a legacy task that could not be read: {}", e.getMessage());
            }
        }
        tasks.saveAll(imported);
        log.info("Legacy import finished: {} new locations, {} tasks.", newLocations, imported.size());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** .NET writes UTC timestamps with a trailing Z, but tolerate ones without. */
    private static Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) return Instant.now();
        try {
            return Instant.parse(raw);
        } catch (RuntimeException e) {
            return LocalDateTime.parse(raw).toInstant(ZoneOffset.UTC);
        }
    }
}
