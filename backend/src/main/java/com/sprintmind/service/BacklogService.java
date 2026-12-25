package com.sprintmind.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.dto.BacklogItemDto;
import com.sprintmind.dto.TaskEstimationDto;
import com.sprintmind.entity.BacklogItem;
import com.sprintmind.exception.ResourceNotFoundException;
import com.sprintmind.repository.BacklogItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BacklogService {

    private final BacklogItemRepository repository;
    private final ObjectMapper objectMapper;

    public BacklogService(BacklogItemRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public List<BacklogItemDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    public BacklogItemDto findById(String id) {
        return toDto(getEntity(id));
    }

    public BacklogItem getEntity(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Backlog item not found: " + id));
    }

    @Transactional
    public BacklogItemDto create(BacklogItemDto dto) {
        BacklogItem entity = new BacklogItem();
        String id = (dto.id() == null || dto.id().isBlank())
                ? "TASK-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase()
                : dto.id().trim();
        entity.setId(id);
        applyDto(entity, dto);
        return toDto(repository.save(entity));
    }

    @Transactional
    public BacklogItemDto update(String id, BacklogItemDto dto) {
        BacklogItem entity = getEntity(id);
        applyDto(entity, dto);
        return toDto(repository.save(entity));
    }

    @Transactional
    public BacklogItemDto applyManualOverride(String id, TaskEstimationDto.ManualOverrideRequest req) {
        BacklogItem entity = getEntity(id);
        if (req.complexity() != null && !req.complexity().isBlank()) {
            entity.setComplexity(normalizeComplexity(req.complexity()));
        }
        if (req.storyPoints() != null && req.storyPoints() >= 0) {
            entity.setStoryPoints(req.storyPoints());
        }
        if (req.estimatedHours() != null && req.estimatedHours() >= 0.5) {
            entity.setEstimatedHours(req.estimatedHours());
        }
        if (req.actualHours() != null && req.actualHours() >= 0) {
            entity.setActualHours(req.actualHours());
        }
        entity.setEstimateManuallyOverridden(true);
        if (req.approved() != null) {
            entity.setEstimateApproved(req.approved());
        } else {
            entity.setEstimateApproved(true);
        }
        return toDto(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("Backlog item not found: " + id);
        }
        repository.deleteById(id);
    }

    @Transactional
    public BacklogItemDto upsert(BacklogItemDto dto) {
        if (dto.id() != null && !dto.id().isBlank() && repository.existsById(dto.id().trim())) {
            return update(dto.id().trim(), dto);
        }
        return create(dto);
    }

    private void applyDto(BacklogItem entity, BacklogItemDto dto) {
        entity.setTitle(dto.title().trim());
        entity.setDescription(dto.description() != null ? dto.description().trim() : "");
        entity.setPriority(normalizePriority(dto.priority()));
        entity.setRequiredSkillsJson(writeJson(dto.requiredSkills() != null ? dto.requiredSkills() : List.of()));
        entity.setEstimatedHours(Math.max(0.5, dto.estimatedHours()));
        entity.setStoryPoints(Math.max(0, dto.storyPoints()));
        entity.setDependenciesJson(writeJson(dto.dependencies() != null ? dto.dependencies() : List.of()));
        entity.setStatus(normalizeStatus(dto.status()));
        if (dto.complexity() != null && !dto.complexity().isBlank()) {
            entity.setComplexity(normalizeComplexity(dto.complexity()));
        } else if (entity.getComplexity() == null || entity.getComplexity().isBlank()) {
            entity.setComplexity(inferComplexity(dto.estimatedHours()));
        }
        if (dto.aiEstimatedComplexity() != null) entity.setAiEstimatedComplexity(normalizeComplexity(dto.aiEstimatedComplexity()));
        if (dto.aiEstimatedStoryPoints() != null) entity.setAiEstimatedStoryPoints(dto.aiEstimatedStoryPoints());
        if (dto.aiEstimatedHours() != null) entity.setAiEstimatedHours(dto.aiEstimatedHours());
        if (dto.aiEstimationReason() != null) entity.setAiEstimationReason(dto.aiEstimationReason());
        if (dto.aiRisks() != null) entity.setAiRisksJson(writeJson(dto.aiRisks()));
        if (dto.estimateManuallyOverridden() != null) entity.setEstimateManuallyOverridden(dto.estimateManuallyOverridden());
        if (dto.estimateApproved() != null) entity.setEstimateApproved(dto.estimateApproved());
        if (dto.actualHours() != null) entity.setActualHours(Math.max(0, dto.actualHours()));
        if (dto.sourceAbstractId() != null) entity.setSourceAbstractId(dto.sourceAbstractId());
    }

    private String inferComplexity(double hours) {
        if (hours >= 14) return "HIGH";
        if (hours <= 6) return "LOW";
        return "MEDIUM";
    }

    public String normalizeComplexity(String value) {
        if (value == null) return "MEDIUM";
        String upper = value.trim().toUpperCase();
        if (upper.startsWith("HI")) return "HIGH";
        if (upper.startsWith("LO")) return "LOW";
        return "MEDIUM";
    }

    private String normalizePriority(String value) {
        if (value == null) return "Medium";
        String lower = value.trim().toLowerCase();
        if (lower.startsWith("hi")) return "High";
        if (lower.startsWith("lo")) return "Low";
        return "Medium";
    }

    private String normalizeStatus(String value) {
        if (value == null || value.isBlank()) return "READY";
        String upper = value.trim().toUpperCase();
        return switch (upper) {
            case "PLANNED", "IN_PROGRESS", "DONE" -> upper;
            default -> "READY";
        };
    }

    public BacklogItemDto toDto(BacklogItem entity) {
        return new BacklogItemDto(
                entity.getId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getPriority(),
                readStringList(entity.getRequiredSkillsJson()),
                entity.getEstimatedHours(),
                entity.getStoryPoints(),
                readStringList(entity.getDependenciesJson()),
                entity.getStatus(),
                entity.getComplexity() != null ? entity.getComplexity() : inferComplexity(entity.getEstimatedHours()),
                entity.getAiEstimatedComplexity(),
                entity.getAiEstimatedStoryPoints(),
                entity.getAiEstimatedHours(),
                entity.getAiEstimationReason(),
                readStringList(entity.getAiRisksJson()),
                entity.isEstimateManuallyOverridden(),
                entity.isEstimateApproved(),
                entity.getActualHours(),
                entity.getSourceAbstractId()
        );
    }

    public List<String> readStringList(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
