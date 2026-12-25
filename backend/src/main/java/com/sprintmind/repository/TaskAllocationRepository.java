package com.sprintmind.repository;

import com.sprintmind.entity.TaskAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TaskAllocationRepository extends JpaRepository<TaskAllocation, String> {
    List<TaskAllocation> findBySprintId(String sprintId);
}
