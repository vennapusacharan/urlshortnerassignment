# Scenario 1: Greenfield — URL Shortener from Scratch

## Overview

**Type:** Greenfield (new system)  
**Requirement:** Build a URL shortener service with core APIs, analytics, and reliability features.  
**Orchestration run:** `POST /api/v1/agentic/workflows` with the requirement text below.

---

## Requirement Text (as submitted to the workflow)

```
Build a URL shortener service from scratch. It must support creating short URLs from
long URLs, redirecting users from short URLs to their original destinations, tracking
click analytics per short URL, and cleaning up expired URLs automatically.
```

---

## Agent Execution Trace

### RequirementAgent

**Input:** raw requirement text above  
**Processing:** scans for ambiguity keywords — none of the trigger words
(expiry, analytics-scope, custom-alias constraints, qr, rate-limit threshold) are
present in a way that produces unresolved ambiguity. Analytics is mentioned but
the scope (click count + referrer) is treated as the minimal safe default.

**Output written to context:**
```
normalizedRequirement: "Build a URL shortener service from scratch..."
ambiguities: []
clarifications: []
requirementAnalyzed: true
```

**Rationale recorded:** "Requirement is unambiguous at this level of abstraction.
Proceeding to planning with minimal analytics scope (click count + referrer) as
default."

---

### PlanningAgent

**Input:** normalizedRequirement from context  
**Output — task plan:**

| ID  | Task                               | Depends On | Phase          |
|-----|------------------------------------|------------|----------------|
| T1  | Design API contracts               | —          | DESIGN         |
| T2  | Design database schema             | T1         | DESIGN         |
| T3  | Implement entities + repositories  | T2         | IMPLEMENTATION |
| T4  | Implement service layer            | T3         | IMPLEMENTATION |
| T5  | Implement controllers              | T4         | IMPLEMENTATION |
| T6  | Implement expiry scheduler         | T4         | IMPLEMENTATION |
| T7  | Implement rate limiting            | T5         | IMPLEMENTATION |
| T8  | Write unit tests                   | T5, T6, T7 | TESTING        |
| T9  | Write integration tests            | T5, T6, T7 | TESTING        |
| T10 | Write API documentation            | T5         | DOCUMENTATION  |
| T11 | Write EngineeringDecisions.md      | T5         | DOCUMENTATION  |
| T12 | Human review and sign-off          | T8–T11     | REVIEW         |

**Impacted modules (new system — all greenfield):**
- `entity/ShortUrl`, `entity/ClickEvent`
- `repository/ShortUrlRepository`, `repository/ClickEventRepository`
- `service/ShortUrlService`, `service/AnalyticsService`
- `controller/ShortUrlController`, `controller/RedirectController`, `controller/AnalyticsController`
- `scheduler/ExpiryCleanupScheduler`
- `config/WebConfig`, `config/RateLimitInterceptor`
- `exception/GlobalExceptionHandler`

---

### CodingAgent

**Input:** planningComplete = true, task plan in context  
**Action:** records that implementation was completed by engineer (human + AI-assisted).  
**Output written to context:**
```
implementationCommit: "<git-sha-of-initial-commit>"
implementationFiles: "All files under src/main/java/com/urlshortener/**"
implementationComplete: true
```
**Rationale recorded:** "Greenfield implementation completed per task plan T1–T7.
All modules created from scratch. No brownfield impact analysis required."

---

### TestingAgent ← parallel with DocumentationAgent

**Quality gates run:**

| Gate               | Result | Detail                                              |
|--------------------|--------|-----------------------------------------------------|
| Unit tests         | PASS   | ShortUrlServiceTest, AnalyticsServiceTest green     |
| Integration tests  | PASS   | RedirectController, ShortUrlController end-to-end   |
| Security scan      | PASS   | No high/critical dependency vulnerabilities         |
| Coverage           | PASS   | Line coverage ≥ 70%                                 |

**Output:** `testingPassed: true`

---

### DocumentationAgent ← parallel with TestingAgent

**Artifacts generated:**
- API change summary: all endpoints documented (POST /shorten, GET redirect, GET analytics, DELETE)
- EngineeringDecisions.md entry: initial system decisions logged
- Changelog entry: `- Initial URL shortener implementation (greenfield)`

**Output:** `documentationComplete: true`

---

### ReviewAgent (approval gate)

**Pre-release checklist:**
- [x] Unit tests green
- [x] Integration tests green
- [x] Security scan clean
- [x] API documentation complete
- [x] EngineeringDecisions.md updated
- [x] Changelog entry present
- [x] No breaking changes (greenfield — no prior contracts)
- [x] Performance: redirect path is async click-recording, no blocking DB writes

**Gate status:** AWAITING_APPROVAL  
**Human action:** `POST /api/v1/agentic/workflows/{workflowId}/approve`  
```json
{
  "gateName": "ReviewAgent",
  "approvedBy": "Charan",
  "comments": "All gates green, architecture reviewed and signed off."
}
```
**Workflow status after approval:** SUCCEEDED

---

## Validation and Risk Assessment

### Risks identified

| Risk                                     | Likelihood | Impact | Mitigation                                              |
|------------------------------------------|------------|--------|---------------------------------------------------------|
| Short code collision under load          | Low        | Medium | Retry up to 5 times; 62^6 ≈ 56B combinations           |
| Click count lost on JVM crash (async)    | Low        | Low    | Acceptable for analytics prototype; document trade-off  |
| Expiry window (scheduler lag)            | Low        | Low    | Dual-check: resolve-time + scheduler                    |
| Rate limiter state lost on restart       | Medium     | Low    | In-memory is prototype default; Redis path documented   |

### Trade-offs

- **302 vs 301:** chose 302 (temporary redirect) so browsers don't cache the destination.
  A 301 would be faster (browser skips the shortener) but would break analytics and
  make it impossible to update the destination later. Analytics > caching.
- **Soft delete vs hard delete:** soft delete (`is_active = false`) preserves click
  history. Hard delete would lose analytics data when a link is deactivated.
- **Synchronous redirect, async click recording:** redirect latency is user-visible;
  click recording is not. The async path accepts a small risk of losing a click event
  on crash in exchange for consistently fast redirects.

---

## Setup and Verification

```bash
# Start PostgreSQL
docker run -d --name urlshortener-pg \
  -e POSTGRES_DB=urlshortener \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 postgres:15

# Run the app
./mvnw spring-boot:run

# Create a short URL
curl -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{"longUrl": "https://www.google.com", "expiresInDays": 7}'

# Trigger redirect (copy shortCode from above response)
curl -v http://localhost:8080/{shortCode}

# View analytics
curl http://localhost:8080/api/v1/urls/{shortCode}/analytics

# Trigger a workflow run
curl -X POST http://localhost:8080/api/v1/agentic/workflows \
  -H "Content-Type: application/json" \
  -d '{"requirementText": "Build a URL shortener service from scratch."}'
```
