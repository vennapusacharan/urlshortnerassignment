# Trade-offs and Limitations

This document is honest about what was simplified for the prototype and what the
production path looks like for each decision.

---

## 1. In-Memory Rate Limiting

**Current:** `InMemoryRateLimitService` — sliding window per IP, stored in a
`ConcurrentHashMap` local to the JVM.

**Limitation:** state is lost on restart; does not work correctly across multiple
instances.

**Production path:** replace with a Redis-backed implementation of the same
`RateLimitService` interface. No other code changes needed — the interface contract
is already defined for this swap.

---

## 2. Async Click Recording — Potential Event Loss

**Current:** click events are persisted on a background thread (`@Async`). If the
JVM crashes between the redirect response and the DB write, that click is lost.

**Limitation:** analytics counts may be slightly under-reported under crash scenarios.

**Production path:** use an outbox pattern or a message queue (GCP Pub/Sub / Kafka)
to durably record clicks before processing. The redirect path writes to an outbox
table synchronously; a consumer processes it asynchronously.

---

## 3. Workflow State Is In-Memory

**Current:** `OrchestrationEngine` stores active workflow state in a
`ConcurrentHashMap`. A JVM restart loses all in-flight workflow state.

**Limitation:** workflows cannot survive a restart; no horizontal scaling of the
orchestration layer.

**Production path:** persist workflow state to a `workflow_state` table after each
node transition (event-sourcing style). On restart, reload in-progress workflows
and resume from the last completed node. This is the standard durable workflow
pattern (similar to what Temporal or AWS Step Functions provide).

---

## 4. Agents Are Heuristic, Not LLM-Backed

**Current:** `RequirementAgent` uses keyword-matching rules to detect ambiguity.
`CodingAgent`, `TestingAgent`, `DocumentationAgent` record metadata — they do not
call an LLM at runtime.

**Limitation:** ambiguity detection is only as good as the keyword list; misses
novel ambiguities not covered by existing rules.

**Production path:** wire an LLM API call (e.g. Anthropic Claude via
`/v1/messages`) into `RequirementAgent.execute()`. The `Agent` interface contract
does not change — only the implementation. This was deliberately scoped out to keep
the prototype runnable without an API key.

---

## 5. Validation Errors Return a Flat String

**Current:** `GlobalExceptionHandler` flattens multiple field validation errors
into a single joined string.

**Limitation:** client-side form validation cannot map errors back to individual
fields.

**Production path:** return a structured `{ "errors": [{"field": "longUrl",
"message": "..."}] }` response body.

---

## 6. No Authentication / Authorization

**Current:** all endpoints are public. Anyone can create, delete, or view analytics
for any short URL.

**Limitation:** not suitable for production without access control.

**Production path:** add Spring Security with JWT. `created_by` column on
`short_urls` is already in the schema — the auth layer populates it and enforces
that only the creator can delete their own URLs.

---

## 7. QR Code Is Generated On-Demand, Not Cached

**Current:** every `GET /qr` call regenerates the PNG via ZXing.

**Limitation:** redundant CPU work at high request rates for the same short code.

**Production path:** cache generated QR bytes in Redis with the short code as key,
or pre-generate at creation time and store the byte array (or an object storage
path) on the `short_urls` row.

---

## 8. Short Code Generation Uses Random + Retry

**Current:** 6-char Base62 code generated randomly; collision handled by retrying
up to 5 times.

**Limitation:** at very high URL counts (approaching 62^6 ≈ 56 billion) collision
probability increases and retries become more frequent.

**Production path:** switch to a distributed counter (Redis INCR) encoded to
Base62, which eliminates collision entirely. Alternatively, use a pre-generated
pool of codes consumed atomically.

---

## 9. Test Async Assertions Use Thread.sleep

**Current:** integration tests that involve `@Async` operations use `Thread.sleep`
to wait for background processing.

**Limitation:** brittle under slow CI environments; may produce false negatives.

**Production path:** use [Awaitility](https://github.com/awaitility/awaitility) for
polling-based async assertions with configurable timeout and interval.

---

## 10. Expiry Cleanup Has a Precision Window

**Current:** the `ExpiryCleanupScheduler` runs every 15 minutes. A URL that expires
at 10:01 may still redirect successfully until 10:15 when the scheduler next runs.

**Mitigation already in place:** `resolveAndRecordClick` checks `isExpired()` at
redirect time, so the 410 response is always accurate regardless of scheduler lag.
The scheduler is belt-and-suspenders for setting `is_active = false` in bulk.

**Production path:** reduce scheduler frequency or use a Redis TTL-based expiry
signal to trigger immediate deactivation.
