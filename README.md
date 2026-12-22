# ResolveFlow — SLA-Driven IT Helpdesk & Incident Escalation Tracker

ResolveFlow is a full-stack enterprise IT helpdesk and incident escalation platform built with **Java 17**, **Spring Boot 3.5**, **Spring Security (RBAC + JWT)**, **Spring Data JPA**, **MySQL 8.0**, and a responsive **HTML5 / CSS3 / Vanilla JavaScript** frontend.

---

## 1. Architecture Overview

The backend strictly follows a **Layered Architecture**:

- `com.resolveflow.helpdesk.entity` — JPA entities (`User`, `Category`, `SlaPolicy`, `Ticket`, `TicketComment`, `TicketAuditLog`) and domain enums (`Role`, `Priority`, `TicketStatus` with transition matrix).
- `com.resolveflow.helpdesk.dto` — Immutable Java `record` DTOs for all request/response contracts with Jakarta Bean Validation.
- `com.resolveflow.helpdesk.repository` — Spring Data JPA repositories using `JOIN FETCH` queries to prevent N+1 issues.
- `com.resolveflow.helpdesk.security` — Stateless JWT authentication (`JwtService`, `JwtAuthenticationFilter`), `CustomUserDetailsService`, `UserPrincipal`, and `SecurityConfig` (`@EnableMethodSecurity` RBAC).
- `com.resolveflow.helpdesk.service` — Business logic (`AuthService`, `SlaPolicyService`, `TicketService`, `AuditLogService`, `DtoMapper`).
- `com.resolveflow.helpdesk.scheduler` — `SlaEscalationScheduler` (`@Scheduled(fixedRate = 60000)`) monitoring active SLA breaches.
- `com.resolveflow.helpdesk.controller` — REST API endpoints (`AuthController`, `PolicyAndCategoryController`, `TicketController`, `DashboardController`).
- `com.resolveflow.helpdesk.exception` — Custom domain exceptions and `@RestControllerAdvice` (`GlobalExceptionHandler`) producing standardized `ApiErrorResponse` payloads.

Static frontend pages are served from `src/main/resources/static/`:
- `index.html` — Dual-tab Login & Employee Registration with quick demo-account buttons.
- `dashboard.html` — Role-adaptive workspace (`EMPLOYEE`, `AGENT`, `LEAD`) with live SLA countdown timers, agent workload metrics, and SLA policy editor.
- `ticket-detail.html?id={id}` — Two-column ticket workspace with live SLA status card, threaded conversation (including staff-only internal notes), and vertical chronological audit timeline.

---

## 2. Database Schema & ER Summary (`schema.sql`)

Six normalized MySQL 8.0 tables (`InnoDB`, `utf8mb4`):

1. **`users`** — `id` (PK), `full_name`, `email` (UNIQUE), `password_hash`, `role` (`EMPLOYEE`, `AGENT`, `LEAD`), `department`, `active`, `created_at`. Index: `idx_users_role_active(role, active)`.
2. **`categories`** — `id` (PK), `name` (UNIQUE). Seeded: `Network & VPN`, `Hardware & Laptop`, `Software & Access`, `Portal & Login Issues`.
3. **`sla_policies`** — `id` (PK), `priority` (UNIQUE: `CRITICAL`, `HIGH`, `MEDIUM`, `LOW`), `response_time_minutes`, `resolution_time_minutes`.
4. **`tickets`** — `id` (PK), `ticket_code` (UNIQUE, e.g., `INC-1001`), `title`, `description`, `priority`, `status`, `category_id` (FK), `requester_id` (FK), `assignee_id` (FK nullable), `sla_due_at`, `paused_at`, `total_paused_minutes`, `is_escalated`, `escalation_reason`, `escalated_at`, `created_at`, `resolved_at`.
5. **`ticket_comments`** — `id` (PK), `ticket_id` (FK), `author_id` (FK), `content`, `is_internal_note`, `created_at`.
6. **`ticket_audit_logs`** — `id` (PK), `ticket_id` (FK), `actor_id` (FK nullable for system scheduler), `action_type`, `old_value`, `new_value`, `created_at`.

---

## 3. Core Business Rules

- **Configured Default SLA Policies:**
  - `CRITICAL`: Response `15m`, Resolution `60m` (1 hr)
  - `HIGH`: Response `60m`, Resolution `240m` (4 hrs)
  - `MEDIUM`: Response `240m`, Resolution `1440m` (24 hrs)
  - `LOW`: Response `480m`, Resolution `4320m` (72 hrs)
- **Least-Busy Agent Auto-Assignment:** New tickets count active tickets (`OPEN`, `IN_PROGRESS`, `PENDING_USER`) per active `AGENT`, assigning the agent with the lowest active workload (tie-broken by lowest user ID). `slaDueAt = createdAt + policy.resolutionTimeMinutes`.
- **Strict State Machine:**
  - `OPEN` -> `IN_PROGRESS` | `CLOSED`
  - `IN_PROGRESS` -> `PENDING_USER` | `RESOLVED`
  - `PENDING_USER` -> `IN_PROGRESS` (also triggered automatically when an `EMPLOYEE` replies)
  - `RESOLVED` -> `CLOSED` | `IN_PROGRESS` (reopened by employee)
- **SLA Pause/Resume Math:**
  - Entering `PENDING_USER` sets `pausedAt = LocalDateTime.now()`.
  - Returning to `IN_PROGRESS` calculates `pausedDuration = Duration.between(pausedAt, now)`, increments `totalPausedMinutes`, shifts `slaDueAt = slaDueAt.plus(pausedDuration)`, and clears `pausedAt = null`.
- **Escalation:** Background scheduler runs every 60 seconds and auto-escalates unpaused `OPEN` / `IN_PROGRESS` tickets past `slaDueAt` (`SYSTEM_AUTO_ESCALATION`). Agents can also trigger `MANUAL_ESCALATION` with a reason.

---

## 4. Setup & Running Instructions

### Prerequisites
- **Java 17+** (Project compiles with `--release 17`)
- **MySQL 8.0** running on `localhost:3306`
- Maven Wrapper (`mvnw` / `mvnw.cmd`) is included in the repository.

### 1. Configure MySQL Connection
Edit `src/main/resources/application.properties` (or set `DB_USERNAME` and `DB_PASSWORD` environment variables):

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/sla_helpdesk?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:root}
```

On startup, Hibernate (`ddl-auto=update`), `schema.sql`, and `data.sql` automatically initialize the schema and Indian corporate seed data idempotently.

### 2. Run Automated Tests (H2 In-Memory MySQL Mode)
```powershell
.\mvnw.cmd test
```

### 3. Run the Application
```powershell
.\mvnw.cmd spring-boot:run
```
Then open **http://localhost:8080/index.html** in your browser.

---

## 5. Seeded Demo Accounts (Password: `Demo@123`)

| Name | Email | Role | Department |
| :--- | :--- | :--- | :--- |
| Vikramaditya Rao | `vikram.rao@nexatech.in` | `LEAD` | IT Operations & Governance |
| Ananya Deshmukh | `ananya.deshmukh@nexatech.in` | `AGENT` | Infrastructure & Network Support |
| Rohan Kulkarni | `rohan.kulkarni@nexatech.in` | `AGENT` | Endpoint & Application Support |
| Priya Sharma | `priya.sharma@nexatech.in` | `EMPLOYEE` | Product Engineering (Bengaluru) |
| Karthik Iyer | `karthik.iyer@nexatech.in` | `EMPLOYEE` | Finance & Compliance (Mumbai) |

---

## 6. REST API Endpoints

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register a new `EMPLOYEE`, `AGENT`, or `LEAD` account (defaults to `EMPLOYEE`) |
| `POST` | `/api/auth/login` | Public | Authenticate and receive JWT + user profile |
| `GET` | `/api/auth/me` | Authenticated | Fetch current authenticated user profile |
| `GET` | `/api/categories` | Authenticated | List all ticket categories |
| `GET` | `/api/sla-policies` | Authenticated | List SLA policies by priority |
| `PUT` | `/api/sla-policies/{priority}` | `LEAD` | Update Response & Resolution SLA minutes |
| `POST` | `/api/tickets` | `EMPLOYEE` | Create ticket + auto-assign least-busy agent + SLA calc |
| `GET` | `/api/tickets` | Authenticated | Role-scoped ticket list (`status`, `priority`, `escalated` filters) |
| `GET` | `/api/tickets/{id}` | Scoped | Ticket detail, filtered comments, and chronological audit trail |
| `PATCH` | `/api/tickets/{id}/status` | Scoped | Transition ticket status + SLA pause/resume math |
| `PATCH` | `/api/tickets/{id}/assign` | `LEAD` | Manually reassign ticket to another active `AGENT` |
| `POST` | `/api/tickets/{id}/escalate` | `AGENT` | Manually escalate assigned ticket to Lead with reason |
| `POST` | `/api/tickets/{id}/comments` | Scoped | Post public reply or internal note (auto-resumes `PENDING_USER` on employee reply) |
| `GET` | `/api/dashboard/summary` | `AGENT`, `LEAD` | KPI counts and per-agent active workload breakdown |
| `GET` | `/api/users/agents` | `AGENT`, `LEAD` | List active support agents |
| `GET` | `/api/users` | `LEAD` | List all user accounts across the organization |
| `POST` | `/api/users` | `LEAD` | Provision a new `EMPLOYEE`, `AGENT`, or `LEAD` account |
| `PATCH` | `/api/users/{id}/active` | `LEAD` | Activate or deactivate a user account |
