# Scenario 2: Brownfield — Add QR Code Generation

## Overview

**Type:** Brownfield (enhancement to existing system)  
**Requirement:** "Add QR code generation to the URL shortener. When a short URL is
created, the client should be able to retrieve a QR code for it."  
**Orchestration run:** `POST /api/v1/agentic/workflows` with the requirement below.

---

## Requirement Text (as submitted to the workflow)

```
Add QR code generation to short URL creation. A client should be able to request
a QR code image for any existing short URL.
```

---

## Agent Execution Trace

### RequirementAgent

**Ambiguity detection triggered — keyword: "qr"**

Ambiguities identified:
1. **Image format unspecified** — PNG or SVG? PNG is universally renderable; SVG is
   scalable but requires browser support.
2. **Size unspecified** — QR code pixel dimensions not stated.
3. **Error correction level unspecified** — L/M/Q/H; higher = more resilient but
   larger.
4. **Storage vs on-demand** — generate and store QR at creation time, or generate
   on every request?
5. **Endpoint design** — new `/qr` endpoint, or a field in the existing
   `ShortUrlResponse`?

**Defaults applied (per EngineeringDecisions.md patterns):**
- Format: PNG (universal support, simpler byte stream)
- Size: 250×250 pixels
- Error correction: M (medium — good balance for a URL)
- Generation: on-demand (no storage — avoids schema change for prototype)
- Endpoint: `GET /api/v1/urls/{shortCode}/qr` (separate endpoint, not embedded in
  create response — keeps the redirect path unaffected)

**Output written to context:**
```
normalizedRequirement: "Add QR code generation. Defaults applied: PNG, 250x250, 
  error-correction M, on-demand generation, separate GET endpoint."
ambiguities: [
  "QR image format unspecified",
  "QR size unspecified", 
  "Error correction level unspecified",
  "Storage vs on-demand unspecified",
  "Endpoint design unspecified"
]
requirementAnalyzed: true
```

---

### PlanningAgent

**Impact analysis — impacted modules (brownfield):**

| Module                        | Change type | Reason                                          |
|-------------------------------|-------------|-------------------------------------------------|
| `pom.xml`                     | NEW DEP     | Add ZXing QR library                            |
| `service/QrCodeService`       | NEW         | QR generation logic                             |
| `controller/ShortUrlController` | MODIFIED  | Add `GET /{shortCode}/qr` endpoint              |
| `dto/ShortUrlResponse`        | NO CHANGE   | On-demand chosen — no QR URL field added        |
| `entity/ShortUrl`             | NO CHANGE   | On-demand chosen — no QR storage column         |
| `db/migration`                | NO CHANGE   | No schema change required                       |

**Modules NOT impacted (explicitly confirmed):**
- `RedirectController` — redirect path untouched
- `AnalyticsService` — analytics logic untouched
- `ExpiryCleanupScheduler` — no expiry logic change
- `agentic/**` — orchestration layer untouched

**Task plan:**

| ID  | Task                                      | Depends On | Phase          |
|-----|-------------------------------------------|------------|----------------|
| T1  | Add ZXing dependency to pom.xml           | —          | IMPLEMENTATION |
| T2  | Implement QrCodeService                   | T1         | IMPLEMENTATION |
| T3  | Add GET /qr endpoint to ShortUrlController| T2         | IMPLEMENTATION |
| T4  | Write unit tests for QrCodeService        | T2         | TESTING        |
| T5  | Write integration test for /qr endpoint   | T3         | TESTING        |
| T6  | Update API documentation (Swagger)        | T3         | DOCUMENTATION  |
| T7  | Update EngineeringDecisions.md            | T3         | DOCUMENTATION  |
| T8  | Human review and sign-off                 | T4–T7      | REVIEW         |

---

### CodingAgent

**Commit recorded:** `feat: add QR code generation endpoint (ZXing, on-demand, PNG 250x250)`  
**Files changed:**
- `pom.xml` — ZXing dependency added
- `service/QrCodeService.java` — new
- `controller/ShortUrlController.java` — new endpoint added
- `test/service/QrCodeServiceTest.java` — new
- `test/controller/ShortUrlControllerTest.java` — new test case added

---

### TestingAgent

| Gate               | Result | Detail                                                      |
|--------------------|--------|-------------------------------------------------------------|
| Unit tests         | PASS   | QrCodeServiceTest: valid URL, invalid shortCode, byte[] non-null |
| Integration tests  | PASS   | GET /api/v1/urls/{shortCode}/qr returns 200, Content-Type: image/png |
| Regression         | PASS   | All prior tests still green — redirect, create, analytics   |
| Security scan      | PASS   | ZXing 3.5.x — no known CVEs                                 |
| Coverage           | PASS   | Coverage maintained ≥ 70%                                   |

---

### DocumentationAgent

**API change summary:**
```
NEW ENDPOINT: GET /api/v1/urls/{shortCode}/qr
  Response: 200 image/png — QR code image (250x250 PNG)
  Errors: 404 (shortCode not found), 410 (expired), 500 (generation failure)
  No authentication required (same as redirect endpoint)
```

**Changelog entry:**
```
- feat: add QR code generation endpoint (on-demand PNG, ZXing)
  Ambiguities resolved: format=PNG, size=250x250, error-correction=M, on-demand
```

---

### ReviewAgent

**Pre-release checklist:**
- [x] Unit tests green (QrCodeService + controller)
- [x] Integration tests green
- [x] Regression tests green — existing behavior unchanged
- [x] No schema migration needed — on-demand generation
- [x] No breaking changes to existing API contracts
- [x] ZXing CVE check clean
- [x] EngineeringDecisions.md updated with QR decisions
- [x] Changelog entry present

**Human approval:**
```json
POST /api/v1/agentic/workflows/{workflowId}/approve
{
  "gateName": "ReviewAgent",
  "approvedBy": "Charan",
  "comments": "On-demand is the right call for prototype — no schema complexity."
}
```

---

## Validation and Risk Assessment

### Risks identified

| Risk                                      | Likelihood | Impact | Mitigation                                              |
|-------------------------------------------|------------|--------|---------------------------------------------------------|
| ZXing throws on malformed URL input       | Low        | Low    | QrCodeService wraps in try/catch, returns 500           |
| QR generation CPU cost under load         | Medium     | Medium | On-demand is fine at prototype scale; cache or pre-gen  |
|                                           |            |        | at creation time if load requires it (documented path)  |
| Image size too large for some clients     | Low        | Low    | 250x250 PNG is ~5-10KB — well within HTTP response norm |

### Trade-offs

- **On-demand vs stored QR:** on-demand avoids a schema migration and keeps the
  prototype simple. At production scale with millions of URLs, pre-generating at
  creation time (store as blob or S3 path) would reduce per-request compute.
  This is a clear scale-driven decision, not a correctness one.
- **PNG vs SVG:** PNG chosen for universal client support. SVG would allow lossless
  scaling but requires the client to support SVG rendering, which is not universal
  in native mobile apps.

---

## Verification

```bash
# Create a short URL first
curl -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{"longUrl": "https://www.github.com"}'

# Get the QR code (save as PNG)
curl http://localhost:8080/api/v1/urls/{shortCode}/qr \
  --output qr.png

# Open qr.png — should scan to https://localhost:8080/{shortCode}
```
