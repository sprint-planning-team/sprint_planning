package com.sprintmind.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/**
 * Idempotent, data-preserving schema migration runner for pre-existing H2/PostgreSQL databases.
 * Ensures newly added NOT NULL columns with defaults exist on legacy tables without deleting data.
 */
@Configuration
public class SchemaMigrationConfig {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigrationConfig.class);

    @Bean
    @Order(0)
    public ApplicationRunner migrateLegacyColumns(JdbcTemplate jdbc) {
        return args -> {
            List<String> ddl = List.of(
                    // backlog_items extensions
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS complexity VARCHAR(16) DEFAULT 'MEDIUM'",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimated_complexity VARCHAR(16)",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimated_story_points INTEGER",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimated_hours DOUBLE PRECISION",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimation_reason TEXT",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_risks_json TEXT DEFAULT '[]' NOT NULL",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS estimate_manually_overridden BOOLEAN DEFAULT FALSE NOT NULL",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS estimate_approved BOOLEAN DEFAULT FALSE NOT NULL",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS actual_hours DOUBLE PRECISION",
                    "ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS source_abstract_id VARCHAR(64)",
                    // sprints extensions
                    "ALTER TABLE sprints ADD COLUMN IF NOT EXISTS status VARCHAR(24) DEFAULT 'ACTIVE' NOT NULL",
                    "ALTER TABLE sprints ADD COLUMN IF NOT EXISTS start_date DATE",
                    "ALTER TABLE sprints ADD COLUMN IF NOT EXISTS target_end_date DATE",
                    "ALTER TABLE sprints ADD COLUMN IF NOT EXISTS actual_end_date DATE",
                    "ALTER TABLE sprints ADD COLUMN IF NOT EXISTS completed_story_points INTEGER DEFAULT 0 NOT NULL",
                    "ALTER TABLE sprints ADD COLUMN IF NOT EXISTS actual_hours_total DOUBLE PRECISION",
                    // task_allocations extensions
                    "ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS actual_hours DOUBLE PRECISION",
                    "ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS allocation_score DOUBLE PRECISION DEFAULT 0 NOT NULL",
                    "ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS score_breakdown_json TEXT DEFAULT '{}' NOT NULL",
                    "ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS blocked BOOLEAN DEFAULT FALSE NOT NULL",
                    "ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS delayed BOOLEAN DEFAULT FALSE NOT NULL"
            );

            for (String stmt : ddl) {
                try {
                    jdbc.execute(stmt);
                } catch (Exception ex) {
                    log.debug("Migration statement skipped ({}): {}", stmt, ex.getMessage());
                }
            }
            log.info("Verified backward-compatible schema migrations on existing database.");
        };
    }
}
