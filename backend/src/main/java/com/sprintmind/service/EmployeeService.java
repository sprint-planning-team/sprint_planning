package com.sprintmind.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.dto.SkillEntry;
import com.sprintmind.entity.Employee;
import com.sprintmind.exception.ResourceNotFoundException;
import com.sprintmind.repository.EmployeeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class EmployeeService {

    private static final String[] PALETTE = {
            "#6366f1", "#0ea5e9", "#10b981", "#f59e0b", "#ec4899", "#8b5cf6", "#14b8a6", "#f97316"
    };

    private final EmployeeRepository repository;
    private final ObjectMapper objectMapper;

    public EmployeeService(EmployeeRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public List<EmployeeDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    public EmployeeDto findById(String id) {
        return toDto(getEntity(id));
    }

    public Employee getEntity(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + id));
    }

    @Transactional
    public EmployeeDto create(EmployeeDto dto) {
        Employee entity = new Employee();
        String id = (dto.id() == null || dto.id().isBlank())
                ? "EMP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase()
                : dto.id().trim();
        entity.setId(id);
        applyDto(entity, dto);
        return toDto(repository.save(entity));
    }

    @Transactional
    public EmployeeDto update(String id, EmployeeDto dto) {
        Employee entity = getEntity(id);
        applyDto(entity, dto);
        return toDto(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("Employee not found: " + id);
        }
        repository.deleteById(id);
    }

    @Transactional
    public EmployeeDto upsert(EmployeeDto dto) {
        if (dto.id() != null && !dto.id().isBlank() && repository.existsById(dto.id().trim())) {
            return update(dto.id().trim(), dto);
        }
        return create(dto);
    }

    private void applyDto(Employee entity, EmployeeDto dto) {
        entity.setName(dto.name().trim());
        entity.setRole(dto.role().trim());
        entity.setExperienceLevel(normalizeExperience(dto.experienceLevel()));
        entity.setMaxCapacityHours(Math.max(0, dto.maxCapacityHours()));
        List<SkillEntry> skills = dto.skills() != null ? dto.skills() : List.of();
        entity.setSkillsJson(writeJson(skills));
        if (dto.avatarColor() != null && !dto.avatarColor().isBlank()) {
            entity.setAvatarColor(dto.avatarColor().trim());
        } else if (entity.getAvatarColor() == null || entity.getAvatarColor().isBlank()) {
            int idx = Math.abs(entity.getName().hashCode()) % PALETTE.length;
            entity.setAvatarColor(PALETTE[idx]);
        }
    }

    private String normalizeExperience(String value) {
        if (value == null) return "Mid";
        String lower = value.trim().toLowerCase();
        if (lower.startsWith("jun")) return "Junior";
        if (lower.startsWith("sen")) return "Senior";
        return "Mid";
    }

    public EmployeeDto toDto(Employee entity) {
        return new EmployeeDto(
                entity.getId(),
                entity.getName(),
                entity.getRole(),
                entity.getExperienceLevel(),
                entity.getMaxCapacityHours(),
                readSkills(entity.getSkillsJson()),
                entity.getAvatarColor()
        );
    }

    public List<SkillEntry> readSkills(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<SkillEntry>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
