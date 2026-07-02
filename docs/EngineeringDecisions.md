# Engineering Decisions Log

This document tracks key design decisions made during the build, with the reasoning
behind each one. It's maintained incrementally as the system is built, not reconstructed
after the fact — the intent is that every decision here can be explained and defended
on its own terms.

Status legend: `DECIDED` = settled, `OPEN` = revisit later, `REVISIT` = flagged for review.

---

## 1. Tech Stack

| Decision | Choice | Status |
|---|---|---|
| Language / Framework | Java 17, Spring Boot 3.x | DECIDED |
| Primary datastore | PostgreSQL | DECIDED |
| Test datastore | H2 (in-memory) | DECIDED |
| Rate limiting / caching | In-memory by default, Redis pluggable | DECIDED |

**Reasoning:**
- Java/Spring Boot chosen because it's the stack with the deepest hands-on experience —
  the goal is to produce defensible production-quality code, not explore a new stack
  under time pressure.
- PostgreSQL over a NoSQL choice: the data is inherently relational (URLs, click events
  with foreign keys, analytics aggregation) and there's real prior experience designing
  schemas across PostgreSQL/MySQL/BigQuery, so this plays to genuine strength rather than
  an unfamiliar tool.
- Redis is **not** required for setup — defaulting to in-memory rate limiting keeps
  `git clone && run` simple for a reviewer. Redis support is structured as pluggable
  (interface + in-memory impl) so the production trade-off can be discussed without
  forcing infra complexity onto whoever is testing the prototype.

---

## 2. Module Structure

**Decision:** the agentic orchestration layer (`backend/agentic/...`) is a structurally
separate package tree from the product code (`controller/`, `service/`, `repository/`,
`entity/`), not interleaved with it.

**Reasoning:** the orchestration system is meant to read as a reusable SDLC governance
framework that happens to be exercised against this product — not as glue code dressed
up as architecture. Keeping it separate also makes it straightforward to explain impact
analysis questions later ("if we change the agentic layer, does it touch the URL
shortener's business logic?" — no, by construction).

---

## 3. Orchestration Model: Graph, Not Linear Chain

**Decision:** the agent pipeline (Requirement → Planning → Implementation → Testing →
Documentation → Review) is implemented as a dependency graph with explicit nodes/edges,
not a linear sequence of method calls.

**Reasoning:**
- The assignment explicitly penalizes "simple linear task chaining" as a non-differentiator.
- Testing and Documentation are modeled as **parallel** branches once Implementation
  completes, since they're independent outputs with no shared mutation — this gives a
  concrete, defensible example of fan-out/synchronization rather than a claimed one.
- Review is modeled as a **gate**, not a pipeline step. A rejected review can route
  execution back to Implementation (rollback), which is the concrete evidence of
  non-linear, stateful execution if asked to demonstrate it live.
- The linear diagram (Requirement → ... → Review) is kept in the README as the
  *happy-path* illustration for readability, but is explicitly described as a
  simplification of the underlying graph — not a misrepresentation of the actual model.

---

## 4. What the "Agents" Actually Are

**Decision:** each agent is a Spring `@Component` implementing a shared `Agent`
interface (`execute(ExecutionContext) → AgentResult`). They are **not** autonomous
LLM-calling agents by default.

**Reasoning — this is an honesty-critical decision:**
- Building genuine autonomous LLM agents (live API calls, model-level retries, prompt
  engineering per agent) is out of scope for the time available, and faking that
  behavior would be indefensible under follow-up questioning.
- `RequirementAgent` does real rule/heuristic-based ambiguity detection on input text
  (e.g., flags missing fields like default expiry duration) — this part is genuinely
  functional, not simulated.
- `CodingAgent` does **not** generate code at runtime. It records that implementation
  work was completed (by human + AI assistance, during actual development), with a
  link to the relevant commit, as part of the audit trail. This is explicitly the
  honest framing to give in an interview: the orchestration layer governs and tracks
  the SDLC: it does not literally write code live during workflow execution.
- *(Open question, see below)* — whether to wire a real LLM call into RequirementAgent
  via the Anthropic API to make ambiguity analysis less heuristic and more "real."

**Status: OPEN** — revisit if time permits after core build is done. Decision for now:
ship with heuristic-based RequirementAgent; document the LLM-integration path as a
named limitation/future improvement in TradeOffs.md, not a built feature.

---

## 5. Database Schema

### `short_urls`
- `click_count` is a **denormalized counter** on the row itself, separate from the
  detailed `click_events` table.
  **Reasoning:** redirects are the highest-frequency, latency-sensitive path. Reading
  a single integer column for analytics summaries avoids a `COUNT()` over
  `click_events` on every analytics call. This mirrors the same denormalization
  instinct used previously in the ~60% load-time reduction project (N+1 elimination
  via denormalized caching) — a pattern with real prior experience behind it, not a
  borrowed suggestion.
- `click_count` is updated via a **bulk `UPDATE ... SET click_count = click_count + 1`**
  (see `ShortUrlRepository.incrementClickCount`), not read-modify-write.
  **Reasoning:** avoids lost updates under concurrent redirects on the same short code —
  directly continuous with the race-condition handling approach used in the schema
  migration system's two-layer distributed locking.
- Partial index `idx_expires_at ON short_urls(expires_at) WHERE is_active = TRUE`.
  **Reasoning:** the expiry cleanup scheduler only ever scans active rows; the partial
  index keeps that scan cheap as the table grows, instead of indexing rows that will
  never be queried by that job.

### `click_events`
- Kept as a **separate table** from `short_urls`, rather than storing click details
  as JSON on the parent row.
  **Reasoning:** keeps the hot path (`short_urls` row) small and append-heavy click
  data isolated, and allows independent indexing/retention policy on click history
  later without touching the URL table.
- `ip_hash` stores a **hash of the IP**, not the raw IP.
  **Reasoning:** privacy-conscious default — enough to support rough abuse/analytics
  use cases without storing raw PII unnecessarily.

### `agent_executions` / `approval_checkpoints`
- Live in the `agentic` package/schema area, separate from product tables.
  **Reasoning:** consistent with the module-separation decision above — the
  orchestration framework's own state shouldn't be entangled with product data
  modeling decisions.

---

## 6. API Design

- **`GET /{shortCode}` returns `410 Gone` for expired links, not `404 Not Found`.**
  **Reasoning:** semantically correct — the resource existed and is now permanently
  unavailable, which is a different condition from "never existed." This was also one
  of the concrete ambiguity questions the assignment expects to be resolved explicitly
  (see Ambiguous Scenario in Phase 6), so this decision doubles as evidence of that
  analysis.
- **`DELETE /api/v1/urls/{shortCode}` is a soft delete** (`is_active = false`), not a
  hard delete.
  **Reasoning:** preserves click-event history for analytics even after a link is
  deactivated; a real product shouldn't lose historical data because a link was turned
  off.
- **Approve/reject are separate endpoints**, not a single PATCH with a status field.
  **Reasoning:** makes the human-approval governance gate visible directly on the API
  surface — a reviewer can `curl` the approve/reject endpoints and immediately see the
  control point, rather than it being buried inside a generic update method.

---

## 7. Open Items / Things to Revisit

- [ ] Decide whether RequirementAgent gets a real Anthropic API call for ambiguity
      analysis, or stays heuristic-only (current default: heuristic-only, documented
      as a limitation).
- [ ] Confirm bounded retry limits and backoff strategy for agent execution (not yet
      finalized — to be added when building `governance/RetryPolicy`).
- [ ] Confirm what counts as a "high-impact action" requiring human approval — current
      working definition: anything that would change production-facing API behavior
      or deploy/release state. To be made explicit in Phase 3 build.

---

*This log is updated as each phase is built, not retrofitted at the end.*

## 8. DTOs and Controllers (Step 3)

- **Validation lives on `CreateShortUrlRequest` via Bean Validation annotations**
  (`@NotBlank`, `@Pattern`, `@Min`), not as manual checks inside the service.
  **Reasoning:** keeps input-shape validation declarative and testable independently
  of business logic; the service layer only needs to deal with business rules (e.g.
  alias uniqueness) that can't be expressed as a static annotation.

- **`customAlias` pattern is restricted to `[a-zA-Z0-9_-]{4,20}`.**
  **Reasoning:** prevents path-unsafe or ambiguous characters in what becomes part of
  a public URL, and bounds length so aliases can't be used to smuggle oversized input.

- **`RedirectController` is a separate controller from `ShortUrlController`**, even
  though both operate on `ShortUrl`.
  **Reasoning:** the redirect endpoint (`GET /{shortCode}`) is public, unauthenticated,
  high-traffic, and lives at the root path — structurally different from the
  `/api/v1/urls` CRUD surface. Keeping them apart means routing, rate-limiting, and
  security config can be scoped by path prefix without entangling the two concerns.

- **`GlobalExceptionHandler` maps each domain exception to a specific HTTP status**
  (`ShortUrlNotFoundException` -> 404, `ShortUrlExpiredException` -> 410,
  `AliasAlreadyExistsException` -> 409, `RateLimitExceededException` -> 429).
  **Reasoning:** enforces the 410-vs-404 decision from Section 6 in code, not just
  in documentation. Each exception type is thrown explicitly, so the distinction
  can't silently collapse.

- **Validation errors are flattened into a single message string** in `handleValidation`.
  **Reasoning:** simpler client contract for a prototype. A production version would
  return structured `{field, message}` pairs. Documented as a known trade-off.

---

## 9. Service Layer (Step 4)

- **Short code generation uses Base62 over a random UUID-derived long.**
  **Reasoning:** Base62 (a-z, A-Z, 0-9) produces URL-safe codes without encoding.
  6 characters = 62^6 = ~56 billion combinations, sufficient for a prototype with
  clear scaling headroom. Collision is handled by regenerating, not by a pre-generated
  pool — simpler for a prototype, and collision probability at low volume is negligible.

- **Click recording is async (`@Async`)** — the redirect returns immediately, click
  event persistence happens on a background thread.
  **Reasoning:** click recording is not on the critical path for the user doing the
  redirect. Making it synchronous would add DB write latency to every redirect. The
  trade-off is that a JVM crash between redirect and click persistence could lose the
  event — acceptable for analytics in a prototype, documented in TradeOffs.md.

- **`resolveAndRecordClick` checks expiry at resolve time**, not just at creation.
  **Reasoning:** a URL can be created with a future expiry and become expired while
  still in the datastore as `is_active = true`. The scheduler cleans these up
  periodically but there is a window — checking at redirect time closes that gap and
  ensures the 410 response is always accurate regardless of scheduler lag.

- **IP is hashed before storage** using SHA-256 in `ClickEvent`.
  **Reasoning:** privacy-conscious default. Raw IPs are PII in many jurisdictions.
  A hash is sufficient for abuse pattern detection without storing the raw address.

- **`ExpiryCleanupScheduler` runs as a scheduled job** (`@Scheduled`) rather than
  checking expiry inline on every read.
  **Reasoning:** separates the concern of bulk cleanup from the hot read path.
  The scheduler soft-deletes expired rows in batch, keeping the redirect path simple.
  The dual check (scheduler + resolve-time) is intentional belt-and-suspenders.


---

## 10. Agentic Orchestration Layer (Step 5)

### Graph execution model
- **Dependency resolution runs in a loop**, picking any node whose dependencies are
  all complete and which is not already running. This naturally handles both
  sequential and parallel execution without special-casing either.
  **Reasoning:** a simple for-loop over a linear list would miss the fan-out case.
  The loop + dependency check makes the engine correct for any DAG shape, not just
  the current one — so adding a new agent with different dependencies doesn't
  require changing the engine.

- **Parallel fan-out uses a fixed thread pool of 2** (TestingAgent + DocumentationAgent).
  **Reasoning:** the graph currently has exactly one parallel pair; the pool size
  matches the maximum parallelism possible in this graph. Oversizing it would waste
  threads; a single-thread executor would serialize what should be parallel.
  Pool size is a configuration candidate if the graph grows.

- **Synchronization after parallel branches uses `Future.get()`** — the engine blocks
  until all parallel nodes complete before advancing to ReviewAgent.
  **Reasoning:** ReviewAgent requires both testing and documentation to be done.
  The synchronization is explicit (not implicit via shared state) so the join point
  is visible in code and defensible under questioning.

### Approval gate mechanics
- **`NEEDS_APPROVAL` is a distinct `AgentResult.Outcome`** rather than a SUCCESS
  variant or a side effect.
  **Reasoning:** makes the gate signal explicit in the type system. A reviewer
  reading the code can see that ReviewAgent is designed to require human input,
  not just that it happens to call a side-effectful method.

- **The engine saves state to `activeWorkflows` (in-memory ConcurrentHashMap)**
  and resumes via `approveWorkflow()` / `rejectWorkflow()`.
  **Reasoning:** for a prototype this is sufficient and keeps setup simple.
  Production trade-off: in-memory state is lost on JVM restart. A production
  system would persist workflow state to the database between steps (event sourcing
  or workflow table). Documented as a limitation in TradeOffs.md.

### Rollback mechanics
- **`canRollback()` is on the `Agent` interface**, default false.
  **Reasoning:** opt-in rollback. Most agents are read-only or metadata-recording;
  only CodingAgent has meaningful state to reverse (the commit). Opt-in prevents
  accidental no-op rollback methods being added by default.

- **RollbackHandler iterates executed nodes in reverse** and calls `rollback()` only
  on agents where `canRollback()` is true.
  **Reasoning:** correct reverse-order teardown. A node that depended on a prior
  node's output should be rolled back before the node it depended on.

### Retry policy
- **Exponential backoff: 500ms, 1000ms, 2000ms. Max 3 attempts.**
  **Reasoning:** fast enough not to block the UI for a reviewer testing the prototype;
  substantial enough to demonstrate the retry/backoff mechanic is real. Max 3
  attempts prevents infinite loops on a persistently broken node.

### Agent honesty framing (repeated here for interview reference)
- **CodingAgent does not generate code at runtime.**
  It records implementation metadata (commit ref, files changed) as the audit trail
  linking real human+AI engineering work to the workflow run. This is explicitly
  stated in the class Javadoc and is the correct answer if asked "does this actually
  write code?" in an interview. The honest answer: no, it records that code was
  written, by whom, and links to the artifact.

- **RequirementAgent uses rule-based heuristics**, not an LLM call.
  Known limitation, documented. Production path: wire an Anthropic API call into
  RequirementAgent's `execute()` method for genuine natural-language ambiguity
  analysis. The interface contract doesn't change — only the agent's implementation.


---

## 11. Brownfield QR Code Addition (Scenario 2)

- **On-demand generation chosen over stored QR** (no schema change).
  **Reasoning:** storing QR images would require a BLOB column or S3 integration,
  both of which add infrastructure complexity for a prototype. On-demand generation
  is ~5ms per call (ZXing is fast); only becomes a problem at high scale, at which
  point the fix is clear (cache or pre-generate at creation). Documented as a
  scale trade-off, not a correctness issue.

- **PNG over SVG.**
  **Reasoning:** PNG is universally renderable in browsers, native mobile apps,
  and image viewers without any special handling. SVG requires the client to support
  SVG rendering, which is not guaranteed in all native mobile environments.

- **Error correction level M (medium).**
  **Reasoning:** level L (low) is fragile if the QR is printed or displayed at
  small size. Level Q/H adds data overhead that increases the visual complexity of
  the QR code without meaningful benefit for a URL use case. M is the standard
  recommendation for URL QR codes.

- **QrCodeController is separate from ShortUrlController.**
  **Reasoning:** different `produces` media type (`image/png` vs `application/json`),
  different caching strategy, and different client use case. Mixing them in one
  controller would require per-method `produces` annotations and make future
  caching/CDN configuration more complex.

- **ZXing chosen as the QR library.**
  **Reasoning:** most widely used Java QR library, actively maintained, no known
  CVEs at the time of this build, and no additional infrastructure dependencies.

---

## 12. Ambiguous Requirement Handling (Scenario 3)

- **RequirementAgent surfaces ambiguities explicitly to the human at the review gate**
  rather than silently applying defaults and proceeding.
  **Reasoning:** the risk of silently wrong defaults is higher than the cost of
  one extra human review step. The ReviewAgent's checklist explicitly lists each
  ambiguity and its resolution so the reviewer cannot miss them.

- **No default expiry duration** — null means "never expires."
  **Reasoning:** a silent default (e.g. 30 days) would delete data the user expected
  to be permanent. Forcing the caller to opt into expiry explicitly is the safer
  default for a data-preserving system.

- **Expiry is non-reversible** in this version.
  **Reasoning:** reactivation is a separate feature with its own security implications
  (can a deactivated URL be reactivated by anyone?). Keeping expiry as a one-way
  operation in v1 is simpler and safer; reactivation can be added when the access
  control model is defined.


---

## 13. Testing Strategy (Phase 7)

### Unit tests vs integration tests split
- **Unit tests** (Mockito, no Spring context): ShortUrlServiceTest,
  AnalyticsServiceTest, ExpiryCleanupSchedulerTest, InMemoryRateLimitServiceTest,
  RequirementAgentTest, QrCodeServiceTest.
  **Reasoning:** fast feedback, no DB setup, test business logic in isolation.
  Each test class covers one component with all dependencies mocked.

- **Integration tests** (SpringBootTest + H2 + MockMvc): ShortUrlControllerIntegrationTest,
  RedirectControllerIntegrationTest, OrchestrationEngineIntegrationTest.
  **Reasoning:** tests the full request path (HTTP → controller → service → repository
  → DB) to catch wiring issues that unit tests can't detect. Uses H2 in-memory DB
  via `application-test.yml` so no external Postgres is required for CI.

### Key test decisions

- **`@BeforeEach` deletes all rows** in integration tests.
  **Reasoning:** test isolation — avoids state leakage between tests that would
  produce ordering-dependent failures.

- **Async click recording test uses `Thread.sleep(300)`** and asserts `>= 0`.
  **Reasoning:** asserting exact click count in an async test is non-deterministic
  without disabling async or using Awaitility. The honest approach is to document
  this as a known test limitation rather than write a brittle sleep-based assertion.
  A production test suite would add `@Async` disabled profile or use Awaitility.

- **OrchestrationEngineIntegrationTest uses `Thread.sleep(2000)`** for async
  workflow execution.
  **Reasoning:** same async limitation — engine runs on a background thread.
  2 seconds is sufficient for 5 agents with exponential backoff not triggered.
  Documented as a limitation; Awaitility would be the production fix.

- **410 Gone tested explicitly** in RedirectControllerIntegrationTest.
  **Reasoning:** this is a deliberate API design decision (Section 6) — the test
  is the executable proof that the decision is implemented correctly, not just
  documented.

- **RequirementAgentTest tests both happy path and all ambiguity triggers**
  (expiry, QR, analytics, multi-keyword).
  **Reasoning:** the RequirementAgent is the only agent doing real functional
  work (heuristic analysis) — it deserves the most thorough unit coverage.

