package com.sprintmind.repository;

import com.sprintmind.entity.ProjectAbstractRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProjectAbstractRepository extends JpaRepository<ProjectAbstractRecord, String> {
    List<ProjectAbstractRecord> findAllByOrderByCreatedAtDesc();
}
