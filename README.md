# URL Shortener — Agentic Software Engineering Assessment
EY / Charles Schwab GCC — Agentic-Proficient Software Engineer Track AI-assisted development
> (Claude) used throughout — requirement analysis, architecture design,
> code generation, and documentation — with engineering judgment applied
> at every decision point. All design decisions are documented in
> `docs/EngineeringDecisions.md`.

---

## What This Is

A production-quality URL shortener built with Java 17 + Spring Boot 3, paired with an
agentic SDLC orchestration layer that governs the full engineering lifecycle —
requirement analysis, planning, implementation, parallel testing + documentation,
human approval gating, rollback, and reliability metrics.

**Assessment track:** AI-Proficient Software Engineering  
**Submitted by:** Charan

---

## Quick Start

### Prerequisites
- Java 17+
- Maven 3.8+
- Docker (for PostgreSQL)

### 1. Start PostgreSQL
```bash
docker run -d --name urlshortener-pg \
  -e POSTGRES_DB=urlshortener \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 postgres:15
```

### 2. Run the application
```bash
./mvnw spring-boot:run
```

### 3. Swagger UI
```
http://localhost:8080/swagger-ui.html
```

---

## Product API

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/urls` | Create short URL |
| GET | `/{shortCode}` | Redirect (302) |
| GET | `/api/v1/urls/{shortCode}/analytics` | Click analytics |
| GET | `/api/v1/urls/{shortCode}/info` | URL metadata |
| GET | `/api/v1/urls/{shortCode}/qr` | QR code (PNG) |
| DELETE | `/api/v1/urls/{shortCode}` | Deactivate (soft delete) |

### Create a short URL
```bash
curl -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{"longUrl": "https://www.google.com", "expiresInDays": 7}'
```

### Create with custom alias
```bash
curl -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{"longUrl": "https://www.github.com", "customAlias": "github"}'
```

### Redirect
```bash
curl -v http://localhost:8080/{shortCode}
# Returns: 302 → longUrl, 404 not found, 410 expired
```

### Get analytics
```bash
curl http://localhost:8080/api/v1/urls/{shortCode}/analytics
```

### Get QR code
```bash
curl http://localhost:8080/api/v1/urls/{shortCode}/qr --output qr.png
```

---

## Agentic Orchestration API

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/agentic/workflows` | Start a workflow |
| GET | `/api/v1/agentic/workflows/{id}` | Workflow status + node trace |
| GET | `/api/v1/agentic/workflows/{id}/audit` | Full decision lineage |
| POST | `/api/v1/agentic/workflows/{id}/approve` | Approve at review gate |
| POST | `/api/v1/agentic/workflows/{id}/reject` | Reject → triggers rollback |
| GET | `/api/v1/agentic/metrics` | Reliability metrics |

### Run a workflow
```bash
# Start
curl -X POST http://localhost:8080/api/v1/agentic/workflows \
  -H "Content-Type: application/json" \
  -d '{"requirementText": "Add QR code generation to the URL shortener."}'

# Check status (use workflowId from response)
curl http://localhost:8080/api/v1/agentic/workflows/{workflowId}

# Approve at review gate
curl -X POST http://localhost:8080/api/v1/agentic/workflows/{workflowId}/approve \
  -H "Content-Type: application/json" \
  -d '{"gateName": "ReviewAgent", "approvedBy": "Charan", "comments": "All gates green."}'

# View full audit trail
curl http://localhost:8080/api/v1/agentic/workflows/{workflowId}/audit

# View reliability metrics
curl http://localhost:8080/api/v1/agentic/metrics
```

---

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────┐
│                    REST API Layer                            │
│  ShortUrlController  RedirectController  AnalyticsController│
│  QrCodeController    WorkflowController                     │
└─────────────────────┬───────────────────────────────────────┘
                      │
┌─────────────────────▼───────────────────────────────────────┐
│                  Service Layer                               │
│  ShortUrlService  AnalyticsService  QrCodeService           │
│  InMemoryRateLimitService  ExpiryCleanupScheduler           │
└─────────────────────┬───────────────────────────────────────┘
                      │
┌─────────────────────▼───────────────────────────────────────┐
│              Repository Layer (JPA)                          │
│  ShortUrlRepository  ClickEventRepository                   │
│  AgentExecutionRepository  ApprovalCheckpointRepository     │
└─────────────────────┬───────────────────────────────────────┘
                      │
              PostgreSQL (Flyway migrations)

┌─────────────────────────────────────────────────────────────┐
│              Agentic Orchestration Layer                     │
│                                                             │
│  RequirementAgent → PlanningAgent → CodingAgent             │
│                                   ↙            ↘            │
│                         TestingAgent   DocumentationAgent   │
│                                   ↘            ↙            │
│                               ReviewAgent (gate)            │
│                              ↙            ↘                 │
│                        APPROVED          REJECTED           │
│                       SUCCEEDED         ROLLBACK            │
│                                                             │
│  OrchestrationEngine: DAG execution, parallel fan-out,      │
│  retry/backoff, rollback, approval gates, audit logging,    │
│  reliability metrics                                        │
└─────────────────────────────────────────────────────────────┘
```

---

## Three Scenarios

| Scenario | Document | What it demonstrates |
|----------|----------|----------------------|
| Greenfield | `docs/Scenario1-Greenfield.md` | Full SDLC from scratch, agent trace, risk table |
| Brownfield | `docs/Scenario2-Brownfield.md` | QR code enhancement, impact analysis, regression |
| Ambiguous | `docs/Scenario3-Ambiguous.md` | 5-word req → 6 ambiguities surfaced, reject path |

---

## Running Tests
```bash
# All tests (uses H2 in-memory — no Postgres needed)
./mvnw test

# Specific test class
./mvnw test -Dtest=ShortUrlServiceTest
./mvnw test -Dtest=OrchestrationEngineIntegrationTest
```

---

## Key Design Decisions

See `docs/EngineeringDecisions.md` for the full log. Key calls:

- **410 Gone** for expired URLs (not 404) — semantically correct
- **Soft delete** — preserves click analytics after deactivation
- **Async click recording** — redirect latency not affected by DB write
- **Graph-based orchestrator** — not linear chaining; enables parallel fan-out and gate re-entry
- **On-demand QR generation** — no schema change required for brownfield addition
- **In-memory rate limiter** — Redis-pluggable via interface; documented trade-off

---

## Project Structure
```
src/
├── main/java/com/urlshortener/
│   ├── UrlShortenerApplication.java
│   └── backend/
│       ├── controller/         # REST controllers
│       ├── service/            # Business logic + rate limiting
│       ├── repository/         # JPA repositories
│       ├── entity/             # ShortUrl, ClickEvent
│       ├── dto/                # Request/response DTOs
│       ├── config/             # WebConfig, RateLimitInterceptor
│       ├── exception/          # Custom exceptions + GlobalExceptionHandler
│       ├── scheduler/          # ExpiryCleanupScheduler
│       └── agentic/
│           ├── core/           # OrchestrationEngine, ExecutionGraph, interfaces
│           ├── agents/         # 6 SDLC agents
│           ├── governance/     # RetryPolicy, RollbackHandler, ApprovalGate
│           ├── audit/          # AuditLogger, AgentExecution entity
│           ├── metrics/        # ReliabilityMetricsCollector
│           └── controller/     # WorkflowController
├── main/resources/
│   ├── application.yml
│   └── db/migration/V1__init.sql
└── test/
    ├── java/                   # Unit + integration tests
    └── resources/application-test.yml
docs/
├── EngineeringDecisions.md
├── Scenario1-Greenfield.md
├── Scenario2-Brownfield.md
└── Scenario3-Ambiguous.md
```
