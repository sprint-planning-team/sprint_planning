package com.sprintmind.config;

import com.sprintmind.dto.BacklogItemDto;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.dto.SkillEntry;
import com.sprintmind.dto.SprintGenerateRequest;
import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.repository.EmployeeRepository;
import com.sprintmind.repository.SprintRepository;
import com.sprintmind.service.BacklogService;
import com.sprintmind.service.EmployeeService;
import com.sprintmind.service.SprintService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(1)
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Value("${app.seed-enabled:true}")
    private boolean seedEnabled;

    private final EmployeeRepository employeeRepository;
    private final BacklogItemRepository backlogItemRepository;
    private final SprintRepository sprintRepository;
    private final EmployeeService employeeService;
    private final BacklogService backlogService;
    private final SprintService sprintService;

    public DataInitializer(
            EmployeeRepository employeeRepository,
            BacklogItemRepository backlogItemRepository,
            SprintRepository sprintRepository,
            EmployeeService employeeService,
            BacklogService backlogService,
            SprintService sprintService
    ) {
        this.employeeRepository = employeeRepository;
        this.backlogItemRepository = backlogItemRepository;
        this.sprintRepository = sprintRepository;
        this.employeeService = employeeService;
        this.backlogService = backlogService;
        this.sprintService = sprintService;
    }

    @Override
    public void run(String... args) {
        if (!seedEnabled) return;

        if (employeeRepository.count() == 0) {
            seedEmployees();
            log.info("Seeded 6 sample employees.");
        }
        if (backlogItemRepository.count() == 0) {
            seedBacklog();
            log.info("Seeded 12 sample backlog tasks.");
        }
        if (sprintRepository.count() == 0) {
            sprintService.generateSprint(new SprintGenerateRequest(
                    "Sprint 24 — Checkout & Reliability",
                    "Launch OAuth2 SSO login, harden payment webhook reliability, and ship the real-time analytics dashboard.",
                    2,
                    15.0,
                    List.of(),
                    List.of(),
                    "heuristic"
            ));
            log.info("Seeded initial demo sprint plan.");
        }
    }

    private void seedEmployees() {
        List<EmployeeDto> employees = List.of(
                new EmployeeDto("EMP-101", "Priya Sharma", "Backend Dev", "Senior", 32,
                        List.of(new SkillEntry("Java", "Expert"), new SkillEntry("Spring Boot", "Expert"),
                                new SkillEntry("PostgreSQL", "Expert"), new SkillEntry("REST API", "Expert")), "#6366f1"),
                new EmployeeDto("EMP-102", "Marcus Vance", "Frontend Dev", "Senior", 30,
                        List.of(new SkillEntry("React", "Expert"), new SkillEntry("TypeScript", "Expert"),
                                new SkillEntry("Tailwind CSS", "Expert"), new SkillEntry("Accessibility", "Intermediate")), "#0ea5e9"),
                new EmployeeDto("EMP-103", "Elena Rostova", "Full-Stack Dev", "Mid", 28,
                        List.of(new SkillEntry("Java", "Intermediate"), new SkillEntry("React", "Intermediate"),
                                new SkillEntry("Node.js", "Expert"), new SkillEntry("PostgreSQL", "Intermediate")), "#10b981"),
                new EmployeeDto("EMP-104", "David Chen", "DevOps Engineer", "Senior", 26,
                        List.of(new SkillEntry("Docker", "Expert"), new SkillEntry("Kubernetes", "Expert"),
                                new SkillEntry("CI/CD", "Expert"), new SkillEntry("AWS", "Expert"), new SkillEntry("Terraform", "Intermediate")), "#f59e0b"),
                new EmployeeDto("EMP-105", "Aisha Patel", "QA Engineer", "Mid", 30,
                        List.of(new SkillEntry("Playwright", "Expert"), new SkillEntry("API Testing", "Expert"),
                                new SkillEntry("Cypress", "Intermediate"), new SkillEntry("Performance Testing", "Intermediate")), "#ec4899"),
                new EmployeeDto("EMP-106", "Lucas Meyer", "Frontend Dev", "Junior", 28,
                        List.of(new SkillEntry("React", "Intermediate"), new SkillEntry("Tailwind CSS", "Intermediate"),
                                new SkillEntry("JavaScript", "Intermediate"), new SkillEntry("Unit Testing", "Beginner")), "#8b5cf6")
        );
        employees.forEach(employeeService::create);
    }

    private void seedBacklog() {
        List<BacklogItemDto> items = List.of(
                new BacklogItemDto("TASK-201", "OAuth2 & SSO Authentication API",
                        "Implement JWT token refresh, RBAC guards, and Google SSO login endpoints in Spring Boot.",
                        "High", List.of("Java", "Spring Boot", "REST API"), 14, 5, List.of(), "READY"),
                new BacklogItemDto("TASK-202", "Payment Webhook Idempotency",
                        "Ensure Stripe webhook retries are idempotent with PostgreSQL advisory locks and dead-letter logging.",
                        "High", List.of("Java", "PostgreSQL", "Spring Boot"), 12, 5, List.of("TASK-201"), "READY"),
                new BacklogItemDto("TASK-203", "Real-Time Sprint Analytics UI",
                        "Build responsive velocity charts, burndown cards, and filter controls in React + Tailwind.",
                        "High", List.of("React", "TypeScript", "Tailwind CSS"), 14, 5, List.of(), "READY"),
                new BacklogItemDto("TASK-204", "Zero-Downtime Kubernetes Rollout",
                        "Configure readiness probes, HPA autoscaling, and blue-green CI/CD deployment pipeline.",
                        "High", List.of("Kubernetes", "Docker", "CI/CD"), 12, 5, List.of(), "READY"),
                new BacklogItemDto("TASK-205", "E2E Checkout Regression Suite",
                        "Author Playwright tests covering SSO sign-in, cart checkout, and webhook failure recovery.",
                        "High", List.of("Playwright", "API Testing"), 12, 5, List.of("TASK-201", "TASK-202"), "READY"),
                new BacklogItemDto("TASK-206", "CSV & JSON Bulk Importer UI",
                        "Add drag-and-drop file upload with live row preview and validation error reporting.",
                        "Medium", List.of("React", "Tailwind CSS", "JavaScript"), 10, 3, List.of(), "READY"),
                new BacklogItemDto("TASK-207", "Notification Preferences Service",
                        "Create REST endpoints and database table for email/Slack sprint reminder preferences.",
                        "Medium", List.of("Node.js", "PostgreSQL", "REST API"), 10, 3, List.of(), "READY"),
                new BacklogItemDto("TASK-208", "Load Test Sprint Generation API",
                        "Benchmark /api/sprints/generate under 100 concurrent requests and document p95 latency.",
                        "Medium", List.of("Performance Testing", "API Testing"), 10, 3, List.of("TASK-202"), "READY"),
                new BacklogItemDto("TASK-209", "AWS CloudWatch Observability Stack",
                        "Add Terraform modules for structured log aggregation, error alarms, and latency dashboards.",
                        "Medium", List.of("AWS", "Terraform", "Docker"), 10, 3, List.of("TASK-204"), "READY"),
                new BacklogItemDto("TASK-210", "WCAG AA Accessibility Audit",
                        "Audit keyboard navigation, focus traps, contrast ratios, and ARIA labels across modals.",
                        "Low", List.of("Accessibility", "React"), 8, 2, List.of("TASK-203"), "READY"),
                new BacklogItemDto("TASK-211", "Onboarding Empty-State Illustrations",
                        "Add clean onboarding cards and guided tips for teams with no backlog items yet.",
                        "Low", List.of("React", "Tailwind CSS"), 8, 2, List.of(), "READY"),
                new BacklogItemDto("TASK-212", "Legacy Export Endpoint Deprecation",
                        "Add sunset headers, migration docs, and smoke checks for the deprecated v1 CSV export.",
                        "Low", List.of("Java", "REST API", "API Testing"), 10, 3, List.of(), "READY")
        );
        items.forEach(backlogService::create);
    }
}
