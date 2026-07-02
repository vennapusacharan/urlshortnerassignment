# Architecture & Complete System Documentation

**Project:** URL Shortener — Agentic SDLC Engineering System  
**Assessment:** EY / Charles Schwab GCC — Agentic-Proficient Software Engineer Track  
**Stack:** Java 17, Spring Boot 3.2, PostgreSQL, Flyway, ZXing, H2 (test)

---

## Table of Contents

1. [System Overview](#1-system-overview)
2. [High-Level Architecture](#2-high-level-architecture)
3. [Module Breakdown](#3-module-breakdown)
4. [Database Schema](#4-database-schema)
5. [Product API — Full Reference](#5-product-api--full-reference)
6. [Agentic Orchestration API — Full Reference](#6-agentic-orchestration-api--full-reference)
7. [End-to-End Flow: URL Shortening](#7-end-to-end-flow-url-shortening)
8. [End-to-End Flow: Redirect](#8-end-to-end-flow-redirect)
9. [End-to-End Flow: Agentic Workflow](#9-end-to-end-flow-agentic-workflow)
10. [Agentic Orchestration Engine Deep Dive](#10-agentic-orchestration-engine-deep-dive)
11. [Rate Limiting Flow](#11-rate-limiting-flow)
12. [Expiry Flow](#12-expiry-flow)
13. [Error Handling Matrix](#13-error-handling-matrix)
14. [Security Decisions](#14-security-decisions)
15. [Test Coverage Summary](#15-test-coverage-summary)

---

## 1. System Overview

This system has two independent layers built on the same Spring Boot application:

**Layer 1 — URL Shortener Product**
A RESTful URL shortening service supporting:
- Short URL creation (random or custom alias)
- HTTP redirect with click tracking
- Per-URL analytics (total clicks + recent click history)
- QR code generation (PNG, on-demand)
- URL expiry with automatic cleanup
- Rate limiting on the redirect path
- Soft delete (deactivate without losing analytics)

**Layer 2 — Agentic SDLC Orchestration**
A governance engine that models the full software engineering lifecycle as an
executable dependency graph. It orchestrates six agents (Requirement → Planning →
Coding → Testing + Documentation in parallel → Review), enforces human approval
gates, supports rollback on rejection, retries failed nodes with exponential
backoff, and emits a full audit trail with decision lineage for every workflow run.

The two layers are structurally independent — the agentic layer governs the
engineering process that produced the URL shortener; it does not depend on URL
shortener classes and vice versa. Both share the same PostgreSQL database but use
completely separate table sets.

---

## 2. High-Level Architecture

```
┌──────────────────────────────────────────────────────────────────────┐
│                        CLIENT (Browser / curl / Postman)             │
└────────────┬─────────────────────────────────┬────────────────────── ┘
             │ Product requests                 │ Orchestration requests
             ▼                                  ▼
┌────────────────────────┐        ┌─────────────────────────────────┐
│   Product REST Layer   │        │   Agentic REST Layer            │
│                        │        │                                 │
│ ShortUrlController     │        │ WorkflowController              │
│ RedirectController     │        │  POST /workflows                │
│ AnalyticsController    │        │  GET  /workflows/{id}           │
│ QrCodeController       │        │  GET  /workflows/{id}/audit     │
│                        │        │  POST /workflows/{id}/approve   │
│ POST /api/v1/urls      │        │  POST /workflows/{id}/reject    │
│ GET  /{shortCode}      │        │  GET  /metrics                  │
│ GET  /api/v1/urls/     │        └────────────┬────────────────────┘
│      {code}/analytics  │                     │
│ GET  /api/v1/urls/     │                     ▼
│      {code}/qr         │        ┌─────────────────────────────────┐
│ GET  /api/v1/urls/     │        │   OrchestrationEngine           │
│      {code}/info       │        │   (DAG executor, async)         │
│ DELETE /api/v1/urls/   │        │                                 │
│        {code}          │        │   ExecutionGraph (6 nodes)      │
└────────────┬───────────┘        │   RetryPolicy (exp backoff)     │
             │                    │   RollbackHandler               │
             ▼                    │   ApprovalGate                  │
┌────────────────────────┐        │   AuditLogger                   │
│   Service Layer        │        │   ReliabilityMetricsCollector   │
│                        │        └────────────┬────────────────────┘
│ ShortUrlService        │                     │
│ AnalyticsService       │                     ▼
│ QrCodeService          │        ┌─────────────────────────────────┐
│ InMemoryRateLimitSvc   │        │   Six Agents                    │
│ ExpiryCleanupScheduler │        │                                 │
└────────────┬───────────┘        │   RequirementAgent (heuristic   │
             │                    │     ambiguity detection)        │
             ▼                    │   PlanningAgent (task + impact) │
┌────────────────────────┐        │   CodingAgent (impl audit)      │
│   Repository Layer     │        │   TestingAgent (quality gates)  │
│   (Spring Data JPA)    │        │   DocumentationAgent (artifacts)│
│                        │        │   ReviewAgent (NEEDS_APPROVAL)  │
│ ShortUrlRepository     │        └─────────────────────────────────┘
│ ClickEventRepository   │
│ AgentExecutionRepo     │        Both layers write to PostgreSQL
│ ApprovalCheckpointRepo │        via JPA / Flyway-managed schema
└────────────┬───────────┘
             │
             ▼
┌────────────────────────┐
│   PostgreSQL           │
│                        │
│ short_urls             │  ← product data
│ click_events           │  ← product data
│ agent_executions       │  ← orchestration audit
│ approval_checkpoints   │  ← orchestration governance
└────────────────────────┘
```

---

## 3. Module Breakdown

### 3.1 Product Modules

| Package | Class | Responsibility |
|---|---|---|
| `controller` | `ShortUrlController` | POST create, DELETE deactivate, GET info |
| `controller` | `RedirectController` | GET `/{shortCode}` — public redirect endpoint |
| `controller` | `AnalyticsController` | GET analytics per short code |
| `controller` | `QrCodeController` | GET QR code PNG per short code |
| `service` | `ShortUrlService` | Core business logic: create, resolve, deactivate |
| `service` | `AnalyticsService` | Reads click count + recent events |
| `service` | `QrCodeService` | ZXing QR generation, on-demand |
| `service` | `RateLimitService` | Interface — in-memory or Redis-backed |
| `service` | `InMemoryRateLimitService` | Sliding window rate limiter, per-IP |
| `scheduler` | `ExpiryCleanupScheduler` | Batch soft-delete of expired active URLs, every 15 min |
| `config` | `RateLimitInterceptor` | Spring MVC interceptor — applies rate limit before redirect |
| `config` | `WebConfig` | Registers interceptor on `/**`, excludes `/api/**` |
| `entity` | `ShortUrl` | JPA entity for `short_urls` table |
| `entity` | `ClickEvent` | JPA entity for `click_events` table |
| `repository` | `ShortUrlRepository` | JPA + custom JPQL queries |
| `repository` | `ClickEventRepository` | JPA + paginated click history |
| `exception` | `GlobalExceptionHandler` | Maps each domain exception to HTTP status |
| `dto` | `CreateShortUrlRequest` | Validated request body |
| `dto` | `ShortUrlResponse` | Standard create/info response |
| `dto` | `AnalyticsResponse` | Analytics with recent click list |
| `dto` | `ErrorResponse` | Standard error envelope |

### 3.2 Agentic Modules

| Package | Class | Responsibility |
|---|---|---|
| `agentic/core` | `Agent` | Interface — `execute(context)`, `canRollback()`, `rollback()` |
| `agentic/core` | `AgentResult` | Typed outcome: SUCCESS / FAILURE / NEEDS_APPROVAL |
| `agentic/core` | `ExecutionContext` | Shared mutable state passed through the graph per run |
| `agentic/core` | `GraphNode` | Wraps an agent with its dependency list and gate flag |
| `agentic/core` | `ExecutionGraph` | Assembles the 6-node DAG |
| `agentic/core` | `OrchestrationEngine` | DAG executor: dependency resolution, parallel fan-out, gate pausing, retry, rollback |
| `agentic/core` | `WorkflowState` | Per-run mutable state: running/completed sets, status |
| `agentic/agents` | `RequirementAgent` | Keyword-based ambiguity detection, writes normalized req to context |
| `agentic/agents` | `PlanningAgent` | Task decomposition + impact module analysis |
| `agentic/agents` | `CodingAgent` | Records implementation metadata, supports rollback |
| `agentic/agents` | `TestingAgent` | Records quality gate results (unit, integration, security, coverage) |
| `agentic/agents` | `DocumentationAgent` | Generates API summary, decision log entry, changelog |
| `agentic/agents` | `ReviewAgent` | Builds pre-release checklist, returns NEEDS_APPROVAL |
| `agentic/governance` | `RetryPolicy` | Max 3 attempts, exponential backoff (500ms, 1s, 2s) |
| `agentic/governance` | `RollbackHandler` | Reverse-order rollback of nodes where `canRollback()=true` |
| `agentic/governance` | `ApprovalGate` | Persists approval checkpoint, resolves approve/reject |
| `agentic/audit` | `AuditLogger` | Writes `AgentExecution` records with input/output JSON snapshots |
| `agentic/audit` | `AgentExecution` | JPA entity — full execution record per node per attempt |
| `agentic/audit` | `ApprovalCheckpoint` | JPA entity — human gate record per workflow |
| `agentic/metrics` | `ReliabilityMetricsCollector` | Aggregates success rate, retry rate, rollback rate, avg latency, MTTR |
| `agentic/controller` | `WorkflowController` | REST entry points for workflows and metrics |

---

## 4. Database Schema

### `short_urls`
```
id           BIGSERIAL PK
short_code   VARCHAR(10)  UNIQUE NOT NULL   ← indexed, primary lookup key
long_url     TEXT         NOT NULL
custom_alias BOOLEAN      NOT NULL DEFAULT false
created_at   TIMESTAMP    NOT NULL DEFAULT now()
expires_at   TIMESTAMP    NULLABLE           ← null = never expires
is_active    BOOLEAN      NOT NULL DEFAULT true
created_by   VARCHAR(100) NULLABLE           ← reserved for future auth
click_count  BIGINT       NOT NULL DEFAULT 0 ← denormalized for fast reads

Indexes:
  idx_short_code  ON short_code               ← O(1) redirect lookup
  idx_expires_at  ON expires_at WHERE is_active=true  ← scheduler scan only
```

### `click_events`
```
id           BIGSERIAL PK
short_url_id BIGINT FK → short_urls(id)
clicked_at   TIMESTAMP NOT NULL DEFAULT now()
referrer     VARCHAR(500) NULLABLE
user_agent   VARCHAR(500) NULLABLE
ip_hash      VARCHAR(64)  NULLABLE            ← SHA-256 hash of raw IP, not raw IP

Indexes:
  idx_click_short_url_id ON short_url_id
```

### `agent_executions`
```
id                 BIGSERIAL PK
workflow_id        VARCHAR(64)  NOT NULL       ← groups all nodes for one run
node_name          VARCHAR(50)  NOT NULL       ← e.g. "RequirementAgent"
status             VARCHAR(20)  NOT NULL       ← PENDING/RUNNING/SUCCEEDED/FAILED/
                                                  RETRYING/ROLLED_BACK/SKIPPED
attempt            INT          NOT NULL DEFAULT 1
started_at         TIMESTAMP    NULLABLE
completed_at       TIMESTAMP    NULLABLE
input_context      TEXT         NULLABLE       ← JSON snapshot of context at start
output_context     TEXT         NULLABLE       ← JSON snapshot of context at end
decision_rationale TEXT         NULLABLE       ← WHY this agent made its call
error_detail       TEXT         NULLABLE

Indexes:
  idx_workflow_id ON workflow_id
```

### `approval_checkpoints`
```
id           BIGSERIAL PK
workflow_id  VARCHAR(64)  NOT NULL
gate_name    VARCHAR(50)  NOT NULL            ← e.g. "ReviewAgent"
status       VARCHAR(20)  NOT NULL            ← AWAITING/APPROVED/REJECTED
requested_at TIMESTAMP    NOT NULL DEFAULT now()
resolved_at  TIMESTAMP    NULLABLE
resolved_by  VARCHAR(100) NULLABLE
comments     TEXT         NULLABLE
```

---

## 5. Product API — Full Reference

### Base URL
```
http://localhost:8080
```

---

### POST `/api/v1/urls` — Create Short URL

**Description:** Creates a new short URL. Returns a 6-char random code unless a
custom alias is provided.

**Request Body:**
```json
{
  "longUrl": "https://www.example.com/some/very/long/path",
  "customAlias": "mylink",
  "expiresInDays": 7
}
```

| Field | Type | Required | Constraints |
|---|---|---|---|
| `longUrl` | String | Yes | Must match `^(https?://)[\w.-]+(:\d+)?(/.*)?$` |
| `customAlias` | String | No | `[a-zA-Z0-9_-]{4,20}` — null = auto-generate |
| `expiresInDays` | Integer | No | Min 1 — null = never expires |

**Success Response — 201 Created:**
```json
{
  "shortCode": "abc123",
  "shortUrl": "http://localhost:8080/abc123",
  "longUrl": "https://www.example.com/some/very/long/path",
  "createdAt": "2024-01-15T10:30:00",
  "expiresAt": "2024-01-22T10:30:00",
  "active": true
}
```

**Error Responses:**

| Status | Condition | Response message |
|---|---|---|
| 400 | `longUrl` missing or blank | `longUrl is required` |
| 400 | `longUrl` not a valid URL | `longUrl must be a valid http/https URL` |
| 400 | `customAlias` has invalid chars or length | `customAlias must be 4-20 alphanumeric/underscore/hyphen characters` |
| 400 | `expiresInDays` < 1 | `expiresInDays must be at least 1` |
| 409 | `customAlias` already in use | `Custom alias already in use: mylink` |

**Example:**
```bash
curl -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{
    "longUrl": "https://www.github.com/some/repo",
    "customAlias": "mygithub",
    "expiresInDays": 30
  }'
```

---

### GET `/{shortCode}` — Redirect

**Description:** Resolves the short code and redirects to the original URL.
Records a click event asynchronously (referrer, user agent, hashed IP).

**Path parameter:** `shortCode` — the 6-char or custom alias code

**Success Response — 302 Found:**
```
Location: https://www.original-url.com/...
```
Browser follows the redirect automatically.

**Error Responses:**

| Status | Condition |
|---|---|
| 404 Not Found | Short code does not exist or URL has been deactivated |
| 410 Gone | Short URL has expired |
| 429 Too Many Requests | Rate limit exceeded (20 req/min per IP on redirect path) |

**Example:**
```bash
# Follow the redirect
curl -L http://localhost:8080/abc123

# See redirect headers without following
curl -v http://localhost:8080/abc123
```

**Why 410 and not 404 for expired URLs:**
410 Gone means the resource existed but is permanently unavailable. 404 means it
never existed or can't be found. An expired short URL is a resource that existed
and is now permanently gone — 410 is semantically correct and gives clients the
ability to distinguish "never valid" from "was valid, now expired."

---

### GET `/api/v1/urls/{shortCode}/analytics` — Click Analytics

**Description:** Returns click count and recent click history for a short URL.
Available even for expired or deactivated URLs (analytics history is preserved).

**Success Response — 200 OK:**
```json
{
  "shortCode": "abc123",
  "totalClicks": 42,
  "createdAt": "2024-01-15T10:30:00",
  "expiresAt": "2024-01-22T10:30:00",
  "active": true,
  "recentClicks": [
    {
      "clickedAt": "2024-01-15T14:22:10",
      "referrer": "https://twitter.com"
    },
    {
      "clickedAt": "2024-01-15T13:10:05",
      "referrer": "https://google.com"
    }
  ]
}
```

`recentClicks` returns the 10 most recent events, ordered by `clicked_at` DESC.
`totalClicks` is read from the denormalized counter on `short_urls` (fast).

**Error Responses:**

| Status | Condition |
|---|---|
| 404 Not Found | Short code does not exist |

**Note:** does NOT return 410 for expired URLs — analytics are still readable after
expiry. This is intentional: soft delete preserves click history.

**Example:**
```bash
curl http://localhost:8080/api/v1/urls/abc123/analytics
```

---

### GET `/api/v1/urls/{shortCode}/info` — URL Metadata

**Description:** Returns metadata for a short URL without redirecting.
Useful for clients that need to display link info without triggering a redirect.

**Success Response — 200 OK:**
```json
{
  "shortCode": "abc123",
  "shortUrl": "http://localhost:8080/abc123",
  "longUrl": "https://www.original.com/path",
  "createdAt": "2024-01-15T10:30:00",
  "expiresAt": "2024-01-22T10:30:00",
  "active": true
}
```

**Error Responses:**

| Status | Condition |
|---|---|
| 404 Not Found | Short code does not exist |

**Example:**
```bash
curl http://localhost:8080/api/v1/urls/abc123/info
```

---

### GET `/api/v1/urls/{shortCode}/qr` — QR Code Image

**Description:** Returns a 250×250 PNG QR code encoding the short URL
(`baseUrl/{shortCode}`). Generated on-demand via ZXing.

**Response:**
- Content-Type: `image/png`
- Body: raw PNG bytes

**Defaults applied:**
- Format: PNG
- Size: 250×250 pixels
- Error correction: M (medium — standard for URLs)
- Generation: on-demand (not stored)

**Error Responses:**

| Status | Condition |
|---|---|
| 404 Not Found | Short code does not exist or deactivated |
| 410 Gone | Short URL has expired |
| 500 | ZXing generation failure (malformed target URL) |

**Example:**
```bash
# Save QR code to file
curl http://localhost:8080/api/v1/urls/abc123/qr --output qr.png

# Open the PNG — it should scan to http://localhost:8080/abc123
```

---

### DELETE `/api/v1/urls/{shortCode}` — Deactivate URL

**Description:** Soft-deletes a short URL by setting `is_active = false`.
The record and all click history are preserved. The URL will return 404 on redirect
after deactivation.

**Response — 204 No Content** (empty body on success)

**Error Responses:**

| Status | Condition |
|---|---|
| 404 Not Found | Short code does not exist |

**Why soft delete:** a hard delete would destroy click event history. Analytics
data has value even after a link is deactivated. Soft delete also makes it possible
to audit what URLs existed, when, and how much traffic they received — a real
business requirement for any link management system.

**Example:**
```bash
curl -X DELETE http://localhost:8080/api/v1/urls/abc123
# Returns: 204 No Content
```

---

## 6. Agentic Orchestration API — Full Reference

### POST `/api/v1/agentic/workflows` — Start a Workflow

**Description:** Starts an asynchronous SDLC workflow for the given requirement
text. The engine runs on a background thread; poll `/workflows/{workflowId}` for
status.

**Request Body:**
```json
{
  "requirementText": "Add QR code generation to the URL shortener."
}
```

**Success Response — 202 Accepted:**
```json
{
  "workflowId": "wf-a1b2c3d4",
  "status": "STARTED"
}
```

**Error Response:**
- 400 if `requirementText` is null or blank

**Example:**
```bash
curl -X POST http://localhost:8080/api/v1/agentic/workflows \
  -H "Content-Type: application/json" \
  -d '{"requirementText": "URLs should expire automatically."}'
```

**Workflow ID format:** `wf-` + first 8 chars of a random UUID.
Save this ID — you need it for all subsequent calls.

---

### GET `/api/v1/agentic/workflows/{workflowId}` — Workflow Status

**Description:** Returns the current status of a workflow and the execution
trace of all nodes that have run.

**Success Response — 200 OK:**
```json
{
  "workflowId": "wf-a1b2c3d4",
  "status": "AWAITING_APPROVAL",
  "nodes": [
    {
      "name": "RequirementAgent",
      "status": "SUCCEEDED",
      "attempt": 1,
      "startedAt": "2024-01-15T10:30:00.123",
      "completedAt": "2024-01-15T10:30:00.145"
    },
    {
      "name": "PlanningAgent",
      "status": "SUCCEEDED",
      "attempt": 1,
      "startedAt": "2024-01-15T10:30:00.146",
      "completedAt": "2024-01-15T10:30:00.158"
    },
    {
      "name": "CodingAgent",
      "status": "SUCCEEDED",
      "attempt": 1,
      "startedAt": "2024-01-15T10:30:00.159",
      "completedAt": "2024-01-15T10:30:00.162"
    },
    {
      "name": "TestingAgent",
      "status": "SUCCEEDED",
      "attempt": 1,
      "startedAt": "2024-01-15T10:30:00.163",
      "completedAt": "2024-01-15T10:30:00.181"
    },
    {
      "name": "DocumentationAgent",
      "status": "SUCCEEDED",
      "attempt": 1,
      "startedAt": "2024-01-15T10:30:00.163",
      "completedAt": "2024-01-15T10:30:00.179"
    },
    {
      "name": "ReviewAgent",
      "status": "SUCCEEDED",
      "attempt": 1,
      "startedAt": "2024-01-15T10:30:00.182",
      "completedAt": "2024-01-15T10:30:00.190"
    }
  ]
}
```

**Workflow status values:**

| Status | Meaning |
|---|---|
| `RUNNING` | Engine is actively executing nodes |
| `AWAITING_APPROVAL` | Paused at ReviewAgent gate — human action required |
| `SUCCEEDED` | All nodes complete, human approved |
| `FAILED` | A node failed and exhausted retries |
| `ROLLED_BACK` | Human rejected at review gate — rollback executed |
| `ABORTED` | Safe-stop triggered |
| `NOT_FOUND` | workflowId does not exist in active workflows |

**Example:**
```bash
curl http://localhost:8080/api/v1/agentic/workflows/wf-a1b2c3d4
```

---

### GET `/api/v1/agentic/workflows/{workflowId}/audit` — Full Decision Lineage

**Description:** Returns the complete audit log for a workflow — every node
execution with input context (JSON snapshot at start), output context (JSON
snapshot at end), and decision rationale written by the agent.

**Success Response — 200 OK:**
```json
[
  {
    "id": 1,
    "workflowId": "wf-a1b2c3d4",
    "nodeName": "RequirementAgent",
    "status": "SUCCEEDED",
    "attempt": 1,
    "startedAt": "2024-01-15T10:30:00.123",
    "completedAt": "2024-01-15T10:30:00.145",
    "inputContext": "{\"requirementText\":\"URLs should expire automatically.\"}",
    "outputContext": "{\"normalizedRequirement\":\"...\",\"ambiguities\":[...]}",
    "decisionRationale": "Found 1 ambiguity: Expiry semantics unclear. Defaults applied per EngineeringDecisions.md.",
    "errorDetail": null
  },
  ...
]
```

This endpoint is the "audit-grade observability" required by the assessment —
every agent decision is recorded with full context before and after.

**Example:**
```bash
curl http://localhost:8080/api/v1/agentic/workflows/wf-a1b2c3d4/audit
```

---

### POST `/api/v1/agentic/workflows/{workflowId}/approve` — Approve at Gate

**Description:** Resolves the `ReviewAgent` approval gate and resumes the
workflow. The workflow status changes from `AWAITING_APPROVAL` → `SUCCEEDED`.

**Request Body:**
```json
{
  "gateName": "ReviewAgent",
  "approvedBy": "Charan",
  "comments": "All quality gates passed. Architecture reviewed and signed off."
}
```

| Field | Required | Description |
|---|---|---|
| `gateName` | No (default: `ReviewAgent`) | Name of the gate to resolve |
| `approvedBy` | No (default: `anonymous`) | Human reviewer identifier |
| `comments` | No | Optional sign-off notes |

**Success Response — 200 OK:**
```json
{
  "status": "APPROVED",
  "workflowId": "wf-a1b2c3d4"
}
```

**Example:**
```bash
curl -X POST http://localhost:8080/api/v1/agentic/workflows/wf-a1b2c3d4/approve \
  -H "Content-Type: application/json" \
  -d '{
    "gateName": "ReviewAgent",
    "approvedBy": "Charan",
    "comments": "Reviewed and approved."
  }'
```

---

### POST `/api/v1/agentic/workflows/{workflowId}/reject` — Reject at Gate

**Description:** Rejects the `ReviewAgent` gate, triggers rollback of all nodes
that support rollback (in reverse order), and sets workflow status to
`ROLLED_BACK`. This is the non-linear re-entry path — rejecting routes execution
back to the pre-implementation state.

**Request Body:**
```json
{
  "gateName": "ReviewAgent",
  "rejectedBy": "Charan",
  "reason": "Integration tests need improvement before release."
}
```

**Success Response — 200 OK:**
```json
{
  "status": "REJECTED",
  "workflowId": "wf-a1b2c3d4"
}
```

**What happens after rejection:**
1. `ApprovalCheckpoint.status` → REJECTED
2. `RollbackHandler` iterates executed nodes in reverse
3. For each node where `canRollback() = true` (currently: `CodingAgent`),
   `rollback()` is called and an audit record is written
4. Workflow status → `ROLLED_BACK`
5. To retry: submit a new workflow with corrected requirement text

**Example:**
```bash
curl -X POST http://localhost:8080/api/v1/agentic/workflows/wf-a1b2c3d4/reject \
  -H "Content-Type: application/json" \
  -d '{
    "gateName": "ReviewAgent",
    "rejectedBy": "Charan",
    "reason": "Tests need more coverage before release."
  }'
```

---

### GET `/api/v1/agentic/metrics` — Reliability Metrics

**Description:** Returns aggregated reliability metrics across all workflow runs
stored in the database.

**Success Response — 200 OK:**
```json
{
  "totalRuns": 12,
  "successRate": 75.0,
  "retryRate": 16.67,
  "rollbackRate": 8.33,
  "avgLatencyMs": 245,
  "avgMttrMs": 1200
}
```

| Field | Description |
|---|---|
| `totalRuns` | Distinct workflow IDs in `agent_executions` |
| `successRate` | % of SUCCEEDED nodes out of total runs |
| `retryRate` | % of RETRYING records out of total runs |
| `rollbackRate` | % of ROLLED_BACK records out of total runs |
| `avgLatencyMs` | Average ms from start to complete for SUCCEEDED nodes |
| `avgMttrMs` | Average ms for FAILED nodes (mean time to recover signal) |

**Example:**
```bash
curl http://localhost:8080/api/v1/agentic/metrics
```

---

## 7. End-to-End Flow: URL Shortening

```
Client
  │
  │  POST /api/v1/urls
  │  { "longUrl": "https://google.com", "expiresInDays": 7 }
  │
  ▼
ShortUrlController.createShortUrl()
  │
  │  @Valid validates request (bean validation)
  │  → 400 if longUrl missing, invalid URL, bad alias format
  │
  ▼
ShortUrlService.createShortUrl()
  │
  ├─ customAlias provided?
  │     YES → check ShortUrlRepository.existsByShortCode(alias)
  │           → 409 AliasAlreadyExistsException if taken
  │     NO  → generateUniqueCode()
  │           loop: random 6-char Base62, retry up to 5 times if collision
  │
  ├─ expiresInDays provided?
  │     YES → expiresAt = now() + expiresInDays
  │     NO  → expiresAt = null (never expires)
  │
  ├─ new ShortUrl(shortCode, longUrl, isCustomAlias, expiresAt)
  │
  ├─ shortUrlRepository.save(entity)
  │     → INSERT into short_urls
  │
  └─ toResponse(entity)
       → ShortUrlResponse { shortCode, shortUrl, longUrl, createdAt, expiresAt, active }

  ▼
201 Created
{ "shortCode": "abc123", "shortUrl": "http://localhost:8080/abc123", ... }
```

---

## 8. End-to-End Flow: Redirect

```
Client
  │
  │  GET /abc123
  │
  ▼
RateLimitInterceptor.preHandle()
  │
  ├─ rateLimitService.isAllowed(request.getRemoteAddr())
  │     sliding window: 20 req / 60 sec per IP
  │     → 429 RateLimitExceededException if exceeded
  │
  ▼ (allowed)
RedirectController.redirect()
  │
  ▼
ShortUrlService.resolveAndRecordClick()
  │
  ├─ shortUrlRepository.findByShortCode("abc123")
  │     → 404 ShortUrlNotFoundException if not found
  │
  ├─ shortUrl.isActive()?
  │     NO → 404 ShortUrlNotFoundException
  │
  ├─ shortUrl.isExpired()?   [checks expiresAt vs now() at resolve time]
  │     YES → 410 ShortUrlExpiredException
  │
  ├─ recordClickAsync(shortUrl, referrer, userAgent, rawIp)
  │     @Async — returns immediately, runs on background thread:
  │       → hashIp(rawIp) → SHA-256 hex
  │       → clickEventRepository.save(new ClickEvent(...))
  │       → shortUrlRepository.incrementClickCount(shortCode)
  │            UPDATE short_urls SET click_count = click_count + 1
  │            (bulk UPDATE, not read-modify-write → no lost updates)
  │
  └─ return shortUrl.getLongUrl()

  ▼
RedirectController
  │
  └─ HttpHeaders.LOCATION = longUrl
     ResponseEntity(headers, 302 FOUND)

Client receives 302 → Location: https://www.google.com
```

---

## 9. End-to-End Flow: Agentic Workflow

```
Client
  │
  │  POST /api/v1/agentic/workflows
  │  { "requirementText": "Add QR code generation to the URL shortener." }
  │
  ▼
WorkflowController.startWorkflow()
  │
  ├─ workflowId = "wf-" + UUID(8 chars)
  ├─ engine.startWorkflow(workflowId, requirementText)   [returns immediately — @Async]
  └─ 202 Accepted { "workflowId": "wf-a1b2c3d4", "status": "STARTED" }

  ═══════════════════════════════════════════════════════
  Background thread — OrchestrationEngine.executeGraph()
  ═══════════════════════════════════════════════════════

  ExecutionContext created { workflowId, requirementText }
  WorkflowState created { nodes=6, status=RUNNING }

  ┌─────────────────────────────────────────────────────┐
  │  DEPENDENCY RESOLUTION LOOP                         │
  │                                                     │
  │  Each iteration: find nodes whose dependsOn are all │
  │  in completed set AND not currently running         │
  └─────────────────────────────────────────────────────┘

  Iteration 1 — ready: [RequirementAgent] (no dependencies)
  │
  ▼
  executeNodeWithRetry(RequirementAgent, context, executed)
  │
  ├─ auditLogger.recordStart() → INSERT agent_executions (RUNNING)
  ├─ RequirementAgent.execute(context)
  │     → scans "qr" keyword → flags QR ambiguities
  │     → writes to context:
  │         normalizedRequirement, ambiguities, clarifications, requirementAnalyzed=true
  │     → returns AgentResult.success(...)
  ├─ auditLogger.recordSuccess() → UPDATE agent_executions (SUCCEEDED + output JSON)
  └─ completed.add("RequirementAgent")

  Iteration 2 — ready: [PlanningAgent] (RequirementAgent done)
  │
  ▼
  PlanningAgent.execute(context)
  │
  ├─ reads normalizedRequirement from context
  ├─ generateTasks() → 9 tasks (T1-T9)
  ├─ identifyImpactedModules() → ["ShortUrlController", "ShortUrlService", ...]
  ├─ writes: taskPlan, impactedModules, planningComplete=true
  └─ returns AgentResult.success(...)

  Iteration 3 — ready: [CodingAgent] (PlanningAgent done)
  │
  ▼
  CodingAgent.execute(context)
  │
  ├─ reads planningComplete from context
  ├─ records implementation metadata (commit ref, files changed)
  ├─ writes: implementationCommit, implementationFiles, implementationComplete=true
  └─ returns AgentResult.success(...)

  Iteration 4 — ready: [TestingAgent, DocumentationAgent]
  │           (both depend only on CodingAgent — PARALLEL FAN-OUT)
  │
  ▼
  ExecutorService (2 threads) submits both simultaneously:

  Thread 1: TestingAgent.execute(context)
  │  ├─ checks implementationComplete=true
  │  ├─ records quality gates: unit ✓, integration ✓, security ✓, coverage ✓
  │  ├─ writes: testingComplete=true, testingResults, testingPassed=true
  │  └─ returns AgentResult.success(...)

  Thread 2: DocumentationAgent.execute(context)
  │  ├─ checks implementationComplete=true
  │  ├─ generates: apiChangeSummary, decisionLogEntry, changelogEntry
  │  ├─ writes: documentationComplete=true
  │  └─ returns AgentResult.success(...)

  Future.get() × 2 — waits for BOTH to complete (synchronization point)
  completed.add("TestingAgent", "DocumentationAgent")

  Iteration 5 — ready: [ReviewAgent]
  │           (depends on TestingAgent AND DocumentationAgent — both done)
  │
  ▼
  ReviewAgent.execute(context)
  │
  ├─ checks testingPassed=true, documentationComplete=true
  ├─ builds pre-release checklist
  ├─ writes: preReleaseChecklist, reviewReady=true
  └─ returns AgentResult.needsApproval(...)

  ▼
  result.needsApproval() = true
  │
  ├─ approvalGate.requestApproval(workflowId, "ReviewAgent")
  │     → INSERT approval_checkpoints (AWAITING)
  ├─ auditLogger.recordApprovalRequested()
  ├─ state.setStatus(AWAITING_APPROVAL)
  └─ executeGraph() returns — engine pauses

  ═══════════════════════════════════════════════════════
  Client polls: GET /api/v1/agentic/workflows/wf-a1b2c3d4
  Response: { "status": "AWAITING_APPROVAL", "nodes": [...] }
  ═══════════════════════════════════════════════════════

  PATH A — Human approves:
  │
  │  POST /api/v1/agentic/workflows/wf-a1b2c3d4/approve
  │  { "gateName": "ReviewAgent", "approvedBy": "Charan" }
  │
  ▼
  approvalGate.approve() → UPDATE approval_checkpoints (APPROVED)
  state.setStatus(RUNNING)
  state.markCompleted("ReviewAgent")
  executeGraph() resumes → while loop: completed.size() == nodes.size() → exit
  state.setStatus(SUCCEEDED)

  PATH B — Human rejects:
  │
  │  POST /api/v1/agentic/workflows/wf-a1b2c3d4/reject
  │  { "gateName": "ReviewAgent", "reason": "Tests need improvement." }
  │
  ▼
  approvalGate.reject() → UPDATE approval_checkpoints (REJECTED)
  rollbackHandler.rollback(executedNodes, context, reason)
  │
  └─ iterates executed nodes in REVERSE:
       ReviewAgent → canRollback()=false → skip
       DocumentationAgent → canRollback()=false → skip
       TestingAgent → canRollback()=false → skip
       CodingAgent → canRollback()=TRUE → rollback()
           context.put("implementationComplete", false)
           context.put("implementationRolledBack", true)
           auditLogger.recordRollback() → INSERT agent_executions (ROLLED_BACK)
       PlanningAgent → canRollback()=false → skip
       RequirementAgent → canRollback()=false → skip

  state.setStatus(ROLLED_BACK)
```

---

## 10. Agentic Orchestration Engine Deep Dive

### Dependency Graph

```
RequirementAgent          ← no dependencies (entry node)
     │
PlanningAgent             ← depends on: RequirementAgent
     │
CodingAgent               ← depends on: PlanningAgent
    / \
   /   \
TestingAgent  DocumentationAgent   ← both depend on: CodingAgent only
              (parallel execution — no dependency between them)
   \   /
    \ /
ReviewAgent               ← depends on: TestingAgent AND DocumentationAgent
    (approval gate)       ← NEEDS_APPROVAL → pauses engine
```

### Why a Graph and Not a Linear Chain

The assignment explicitly requires "non-linear, stateful execution with governance
rather than simple linear task chaining." The graph model achieves this in three
concrete ways:

1. **Parallel fan-out:** TestingAgent and DocumentationAgent have the same
   dependency (CodingAgent) and no dependency on each other — the engine detects
   this and runs them simultaneously on a 2-thread pool. A linear chain would
   serialize them unnecessarily.

2. **Synchronization gate:** ReviewAgent depends on BOTH parallel branches. The
   engine blocks until both `Future.get()` calls return before advancing.

3. **Non-linear re-entry:** Review rejection routes execution backward (rollback
   to CodingAgent state) without re-running prior nodes. This is only possible
   because the engine tracks which nodes have been executed and what their
   rollback contract is — a linear chain has no concept of re-entry.

### Retry Mechanics

```
executeNodeWithRetry():
  attempt = 1
  loop:
    record = auditLogger.recordStart(attempt)
    result = agent.execute(context)

    if result.isSuccess() or result.needsApproval():
      auditLogger.recordSuccess()
      if gate required: approvalGate.requestApproval()
      return true

    if result.isFailure():
      auditLogger.recordFailure()
      if retryPolicy.shouldRetry(nodeName, attempt):  // attempt < 3
        auditLogger.recordRetry()
        sleep(500ms * 2^(attempt-1))  // 500ms, 1000ms, 2000ms
        attempt++
      else:
        // exhausted retries
        return false → caller triggers rollback → FAILED
```

### ApprovalGate Mechanics

```
AWAITING_APPROVAL state:
  1. approvalGate.requestApproval() → INSERT approval_checkpoints(AWAITING)
  2. engine pauses (executeGraph returns)
  3. Workflow visible via GET /workflows/{id} as AWAITING_APPROVAL

APPROVE path:
  1. POST /approve → approvalGate.approve()
                  → UPDATE approval_checkpoints SET status=APPROVED
  2. state.setStatus(RUNNING)
  3. state.markCompleted("ReviewAgent")
  4. executeGraph() resumes → loop exits → SUCCEEDED

REJECT path:
  1. POST /reject → approvalGate.reject()
                 → UPDATE approval_checkpoints SET status=REJECTED
  2. rollbackHandler.rollback() (reverse order, opt-in per agent)
  3. state.setStatus(ROLLED_BACK)
```

---

## 11. Rate Limiting Flow

```
Every GET /{shortCode} request:

RateLimitInterceptor.preHandle()
  │
  ├─ key = request.getRemoteAddr()  (client IP)
  │
  ├─ InMemoryRateLimitService.isAllowed(key):
  │     now = Instant.now().toEpochMilli()
  │     windowStart = now - 60_000ms
  │     timestamps = requestLog.get(key)  [ConcurrentHashMap → ArrayDeque]
  │     
  │     evict entries older than windowStart
  │     
  │     if timestamps.size() >= 20:
  │       return false  → 429 RateLimitExceededException
  │     
  │     timestamps.addLast(now)
  │     return true
  │
  └─ true → request proceeds to RedirectController
     false → GlobalExceptionHandler → 429 Too Many Requests

Config:
  MAX_REQUESTS = 20
  WINDOW_MS = 60_000 (60 seconds)
  Scope: per IP, per JVM instance
  Applied to: /** EXCEPT /api/**, /swagger-ui/**, /v3/api-docs/**
```

---

## 12. Expiry Flow

### At URL Creation
```
ShortUrlService.createShortUrl():
  if request.getExpiresInDays() != null:
    entity.expiresAt = LocalDateTime.now().plusDays(expiresInDays)
  else:
    entity.expiresAt = null  // never expires
```

### At Redirect (Dual-Check — Real-Time)
```
ShortUrlService.resolveAndRecordClick():
  shortUrl.isExpired():
    return expiresAt != null && LocalDateTime.now().isAfter(expiresAt)
  
  if expired → throw ShortUrlExpiredException → 410 Gone
```

### At Scheduler (Batch Cleanup)
```
ExpiryCleanupScheduler.deactivateExpiredUrls():
  Runs every 15 minutes (configurable via app.scheduler.expiry-cleanup-delay-ms)

  expired = shortUrlRepository.findExpiredActiveUrls(LocalDateTime.now())
    → SELECT * FROM short_urls
      WHERE is_active = true
        AND expires_at IS NOT NULL
        AND expires_at < :now
    → Uses partial index: idx_expires_at WHERE is_active = TRUE

  for each expired:
    shortUrl.deactivate()  // is_active = false

  shortUrlRepository.saveAll(expired)
  → Batch UPDATE
```

**Why both checks:** The scheduler runs every 15 minutes — there is a window where
a URL is technically expired but still has `is_active = true`. The resolve-time
check closes this gap and guarantees 410 accuracy regardless of scheduler lag.

---

## 13. Error Handling Matrix

All errors return this envelope:
```json
{
  "timestamp": "2024-01-15T10:30:00",
  "status": 404,
  "error": "Not Found",
  "message": "No short URL found for code: xyz",
  "path": "/xyz"
}
```

| Exception | HTTP Status | Trigger |
|---|---|---|
| `ShortUrlNotFoundException` | 404 Not Found | Code not found, or is_active=false |
| `ShortUrlExpiredException` | 410 Gone | expiresAt is in the past |
| `AliasAlreadyExistsException` | 409 Conflict | Custom alias already in use |
| `RateLimitExceededException` | 429 Too Many Requests | > 20 req/min per IP on redirect path |
| `MethodArgumentNotValidException` | 400 Bad Request | Bean validation failure on request body |
| `QrGenerationException` | 500 Internal Server Error | ZXing generation failure |
| Any other `Exception` | 500 Internal Server Error | Unexpected error — message hidden from client |

---

## 14. Security Decisions

| Decision | Implementation | Reason |
|---|---|---|
| IP hashing | SHA-256 hex of raw IP stored in `ip_hash` | Raw IPs are PII. A hash is sufficient for abuse detection without storing personal data |
| Input validation | Bean Validation (`@Pattern`, `@NotBlank`, `@Min`) on DTOs | Prevents malformed/oversized input at the boundary before it reaches service logic |
| URL validation | Regex `^(https?://)...` | Prevents non-HTTP schemes (javascript:, file:, etc.) from being shortened |
| Alias character set | `[a-zA-Z0-9_-]{4,20}` only | Prevents path traversal characters, injection attempts, and oversized input |
| Generic 500 message | "An unexpected error occurred" | Internal error details never leaked to clients |
| No raw SQL | Spring Data JPA + JPQL only | ORM layer prevents SQL injection by construction |
| Soft delete | `is_active = false`, not `DELETE` | No data loss; preserves audit trail |

---

## 15. Test Coverage Summary

### Unit Tests (Mockito — no Spring context, fast)

| Test Class | Cases | What is covered |
|---|---|---|
| `ShortUrlServiceTest` | 11 | Create, custom alias, collision retry, expiry boundary, deactivate, isExpired() |
| `AnalyticsServiceTest` | 5 | Normal analytics, zero clicks, unknown code, expired URL, inactive URL |
| `ExpiryCleanupSchedulerTest` | 4 | Batch deactivation, no-op on empty, single URL, timestamp correctness |
| `InMemoryRateLimitServiceTest` | 5 | Under limit, at limit, over limit, per-key isolation |
| `RequirementAgentTest` | 7 | Unambiguous req, expiry ambiguity, QR ambiguity, multi-keyword, empty, null, context writes |
| `QrCodeServiceTest` | 4 | PNG magic bytes, unknown code, expired code, inactive code |

### Integration Tests (SpringBootTest + H2 + MockMvc)

| Test Class | Cases | What is covered |
|---|---|---|
| `ShortUrlControllerIntegrationTest` | 11 | Full HTTP: create, alias, expiry, duplicate alias 409, bad URL 400, delete 204, info 200, analytics 200 |
| `RedirectControllerIntegrationTest` | 6 | 302 redirect, 404 not found, 404 inactive, **410 expired**, not-yet-expired 302, click recording |
| `OrchestrationEngineIntegrationTest` | 4 | Runs to AWAITING_APPROVAL, approve → SUCCEEDED, reject → ROLLED_BACK, ambiguous req with defaults |

### Test Infrastructure

- **H2 in-memory DB** via `application-test.yml` — no external Postgres required for tests
- **`@BeforeEach` cleanup** — full DB wipe before each integration test for isolation
- **`@ActiveProfiles("test")`** — Flyway disabled; JPA `create-drop` handles schema
- **Async limitation** — `@Async` click recording tested with `Thread.sleep(300)`;
  Awaitility recommended for production test suite

---

## Swagger UI

Full interactive API documentation available at:
```
http://localhost:8080/swagger-ui.html
```

OpenAPI JSON spec:
```
http://localhost:8080/v3/api-docs
```
