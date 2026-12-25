-- SprintMind AI — PostgreSQL-compatible Relational Schema (Extended v2)
-- Backward compatible with existing employees, backlog_items, sprints, task_allocations tables.

CREATE TABLE IF NOT EXISTS employees (
    id                  VARCHAR(64) PRIMARY KEY,
    name                VARCHAR(120) NOT NULL,
    role                VARCHAR(80)  NOT NULL,
    experience_level    VARCHAR(20)  NOT NULL CHECK (experience_level IN ('Junior', 'Mid', 'Senior')),
    max_capacity_hours  NUMERIC(6, 2) NOT NULL CHECK (max_capacity_hours >= 0),
    skills_json         TEXT         NOT NULL DEFAULT '[]',
    avatar_color        VARCHAR(16)  DEFAULT '#6366f1',
    created_at          TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS backlog_items (
    id                        VARCHAR(64) PRIMARY KEY,
    title                     VARCHAR(200) NOT NULL,
    description               TEXT         NOT NULL DEFAULT '',
    priority                  VARCHAR(16)  NOT NULL CHECK (priority IN ('High', 'Medium', 'Low')),
    required_skills_json      TEXT         NOT NULL DEFAULT '[]',
    estimated_hours           NUMERIC(6, 2) NOT NULL CHECK (estimated_hours > 0),
    story_points              INTEGER      NOT NULL DEFAULT 3 CHECK (story_points >= 0),
    dependencies_json         TEXT         NOT NULL DEFAULT '[]',
    status                    VARCHAR(24)  NOT NULL DEFAULT 'READY'
                              CHECK (status IN ('READY', 'PLANNED', 'IN_PROGRESS', 'DONE')),
    complexity                VARCHAR(16)  DEFAULT 'MEDIUM',
    ai_estimated_complexity   VARCHAR(16)  DEFAULT NULL,
    ai_estimated_story_points INTEGER      DEFAULT NULL,
    ai_estimated_hours        NUMERIC(6, 2) DEFAULT NULL,
    ai_estimation_reason      TEXT         DEFAULT NULL,
    ai_risks_json             TEXT         NOT NULL DEFAULT '[]',
    estimate_manually_overridden BOOLEAN   NOT NULL DEFAULT FALSE,
    estimate_approved         BOOLEAN      NOT NULL DEFAULT FALSE,
    actual_hours              NUMERIC(6, 2) DEFAULT NULL,
    source_abstract_id        VARCHAR(64)  DEFAULT NULL,
    created_at                TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at                TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sprints (
    id                         VARCHAR(64) PRIMARY KEY,
    name                       VARCHAR(120) NOT NULL,
    goal                       TEXT         NOT NULL,
    duration_weeks             INTEGER      NOT NULL DEFAULT 2 CHECK (duration_weeks BETWEEN 1 AND 6),
    buffer_percentage          NUMERIC(5, 2) NOT NULL DEFAULT 15.00 CHECK (buffer_percentage BETWEEN 0 AND 40),
    total_team_capacity        NUMERIC(7, 2) NOT NULL DEFAULT 0,
    effective_capacity         NUMERIC(7, 2) NOT NULL DEFAULT 0,
    total_allocated_hours      NUMERIC(7, 2) NOT NULL DEFAULT 0,
    total_story_points         INTEGER       NOT NULL DEFAULT 0,
    status                     VARCHAR(24)   NOT NULL DEFAULT 'ACTIVE'
                               CHECK (status IN ('PLANNED', 'ACTIVE', 'COMPLETED', 'DELAYED')),
    start_date                 DATE          DEFAULT NULL,
    target_end_date            DATE          DEFAULT NULL,
    actual_end_date            DATE          DEFAULT NULL,
    completed_story_points     INTEGER       NOT NULL DEFAULT 0,
    actual_hours_total         NUMERIC(7, 2) DEFAULT NULL,
    ai_provider_used           VARCHAR(64)   NOT NULL DEFAULT 'heuristic',
    ai_model_used              VARCHAR(120)  NOT NULL DEFAULT 'deterministic-matcher-v1',
    ai_summary                 TEXT          DEFAULT '',
    unassigned_tasks_json      TEXT          NOT NULL DEFAULT '[]',
    risk_flags_json            TEXT          NOT NULL DEFAULT '[]',
    raw_prompt                 TEXT          DEFAULT '',
    raw_ai_response            TEXT          DEFAULT '',
    selected_employee_ids_json TEXT          NOT NULL DEFAULT '[]',
    created_at                 TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS task_allocations (
    id                   VARCHAR(64) PRIMARY KEY,
    sprint_id            VARCHAR(64) NOT NULL REFERENCES sprints(id) ON DELETE CASCADE,
    backlog_item_id      VARCHAR(64) NOT NULL REFERENCES backlog_items(id) ON DELETE CASCADE,
    assigned_employee_id VARCHAR(64) REFERENCES employees(id) ON DELETE SET NULL,
    estimated_hours      NUMERIC(6, 2) NOT NULL,
    actual_hours         NUMERIC(6, 2) DEFAULT NULL,
    story_points         INTEGER       NOT NULL DEFAULT 0,
    allocation_reason    TEXT          NOT NULL,
    skill_match_score    INTEGER       NOT NULL DEFAULT 0 CHECK (skill_match_score BETWEEN 0 AND 100),
    allocation_score     NUMERIC(6, 2) NOT NULL DEFAULT 0,
    score_breakdown_json TEXT          NOT NULL DEFAULT '{}',
    status               VARCHAR(24)   NOT NULL DEFAULT 'TODO'
                         CHECK (status IN ('TODO', 'IN_PROGRESS', 'REVIEW', 'DONE')),
    blocked              BOOLEAN       NOT NULL DEFAULT FALSE,
    delayed              BOOLEAN       NOT NULL DEFAULT FALSE,
    manually_overridden  BOOLEAN       NOT NULL DEFAULT FALSE,
    previous_employee_id VARCHAR(64)   DEFAULT NULL,
    created_at           TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_sprint_backlog_item UNIQUE (sprint_id, backlog_item_id)
);

CREATE TABLE IF NOT EXISTS project_abstracts (
    id                   VARCHAR(64) PRIMARY KEY,
    project_name         VARCHAR(180) NOT NULL,
    original_filename    VARCHAR(255) DEFAULT NULL,
    file_type            VARCHAR(16)  NOT NULL DEFAULT 'PASTED',
    extracted_text       TEXT         NOT NULL,
    character_count      INTEGER      NOT NULL DEFAULT 0,
    status               VARCHAR(24)  NOT NULL DEFAULT 'UPLOADED'
                         CHECK (status IN ('UPLOADED', 'ANALYZED', 'APPROVED', 'SPRINT_GENERATED')),
    analysis_json        TEXT         NOT NULL DEFAULT '{}',
    generated_tasks_json TEXT         NOT NULL DEFAULT '[]',
    approved_task_ids_json TEXT       NOT NULL DEFAULT '[]',
    provider_used        VARCHAR(64)  DEFAULT NULL,
    model_used           VARCHAR(120) DEFAULT NULL,
    created_at           TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sprint_predictions (
    id                       VARCHAR(64) PRIMARY KEY,
    sprint_id                VARCHAR(64) NOT NULL REFERENCES sprints(id) ON DELETE CASCADE,
    delay_probability        INTEGER     NOT NULL CHECK (delay_probability BETWEEN 0 AND 100),
    risk_level               VARCHAR(16) NOT NULL CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH')),
    predicted_status         VARCHAR(24) NOT NULL CHECK (predicted_status IN ('ON_TRACK', 'WATCH', 'AT_RISK', 'DELAYED')),
    expected_completion_date DATE        DEFAULT NULL,
    model_type               VARCHAR(48) NOT NULL DEFAULT 'RULE_BASED_BASELINE',
    risk_factors_json        TEXT        NOT NULL DEFAULT '[]',
    recommendations_json     TEXT        NOT NULL DEFAULT '[]',
    metrics_snapshot_json    TEXT        NOT NULL DEFAULT '{}',
    explanation              TEXT        NOT NULL DEFAULT '',
    created_at               TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

-- Safe ALTER migrations for pre-existing PostgreSQL installations
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS complexity VARCHAR(16) DEFAULT 'MEDIUM';
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimated_complexity VARCHAR(16);
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimated_story_points INTEGER;
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimated_hours NUMERIC(6, 2);
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_estimation_reason TEXT;
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS ai_risks_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS estimate_manually_overridden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS estimate_approved BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS actual_hours NUMERIC(6, 2);
ALTER TABLE backlog_items ADD COLUMN IF NOT EXISTS source_abstract_id VARCHAR(64);

ALTER TABLE sprints ADD COLUMN IF NOT EXISTS status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE sprints ADD COLUMN IF NOT EXISTS start_date DATE;
ALTER TABLE sprints ADD COLUMN IF NOT EXISTS target_end_date DATE;
ALTER TABLE sprints ADD COLUMN IF NOT EXISTS actual_end_date DATE;
ALTER TABLE sprints ADD COLUMN IF NOT EXISTS completed_story_points INTEGER NOT NULL DEFAULT 0;
ALTER TABLE sprints ADD COLUMN IF NOT EXISTS actual_hours_total NUMERIC(7, 2);

ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS actual_hours NUMERIC(6, 2);
ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS allocation_score NUMERIC(6, 2) NOT NULL DEFAULT 0;
ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS score_breakdown_json TEXT NOT NULL DEFAULT '{}';
ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS blocked BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE task_allocations ADD COLUMN IF NOT EXISTS delayed BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_allocations_sprint ON task_allocations(sprint_id);
CREATE INDEX IF NOT EXISTS idx_allocations_employee ON task_allocations(assigned_employee_id);
CREATE INDEX IF NOT EXISTS idx_backlog_priority ON backlog_items(priority);
CREATE INDEX IF NOT EXISTS idx_predictions_sprint ON sprint_predictions(sprint_id);
CREATE INDEX IF NOT EXISTS idx_abstracts_status ON project_abstracts(status);
