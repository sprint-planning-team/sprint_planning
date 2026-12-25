package com.sprintmind.service;

import com.sprintmind.dto.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class CsvImportExportService {

    public BulkImportResult importEmployeesCsv(String csvContent, EmployeeService employeeService) {
        List<String> lines = splitLines(csvContent);
        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty()) continue;
            if (i == 0 && line.toLowerCase().contains("name") && line.toLowerCase().contains("role")) continue;

            try {
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 5) {
                    skipped++;
                    errors.add("Row " + (i + 1) + ": expected at least 5 columns (id,name,role,experience_level,max_capacity_hours,skills)");
                    continue;
                }
                String id = cols.get(0).trim();
                String name = cols.get(1).trim();
                String role = cols.get(2).trim();
                String exp = cols.get(3).trim();
                double maxCap = Double.parseDouble(cols.get(4).trim());
                String skillsRaw = cols.size() > 5 ? cols.get(5).trim() : "";

                List<SkillEntry> skills = parseSkillsString(skillsRaw);
                employeeService.upsert(new EmployeeDto(id, name, role, exp, maxCap, skills, null));
                imported++;
            } catch (Exception ex) {
                skipped++;
                errors.add("Row " + (i + 1) + ": " + ex.getMessage());
            }
        }
        return new BulkImportResult(imported, skipped, errors);
    }

    public BulkImportResult importBacklogCsv(String csvContent, BacklogService backlogService) {
        List<String> lines = splitLines(csvContent);
        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty()) continue;
            if (i == 0 && line.toLowerCase().contains("title") && line.toLowerCase().contains("priority")) continue;

            try {
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 6) {
                    skipped++;
                    errors.add("Row " + (i + 1) + ": expected columns (id,title,description,priority,required_skills,estimated_hours,story_points,dependencies)");
                    continue;
                }
                String id = cols.get(0).trim();
                String title = cols.get(1).trim();
                String desc = cols.get(2).trim();
                String priority = cols.get(3).trim();
                List<String> skills = splitPipeOrSemicolon(cols.get(4));
                double hours = Double.parseDouble(cols.get(5).trim());
                int points = cols.size() > 6 && !cols.get(6).isBlank() ? Integer.parseInt(cols.get(6).trim()) : Math.max(1, (int) Math.round(hours / 3.0));
                List<String> deps = cols.size() > 7 ? splitPipeOrSemicolon(cols.get(7)) : List.of();

                backlogService.upsert(new BacklogItemDto(id, title, desc, priority, skills, hours, points, deps, "READY"));
                imported++;
            } catch (Exception ex) {
                skipped++;
                errors.add("Row " + (i + 1) + ": " + ex.getMessage());
            }
        }
        return new BulkImportResult(imported, skipped, errors);
    }

    public String exportSprintCsv(SprintResponseDto sprint) {
        StringBuilder sb = new StringBuilder();
        sb.append("sprint_id,sprint_name,task_id,task_title,priority,assigned_employee_id,assigned_employee_name,role,estimated_hours,story_points,skill_match_score,status,manually_overridden,allocation_reason\n");
        for (TaskAllocationDto a : sprint.allocations()) {
            sb.append(csv(sprint.id())).append(',')
              .append(csv(sprint.name())).append(',')
              .append(csv(a.backlogItemId())).append(',')
              .append(csv(a.taskTitle())).append(',')
              .append(csv(a.priority())).append(',')
              .append(csv(a.assignedEmployeeId())).append(',')
              .append(csv(a.assignedEmployeeName())).append(',')
              .append(csv(a.assignedEmployeeRole())).append(',')
              .append(a.estimatedHours()).append(',')
              .append(a.storyPoints()).append(',')
              .append(a.skillMatchScore()).append(',')
              .append(csv(a.status())).append(',')
              .append(a.manuallyOverridden()).append(',')
              .append(csv(a.allocationReason()))
              .append('\n');
        }
        return sb.toString();
    }

    private List<SkillEntry> parseSkillsString(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        List<SkillEntry> out = new ArrayList<>();
        for (String token : raw.split("[;|]")) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            if (t.contains(":")) {
                String[] parts = t.split(":", 2);
                out.add(new SkillEntry(parts[0].trim(), parts[1].trim()));
            } else {
                out.add(new SkillEntry(t, "Intermediate"));
            }
        }
        return out;
    }

    private List<String> splitPipeOrSemicolon(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split("[;|]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private List<String> splitLines(String content) {
        return Arrays.asList(content.replace("\r\n", "\n").replace("\r", "\n").split("\n"));
    }

    private List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                fields.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        fields.add(cur.toString());
        return fields;
    }

    private String csv(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}
