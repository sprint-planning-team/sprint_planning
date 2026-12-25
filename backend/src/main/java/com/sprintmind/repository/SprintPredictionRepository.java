package com.sprintmind.repository;

import com.sprintmind.entity.SprintPredictionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SprintPredictionRepository extends JpaRepository<SprintPredictionRecord, String> {
    List<SprintPredictionRecord> findBySprintIdOrderByCreatedAtDesc(String sprintId);
    List<SprintPredictionRecord> findAllByOrderByCreatedAtDesc();
}
