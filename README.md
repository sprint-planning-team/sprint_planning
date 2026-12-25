<<<<<<< HEAD
# SprintMind AI — Sprint Planning & Intelligent Resource Allocation System

A full-stack **AI-Powered Sprint Planning & Intelligent Resource Allocation** web application built with **React 18 (Vite) + Tailwind CSS + Recharts + Lucide Icons** on the frontend and **Java 21 + Spring Boot 3 + Spring Data JPA (H2 / PostgreSQL)** on the backend, with strict **Structured JSON Outputs** via **Google Gemini** or **OpenAI** (plus deterministic, transparent fallback engines so every workflow works out of the box without an API key).

## Implemented Capabilities

1. **AI-Based Task Complexity Estimation** (`TaskEstimationService`)
   - Analyses title, description, required skills, dependencies, and expected functionality.
   - Returns strictly structured JSON: `complexity` (`LOW` | `MEDIUM` | `HIGH`), Fibonacci `storyPoints` (`1, 2, 3, 5, 8, 13`), `estimatedHours`, `requiredSkills`, `risks`, and `reason`.
   - Supports manual override & lock (`PUT /api/backlog/{id}/estimate`) so AI never silently overwrites manually approved estimates.
2. **Project Abstract Upload → Analyze → Review → Sprint Generation** (`DocumentTextExtractorService`, `AbstractAnalysisService`, `SprintGenerationService`)
   - Uploads **PDF** (Apache PDFBox 3), **DOCX** (Apache POI), or **TXT** project abstracts (`POST /api/projects/abstract/upload`).
   - Extracts requirements, modules, and reviewable tasks (`POST /api/projects/abstract/analyze`) clearly marking inferred tasks.
   - Lets users edit, approve, reject, or regenerate individual tasks **before** allocating any employees.
   - Generates an optimized sprint strictly from approved tasks and selected employees (`POST /api/sprints/generate-from-abstract`).
3. **Intelligent Weighted Employee Allocation** (`EmployeeAllocationService`)
   - Configurable scoring weights (default: **40%** skill match, **30%** available capacity, **20%** experience suitability, **10%** workload balance) + `allowSkillMismatch` gating policy.
   - Stores transparent `allocationScore` and `scoreBreakdown` per task, enforces hard capacity protection, flags overloaded members & unassigned tasks, and recalculates risks after manual reassignment.
4. **Sprint Delay Prediction** (`SprintDelayPredictionService`)
   - Transparent, explainable **`RULE_BASED_BASELINE`** model (explicitly labeled as estimated risk — not a trained ML model yet).
   - Evaluates total/completed/remaining tasks, blocked & delayed tasks, overloaded employees, unresolved dependencies, schedule pacing, and historical completion rates when available.
   - Persists every snapshot in `sprint_predictions` to support future ML training pipelines.
5. **Analytical Insights Dashboard** (`SprintAnalyticsService`, `AnalyticsView.jsx`)
   - Real database-backed visualizations using Recharts with date-range & sprint filters.
   - Sprint performance KPIs, planned vs completed story points & delay trends, employee workload distribution, task complexity/priority/status breakdowns, and honest empty states when actual hours or historical sprints are absent.
6. **Core Management & Existing Features (Preserved)**
   - Employee Directory CRUD + CSV/JSON import.
   - Product Backlog CRUD + CSV/JSON import.
   - Sprint Board (Card Grid & Kanban) with explainable AI Allocation Reason callouts, task monitoring (actual hours, blocked/delayed toggles), sprint lifecycle status (`PLANNED`, `ACTIVE`, `COMPLETED`, `DELAYED`), AI JSON inspector, and CSV/JSON export.
   - Full Abstract-to-Sprint multi-sprint planner endpoint (`POST /api/projects/plan` & `GET /api/projects/plan/schema`).

## Database Schema (v2 — Backward Compatible)

PostgreSQL-compatible DDL at [`backend/src/main/resources/schema.sql`](backend/src/main/resources/schema.sql):
- `employees`
- `backlog_items` (extended with complexity, AI estimate fields, manual override/approval flags, `actual_hours`, `source_abstract_id`)
- `sprints` (extended with `status`, `start_date`, `target_end_date`, `actual_end_date`, `completed_story_points`, `actual_hours_total`)
- `task_allocations` (extended with `actual_hours`, `allocation_score`, `score_breakdown_json`, `blocked`, `delayed`)
- `project_abstracts` (stores uploaded document metadata, extracted text, analysis JSON, reviewable tasks, approved IDs)
- `sprint_predictions` (persists delay predictions, risk factors, recommendations, metrics snapshots for future ML training)

## REST API Reference

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/api/health` | Health status, AI provider config, record counts |
| `GET/POST/PUT/DELETE` | `/api/employees` (+ `/import`, `/import-csv`) | Employee CRUD & bulk upload |
| `GET/POST/PUT/DELETE` | `/api/backlog` (+ `/import`, `/import-csv`) | Backlog CRUD & bulk upload |
| `POST` | `/api/tasks/estimate` | AI task complexity estimation (locks manual overrides) |
| `PUT` | `/api/backlog/{id}/estimate` | Manual estimate override, approval lock & actual hours |
| `POST` | `/api/projects/abstract/upload` | Upload PDF, DOCX, or TXT project abstract |
| `POST` | `/api/projects/abstract/analyze` | Analyze abstract into reviewable tasks |
| `GET` | `/api/projects/abstracts` / `/{id}` | List or retrieve saved abstracts |
| `PUT` | `/api/projects/abstracts/{id}/tasks/{taskId}` | Edit, approve, or reject a generated task |
| `POST` | `/api/projects/abstracts/{id}/approve-all` | Approve all non-rejected generated tasks |
| `POST` | `/api/projects/abstracts/{id}/tasks/{taskId}/regenerate` | Regenerate a single task estimate |
| `POST` | `/api/projects/plan` | Complete Abstract-to-Sprint multi-sprint JSON plan |
| `GET` | `/api/projects/plan/schema` | Discover enums and JSON schema |
| `POST` | `/api/sprints/generate` | Generate sprint from backlog (accepts custom `weights`) |
| `POST` | `/api/sprints/generate-from-abstract` | Generate sprint strictly from approved abstract tasks |
| `PATCH` | `/api/sprints/{id}/status` | Update sprint status (`PLANNED`/`ACTIVE`/`COMPLETED`/`DELAYED`) |
| `PATCH` | `/api/sprints/{sprintId}/allocations/{allocId}/reassign` | Manual reassignment (recalculates score & risks) |
| `PATCH` | `/api/sprints/{sprintId}/allocations/{allocId}/tracking` | Update task status, actual hours, blocked, delayed |
| `POST` | `/api/sprints/{id}/predict-delay` | Compute & persist rule-based delay prediction |
| `GET` | `/api/sprints/{id}/predictions` | Retrieve prediction history for a sprint |
| `GET` | `/api/allocation/weights` | Default configurable allocation weights |
| `GET` | `/api/analytics/overview` | Sprint performance KPIs, trends & task distributions |
| `GET` | `/api/analytics/employees` | Employee workload & completion analytics |
| `GET` | `/api/analytics/sprints` | Per-sprint metrics & latest delay risks |
| `GET` | `/api/analytics/tasks` | Task breakdowns & estimated vs actual variance |

## Running Locally

### Environment Variables (optional — for live LLM calls)
```powershell
$env:AI_PROVIDER="gemini"        # or "openai"
$env:GEMINI_API_KEY="your-key"   # never commit or expose in frontend code
$env:OPENAI_API_KEY="your-key"
```

### Backend (Java 21 + Spring Boot 3)
```powershell
cd backend
mvn test package
java -jar target/sprintmind-backend-1.0.0.jar
```
Runs at `http://localhost:8080` (H2 console at `http://localhost:8080/h2-console`). To use PostgreSQL 16:
```powershell
docker compose up -d
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

### Frontend (React 18 + Vite 6)
```powershell
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173`.

## Automated Tests

- `EmployeeAllocationServiceTest` — weighted scoring, skill mismatch gating, max capacity protection.
- `TaskEstimationServiceTest` — complexity classification, Fibonacci snapping, manual override lock.
- `SprintDelayPredictionServiceTest` — high-risk blocked/overloaded sprint & completed low-risk sprint.
- `SprintMindApiIntegrationTest` — `@SpringBootTest` + `MockMvc` end-to-end test covering upload, analyze, review/approve, generate-from-abstract, task estimation, delay prediction, analytics endpoints, and unsupported file rejection.
=======
# Sprint_planning
>>>>>>> 1d2eb5896384c04e90fac3e479b8b381677cefa7
