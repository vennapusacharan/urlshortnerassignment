# Scenario 3: Ambiguous — "URLs Should Expire Automatically"

## Overview

**Type:** Ambiguous requirement  
**Requirement (as received):** "URLs should expire automatically."  
**Why it is ambiguous:** the statement names a feature but specifies none of its
semantics. Every dimension of "expire" is undefined. The orchestration workflow
surfaces these gaps explicitly rather than silently applying defaults and hiding them.

---

## Requirement Text (as submitted to the workflow)

```
URLs should expire automatically.
```

---

## Agent Execution Trace

### RequirementAgent

**Ambiguity detection triggered — keyword: "expir"**

**Ambiguities identified:**

| # | Question                                           | Impact                                                         |
|---|----------------------------------------------------|----------------------------------------------------------------|
| 1 | What is the default expiry duration?               | Determines scheduler frequency and user expectation           |
| 2 | Is expiry configurable per URL?                    | Drives schema design (nullable `expires_at` vs fixed TTL)     |
| 3 | What HTTP status for an expired URL?               | 404 (not found) vs 410 (Gone) — different client semantics    |
| 4 | Can expired URLs be reactivated?                   | Determines whether expiry is a soft or hard state change      |
| 5 | Should the scheduler hard-delete or soft-delete?   | Affects analytics history and auditability                    |
| 6 | What is the cleanup frequency?                     | Determines the precision of the expiry window                 |

**Defaults applied (per EngineeringDecisions.md, Section 6 and 9):**

| Question                        | Decision                         | Rationale                                                   |
|---------------------------------|----------------------------------|-------------------------------------------------------------|
| Default expiry duration         | No default — null = never expires | Forces caller to be explicit; avoids silent data loss       |
| Configurable per URL?           | Yes — `expiresInDays` in request | Schema uses nullable `expires_at`; more flexible than TTL   |
| HTTP status for expired URL     | 410 Gone                         | Semantically correct; 404 implies "never existed"           |
| Can expired URLs be reactivated?| No — soft delete is permanent    | Simplest safe default; reactivation is a separate feature   |
| Scheduler behaviour             | Soft delete (`is_active = false`)| Preserves click analytics history after expiry              |
| Cleanup frequency               | Every 15 minutes                 | Acceptable precision for URL expiry; configurable via yml   |

**Output written to context:**
```
normalizedRequirement: "URLs should expire automatically.

REQUIREMENT (normalized):
- Short URLs support optional per-URL expiry via expiresInDays at creation time
- Null expiresInDays = URL never expires
- Expired URLs return 410 Gone (not 404 Not Found)
- Expiry is enforced at two points: 
    1. Resolve time (redirect path checks isExpired() before redirecting)
    2. Scheduler (runs every 15 minutes, deactivates expired active URLs in batch)
- Expired URLs cannot be reactivated (soft delete is permanent for this feature)
- Click history is preserved after expiry (soft delete, not hard delete)

AMBIGUITIES IDENTIFIED (resolved with defaults):
  - Default expiry duration
  - Expiry configurability per URL
  - HTTP status for expired URL
  - URL reactivation after expiry
  - Scheduler soft vs hard delete
  - Cleanup frequency"

ambiguities: [6 items as above]
requirementAnalyzed: true
```

**Rationale recorded:** "Found 6 ambiguities in 5-word requirement. All resolved with
safe, conservative defaults per EngineeringDecisions.md. Flagged for human review gate.
Engineer must confirm defaults match product intent before release."

---

### PlanningAgent

**Impact analysis:**

| Module                              | Change type  | Reason                                              |
|-------------------------------------|--------------|-----------------------------------------------------|
| `entity/ShortUrl`                   | MODIFIED     | `expires_at` nullable column, `isExpired()` method  |
| `db/migration/V1__init.sql`         | MODIFIED     | `expires_at TIMESTAMP` column, partial index        |
| `dto/CreateShortUrlRequest`         | MODIFIED     | `expiresInDays` field with `@Min(1)` validation     |
| `dto/ShortUrlResponse`              | MODIFIED     | `expiresAt` field in response                       |
| `service/ShortUrlService`           | MODIFIED     | Set `expiresAt` from `expiresInDays` at creation;  |
|                                     |              | check `isExpired()` in `resolveAndRecordClick()`    |
| `controller/RedirectController`     | NO CHANGE    | Delegates to service — expiry check is in service   |
| `scheduler/ExpiryCleanupScheduler`  | NEW          | Batch soft-delete of expired active URLs            |
| `exception/ShortUrlExpiredException`| NEW          | Distinct exception type for 410 vs 404              |
| `exception/GlobalExceptionHandler`  | MODIFIED     | Map `ShortUrlExpiredException` → 410 Gone           |

**Modules explicitly NOT impacted:**
- `AnalyticsService` — click history preserved, no change
- `agentic/**` — orchestration layer untouched

**Task plan:**

| ID  | Task                                          | Depends On | Phase          |
|-----|-----------------------------------------------|------------|----------------|
| T1  | Confirm ambiguity resolutions with stakeholder| —          | DESIGN         |
| T2  | Add `expires_at` to schema + entity           | T1         | IMPLEMENTATION |
| T3  | Add `expiresInDays` to request DTO            | T1         | IMPLEMENTATION |
| T4  | Add expiry check to ShortUrlService           | T2, T3     | IMPLEMENTATION |
| T5  | Add ShortUrlExpiredException → 410 mapping    | T2         | IMPLEMENTATION |
| T6  | Implement ExpiryCleanupScheduler              | T2         | IMPLEMENTATION |
| T7  | Unit tests for expiry logic                   | T4, T5, T6 | TESTING        |
| T8  | Integration tests (expired URL returns 410)   | T4, T5     | TESTING        |
| T9  | Update API documentation                      | T4, T5     | DOCUMENTATION  |
| T10 | Update EngineeringDecisions.md                | T1         | DOCUMENTATION  |
| T11 | Human review and sign-off on defaults         | T7–T10     | REVIEW         |

---

### CodingAgent

**Commit recorded:** `feat: implement URL expiry with scheduler and 410 response`  
**Files changed:**
- `entity/ShortUrl.java` — `expires_at`, `isExpired()`
- `dto/CreateShortUrlRequest.java` — `expiresInDays`
- `dto/ShortUrlResponse.java` — `expiresAt`
- `service/ShortUrlService.java` — expiry set at creation, check at resolve
- `exception/ShortUrlExpiredException.java` — new
- `exception/GlobalExceptionHandler.java` — 410 mapping added
- `scheduler/ExpiryCleanupScheduler.java` — new
- `db/migration/V1__init.sql` — `expires_at` column, partial index

---

### TestingAgent

| Gate               | Result | Detail                                                           |
|--------------------|--------|------------------------------------------------------------------|
| Unit tests         | PASS   | isExpired() returns true after expiry time; false before         |
| Integration tests  | PASS   | GET /{shortCode} returns 410 for expired URL                     |
| Regression         | PASS   | Existing URLs with no expiry unaffected                          |
| Security scan      | PASS   | No new dependencies introduced                                   |
| Coverage           | PASS   | Expiry paths fully covered                                       |

---

### ReviewAgent

**Pre-release checklist:**
- [x] 410 vs 404 decision confirmed in EngineeringDecisions.md
- [x] Soft delete confirmed — analytics preserved
- [x] Dual-check expiry (resolve-time + scheduler) documented
- [x] Scheduler frequency configurable via `application.yml`
- [x] All tests green
- [x] No breaking changes — `expiresInDays` is optional in request

**Critical human review note:**  
"RequirementAgent identified 6 ambiguities. All resolved with documented defaults.
Engineer must confirm with product owner that:
  1. No default expiry (null = forever) matches product intent.
  2. 410 Gone is acceptable to client teams (some clients treat 4xx uniformly).
  3. Expiry is non-reversible in this version.
If any of the above are wrong, reject this gate and resubmit with corrected defaults."

**Human action if defaults confirmed:**
```json
POST /api/v1/agentic/workflows/{workflowId}/approve
{
  "gateName": "ReviewAgent",
  "approvedBy": "Charan",
  "comments": "Defaults confirmed with product. 410, soft delete, no reactivation."
}
```

**Human action if defaults wrong (demonstrates rollback path):**
```json
POST /api/v1/agentic/workflows/{workflowId}/reject
{
  "gateName": "ReviewAgent",
  "rejectedBy": "Charan",
  "reason": "Default expiry should be 30 days, not null. Resubmit with updated default."
}
```
→ Engine rolls back CodingAgent state, re-enters planning with corrected requirement.

---

## Validation and Risk Assessment

### Risks identified

| Risk                                         | Likelihood | Impact | Mitigation                                              |
|----------------------------------------------|------------|--------|---------------------------------------------------------|
| Scheduler lag: URL serves traffic after expiry | Low       | Low    | Dual-check at resolve time closes the window            |
| Wrong default chosen without stakeholder input | Medium    | Medium | ReviewAgent explicitly flags ambiguities for human sign-off |
| Client code treats 410 same as 404           | Low        | Low    | Documented in API contract; client teams alerted         |
| Scheduler deactivates valid URLs (clock skew)| Very low   | High   | `isExpired()` uses `LocalDateTime.now()` — same JVM clock |

### Key lesson from this scenario

Ambiguous requirements are the most common cause of rework. The RequirementAgent's
value is not in generating code — it's in making the missing decisions **explicit and
visible** before any code is written, and ensuring a human signs off on them before
release. Without this step, the engineer would have silently chosen defaults (or not
chosen them at all), and the product would behave in ways the stakeholder didn't
expect.

---

## Verification

```bash
# Create a URL that expires in 1 day
curl -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{"longUrl": "https://google.com", "expiresInDays": 1}'

# Simulate expiry by directly updating DB
psql -U postgres -d urlshortener \
  -c "UPDATE short_urls SET expires_at = now() - interval '1 minute' WHERE short_code = '{shortCode}';"

# Should return 410 Gone
curl -v http://localhost:8080/{shortCode}
```
