# Workflow Automation Engine

A production-ready backend for a **Workflow Automation Engine** built with
**Spring Boot 3**, **Java 17**, **Spring Data JPA**, and **H2** (in-memory).

---

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                         REST API Layer                          │
│  WorkflowController  StepController  RuleController             │
│  ExecutionController  (/trigger sync + /trigger/async)          │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────────┐
│                       Service Layer                             │
│  WorkflowService  StepService  RuleService  ExecutionService    │
└──────────┬─────────────────────────────────┬───────────────────┘
           │                                 │
┌──────────▼──────────┐         ┌────────────▼──────────────────┐
│    Engine Layer     │         │         Async Layer            │
│  WorkflowExecutor   │         │  AsyncWorkflowLauncher         │
│  RuleEngine         │         │  RetryScheduler                │
└──────────┬──────────┘         └───────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────────┐
│                    Repository Layer (JPA)                       │
│  WorkflowRepo  StepRepo  RuleRepo  ExecutionRepo               │
└──────────┬──────────────────────────────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────────┐
│                  H2 In-Memory Database                          │
│   workflows   steps   rules   executions                        │
└─────────────────────────────────────────────────────────────────┘
```

---

## Tech Stack

| Component  | Technology                    |
|-----------|-------------------------------|
| Language   | Java 17                       |
| Framework  | Spring Boot 3.2               |
| Persistence| Spring Data JPA / Hibernate   |
| Database   | H2 (in-memory, swap-ready)    |
| Build      | Maven                         |
| Boilerplate| Lombok                        |
| Testing    | JUnit 5, Mockito, MockMvc     |

---

## Project Structure (32 production files, 13 test files)

```
src/main/java/com/workflow/engine/
├── WorkflowEngineApplication.java
├── async/
│   ├── AsyncWorkflowLauncher.java   # @Async fire-and-forget wrapper
│   └── RetryScheduler.java          # @Scheduled retry poller (every 30s)
├── config/
│   ├── AsyncConfig.java             # Thread pool: core=4, max=16, queue=100
│   ├── GlobalExceptionHandler.java  # @RestControllerAdvice: 404/409/422/500
│   └── JacksonConfig.java           # LocalDateTime ISO serialization
├── controller/
│   ├── WorkflowController.java      # CRUD + toggle-active
│   ├── StepController.java          # CRUD + bulk-delete by workflow
│   ├── RuleController.java          # CRUD + bulk-delete by step
│   └── ExecutionController.java     # /trigger, /trigger/async, /cancel, /retry
├── dto/
│   ├── ApiResponse.java             # Generic {success, message, data, error}
│   ├── WorkflowDto.java             # Nested Request / Response
│   ├── StepDto.java
│   ├── RuleDto.java
│   └── ExecutionDto.java
├── engine/
│   ├── RuleEngine.java              # DSL condition evaluator
│   └── WorkflowExecutor.java        # Step-loop driver + retry logic
├── entity/
│   ├── Workflow.java
│   ├── Step.java
│   ├── Rule.java
│   └── Execution.java
├── enums/
│   ├── StepType.java                # START END TASK DECISION HTTP_CALL SCRIPT WAIT NOTIFICATION PARALLEL
│   └── ExecutionStatus.java         # PENDING RUNNING PAUSED COMPLETED FAILED CANCELLED RETRYING
├── init/
│   └── DataInitializer.java         # Seeds "Order Approval Workflow" on startup
├── repository/
│   ├── WorkflowRepository.java
│   ├── StepRepository.java
│   ├── RuleRepository.java
│   └── ExecutionRepository.java
└── service/
    ├── WorkflowService.java
    ├── StepService.java
    ├── RuleService.java
    └── ExecutionService.java
```

---

## Getting Started

### Run
```bash
mvn spring-boot:run
```
- API base:   `http://localhost:8080`
- H2 console: `http://localhost:8080/h2-console`
  - JDBC URL: `jdbc:h2:mem:workflowdb`  |  User: `sa`  |  Password: _(empty)_

### Test
```bash
mvn test
```

---

## Data Model

### Workflow
| Field       | Type    | Notes                        |
|-------------|---------|------------------------------|
| id          | UUID    | PK, auto-generated           |
| name        | String  | Unique together with version |
| version     | Integer | ≥ 1                          |
| isActive    | Boolean | Default true                 |
| inputSchema | TEXT    | JSON schema (optional)       |
| startStepId | UUID    | FK → steps.id                |

### Step
| Field     | Type    | Notes                              |
|-----------|---------|------------------------------------|
| id        | UUID    | PK, auto-generated                 |
| workflowId| UUID    | FK → workflows.id                  |
| name      | String  |                                    |
| stepType  | Enum    | START/END/TASK/DECISION/...        |
| stepOrder | Integer | Display/debug ordering             |
| metadata  | TEXT    | JSON config for the step handler   |

### Rule
| Field      | Type    | Notes                               |
|------------|---------|-------------------------------------|
| id         | UUID    | PK, auto-generated                  |
| stepId     | UUID    | FK → steps.id (the "from" step)     |
| condition  | String  | DSL expression (see below)          |
| nextStepId | UUID    | FK → steps.id  (null = terminal)    |
| priority   | Integer | Lower = evaluated first             |

### Execution
| Field          | Type      | Notes                        |
|----------------|-----------|------------------------------|
| id             | UUID      | PK, auto-generated           |
| workflowId     | UUID      | FK → workflows.id            |
| workflowVersion| Integer   | Snapshot at trigger time     |
| status         | Enum      | See lifecycle below          |
| data           | TEXT      | JSON payload (mutable)       |
| logs           | TEXT      | Timestamped append-only log  |
| currentStepId  | UUID      | Last processed step          |
| retries        | Integer   | Retry attempt counter        |
| triggeredBy    | String    | User / system identifier     |
| startedAt      | Timestamp | Auto on create               |
| endedAt        | Timestamp | Set on terminal state        |

---

## Rule Condition DSL

Rules are evaluated in ascending `priority` order — the **first matching rule wins**.

| Pattern                        | Example                          |
|--------------------------------|----------------------------------|
| `DEFAULT`                      | Always matches (use as fallback) |
| `data.<key> == '<value>'`      | `data.status == 'APPROVED'`      |
| `data.<key> != '<value>'`      | `data.status != 'REJECTED'`      |
| `data.<key> > <number>`        | `data.amount > 1000`             |
| `data.<key> >= <number>`       | `data.amount >= 500`             |
| `data.<key> < <number>`        | `data.retries < 3`               |
| `data.<key> <= <number>`       | `data.score <= 50`               |
| `data.<key> == true/false`     | `data.approved == true`          |
| `data.<key> != null`           | `data.orderId != null`           |
| `data.<parent>.<child> == 'v'` | `data.order.status == 'PAID'`    |

---

## REST API Reference

### Workflows  `POST|GET|PUT|PATCH|DELETE  /api/v1/workflows`

| Method | Path                      | Description                    |
|--------|---------------------------|--------------------------------|
| POST   | `/`                       | Create workflow                |
| GET    | `/`                       | List all (`?active=true`, `?name=X`) |
| GET    | `/{id}`                   | Get by ID                      |
| GET    | `/active/latest?name=X`   | Latest active version by name  |
| PUT    | `/{id}`                   | Full update                    |
| PATCH  | `/{id}/toggle-active`     | Flip isActive flag             |
| DELETE | `/{id}`                   | Delete                         |

### Steps  `/api/v1/steps`

| Method | Path                     | Description                      |
|--------|--------------------------|----------------------------------|
| POST   | `/`                      | Create step                      |
| GET    | `/`                      | List all (`?workflowId=X`)       |
| GET    | `/{id}`                  | Get by ID                        |
| PUT    | `/{id}`                  | Update                           |
| DELETE | `/{id}`                  | Delete one                       |
| DELETE | `/workflow/{workflowId}` | Delete all steps for a workflow  |

### Rules  `/api/v1/rules`

| Method | Path               | Description                  |
|--------|--------------------|------------------------------|
| POST   | `/`                | Create rule                  |
| GET    | `/`                | List all (`?stepId=X`)       |
| GET    | `/{id}`            | Get by ID                    |
| PUT    | `/{id}`            | Update                       |
| DELETE | `/{id}`            | Delete one                   |
| DELETE | `/step/{stepId}`   | Delete all rules for a step  |

### Executions  `/api/v1/executions`

| Method | Path                 | Description                                  |
|--------|----------------------|----------------------------------------------|
| POST   | `/trigger`           | Sync — blocks until execution finishes       |
| POST   | `/trigger/async`     | Async — 202 Accepted, poll `/{id}` for state |
| GET    | `/`                  | List (`?workflowId`, `?status`, `?activeOnly`) |
| GET    | `/{id}`              | Get execution + logs                         |
| PATCH  | `/{id}/cancel`       | Cancel from any non-terminal state           |
| PATCH  | `/{id}/retry`        | Queue a manual retry                         |
| PATCH  | `/{id}/status`       | Force-set status (admin)                     |

---

## Response Envelope

```json
{
  "success": true,
  "message": "Execution completed",
  "data": { "id": "...", "status": "COMPLETED", "logs": "..." },
  "error": null,
  "timestamp": "2024-01-15T10:30:00"
}
```

---

## Execution Lifecycle

```
              PENDING
                 │
                 ▼  execute()
              RUNNING ──────────────────────────► FAILED
                 │                                   │
          (WAIT step hit)                  (retries available)
                 │                                   │
                 ▼                                   ▼
              PAUSED                            RETRYING ──► RUNNING
                 │                                               │
       (resume externally)                      (max retries)   │
                 └───────────────────────────────────►  FAILED  │
                                                                 │
   (all steps done or no rule match) ◄───────────────────────────┘
                 │
                 ▼
            COMPLETED

   CANCELLED  ←  PATCH /{id}/cancel  (from any non-terminal state)
```

---

## Async Execution

### Thread Pool (AsyncConfig)
- Core: **4** · Max: **16** · Queue: **100**
- Thread name prefix: `wf-exec-`
- Graceful shutdown timeout: **30 seconds**

### Retry Scheduler
Polls every 30 seconds (configurable) for executions in `RETRYING` state and
re-queues them. Max **3** automatic retries before permanent `FAILED`.

```properties
# application.properties
workflow.retry.interval-ms=30000
workflow.retry.initial-delay-ms=15000
```

---

## Switching to PostgreSQL

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/workflowdb
spring.datasource.driver-class-name=org.postgresql.Driver
spring.datasource.username=postgres
spring.datasource.password=secret
spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
spring.jpa.hibernate.ddl-auto=validate
```

```xml
<!-- pom.xml -->
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>
```

---

## Test Coverage

| Layer      | Class                                 | Type                          |
|------------|---------------------------------------|-------------------------------|
| Repository | WorkflowRepositoryTest                | @DataJpaTest                  |
| Repository | StepRepositoryTest                    | @DataJpaTest                  |
| Repository | RuleRepositoryTest                    | @DataJpaTest                  |
| Repository | ExecutionRepositoryTest               | @DataJpaTest                  |
| Service    | WorkflowServiceTest                   | Mockito unit                  |
| Service    | StepServiceTest                       | Mockito unit                  |
| Service    | RuleServiceTest                       | Mockito unit                  |
| Service    | ExecutionServiceTest                  | Mockito unit                  |
| Engine     | RuleEngineTest (25+ cases)            | Mockito unit + @ParameterizedTest |
| Engine     | WorkflowExecutorTest                  | Mockito unit                  |
| Controller | WorkflowControllerIntegrationTest     | @SpringBootTest + MockMvc     |
| Controller | ExecutionControllerIntegrationTest    | @SpringBootTest + MockMvc     |
| E2E        | WorkflowEngineE2ETest                 | @SpringBootTest, zero mocks   |
