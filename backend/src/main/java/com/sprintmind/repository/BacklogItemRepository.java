package com.sprintmind.repository;

import com.sprintmind.entity.BacklogItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BacklogItemRepository extends JpaRepository<BacklogItem, String> {
}
