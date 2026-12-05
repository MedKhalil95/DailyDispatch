package com.dailydispatch.dispatch.web;

import com.dailydispatch.dispatch.auth.UserDirectory;
import com.dailydispatch.dispatch.domain.LocationEntity;
import com.dailydispatch.dispatch.domain.TaskEntity;
import com.dailydispatch.dispatch.web.Dtos.LocationDto;
import com.dailydispatch.dispatch.web.Dtos.TaskDto;
import org.springframework.stereotype.Component;

@Component
public class DtoMapper {

    private final UserDirectory directory;

    public DtoMapper(UserDirectory directory) {
        this.directory = directory;
    }

    public LocationDto location(LocationEntity l) {
        return new LocationDto(l.getId(), l.getName(), l.getLat(), l.getLng());
    }

    public TaskDto task(TaskEntity t) {
        String who = t.getEmployeeUsername();
        return new TaskDto(
                t.getId(), who, directory.displayNameFor(who), directory.phoneFor(who),
                t.getPersonName(), t.getFromLocation(), t.getToLocation(), t.getStatus(),
                t.getNotes() == null ? "" : t.getNotes(),
                t.getTaskDate().toString(),
                t.getTaskTime() == null ? "" : t.getTaskTime(),
                t.getCreatedAt().toString(), t.getUpdatedAt().toString());
    }
}
