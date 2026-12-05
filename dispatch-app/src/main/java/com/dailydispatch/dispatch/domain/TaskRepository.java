package com.dailydispatch.dispatch.domain;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends JpaRepository<TaskEntity, Long> {
    List<TaskEntity> findByTaskDateOrderByCreatedAtAscIdAsc(LocalDate taskDate);

    List<TaskEntity> findByTaskDateAndEmployeeUsernameOrderByCreatedAtAscIdAsc(LocalDate taskDate, String employeeUsername);
}
