---
name: k6-testing-verify
description: >-
  Guides systematic k6 performance testing and result verification for HTTP/REST
  systems across five stages: scoping test components (isolated API, API
  integration, E2E flow), defining test rationale (limit discovery vs. SLO
  reliability verification), modeling workload (VU-based vs. arrival-rate),
  selecting checks/thresholds and test types (smoke, average, stress, soak,
  spike, breakpoint), and verifying/diagnosing test results. Use whenever the
  user wants to design, review, write, or analyze k6 load tests.
---

# k6 Performance Testing & Verification Workflow

Follow this 5-stage protocol whenever designing a k6 test plan, authoring k6 scripts, or verifying k6 test results. Complete each stage in order—decisions in earlier stages directly constrain later ones.

```text
1. Scope Components ──► 2. Define Rationale ──► 3. Model Workload ──► 4. Design Test ──► 5. Verify & Diagnose
```

---

## Stage 1 — Identify Test Components (Scope)

Classify what is under test before writing a single line of k6 code:

| Component Scope | What It Tests | Typical Dependencies | Primary Use Case | Key Risks / Isolation Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Isolated API** (Single Endpoint) | One endpoint in isolation (e.g., `GET /items`, `POST /login`) | Mocked or minimal downstream; single DB/cache path | Baseline latency, raw RPS ceiling, query/index or cache tuning | Fast root-cause isolation; misses cross-endpoint contention and shared pool exhaustion |
| **API Integration** (Multi-API / Subsystem) | Interacting endpoints or a bounded subsystem (e.g., Auth + Gateway + Service + DB/Redis) | Real DB, cache, gateway, rate limiters, queues | Verify connection pools, lock contention, backpressure, circuit breakers, idempotency | Requires realistic test data seeding and cleanup between runs |
| **End-to-End (E2E) Flow** | Multi-step user journey (e.g., Login → Browse → Cart → Checkout → Order Status) | Full production-like stack | Validate business workflows and realistic traffic mixes under load | Needs dynamic correlation (tokens, IDs), think time (`sleep`), and tagged requests so slow steps are not masked |

**Rule:** Start with **Isolated API** to establish clean baselines, then graduate to **API Integration** and **E2E Flow** to expose cross-cutting contention.

---

## Stage 2 — Define Rationale & Objectives

Explicitly state **why** the test is being run. Almost every k6 test serves one of two objectives:

### Objective A — Discover Bottlenecks & System Limits
- **Goal:** Find where and how the system degrades or fails (max sustainable RPS, saturation knee, DB pool exhaustion, CPU/memory ceiling, lock/deadlock behavior, graceful degradation).
- **Implications:**
  - Ramp load past expected capacity (`stress`, `spike`, or `breakpoint`).
  - Thresholds act primarily as **safety abort conditions** (`abortOnFail: true`) or inflection markers, not pass/fail release gates.
  - Pair k6 output with server-side telemetry (CPU, GC, thread/DB pools, slow queries) to pinpoint the limiting resource.

### Objective B — Verify Reliability & SLOs Under Defined Load
- **Goal:** Prove the system meets agreed latency, error-rate, and correctness targets under a specified traffic profile (e.g., expected peak + safety margin).
- **Implications:**
  - Hold a defined, repeatable load profile (`smoke`, `average`, or `soak`).
  - Enforce strict **pass/fail `thresholds`** tied to SLOs so CI/CD fails automatically on regressions.
  - Verify functional correctness under load via `check()` (status codes, payload invariants, no data corruption).

---

## Stage 3 — Model Traffic Workload (VUs vs. Requests)

Choose between a **Closed Model (VU-based)** and an **Open Model (Request / Arrival-Rate)** based on how real traffic arrives:

| Dimension | Closed Model (VU-based) | Open Model (Arrival-Rate / Request-based) |
| :--- | :--- | :--- |
| **k6 Executors** | `constant-vus`, `ramping-vus`, `per-vu-iterations`, `shared-iterations` | `constant-arrival-rate`, `ramping-arrival-rate` |
| **How Load Scales** | Fixed number of virtual users running a loop; next request waits for previous response + `sleep()` | Fixed request/iteration arrival rate (`rate` per `timeUnit`) independent of server latency |
| **Coordinated Omission** | **Vulnerable** — when server slows down, VUs automatically send fewer RPS, hiding overload | **Immune** — continues sending target RPS even as latency climbs (exposes queueing & saturation) |
| **Best For** | E2E user journeys with think time, session-bound workflows, fixed-concurrency internal tools | Public HTTP/REST APIs, SLO verification at target RPS, stress/spike/breakpoint tests |
| **Watch Out For** | Unrealistic throughput claims if `sleep()` is omitted or server stalls | Must size `preAllocatedVUs` & `maxVUs` properly; monitor `dropped_iterations` (must be `0`) |

### Standard k6 `scenarios` Patterns

```javascript
export const options = {
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  scenarios: {
    // Closed model: E2E user flow with think time
    e2e_users: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '1m', target: 50 },
        { duration: '5m', target: 50 },
        { duration: '1m', target: 0 },
      ],
      exec: 'userFlow',
    },
    // Open model: Constant RPS against an API
    api_rps: {
      executor: 'constant-arrival-rate',
      rate: 100,
      timeUnit: '1s',
      duration: '5m',
      preAllocatedVUs: 50,
      maxVUs: 200,
      exec: 'apiEndpoint',
    },
  },
};
```

---

## Stage 4 — Design the Test (Checks, Thresholds & Test Types)

### 4.1. `check()` vs. `thresholds`

| Mechanism | Purpose | Fails k6 Exit Code? | When to Use |
| :--- | :--- | :--- | :--- |
| **`check()`** | Per-request/iteration boolean assertions (HTTP status, JSON fields, auth, business invariants) | **No** (records pass/fail into `checks` rate metric) | Always use to verify responses are functionally valid—a fast `200 OK` with an empty/wrong body is still a failure |
| **`thresholds`** | Global or tagged pass/fail SLO gates on any built-in or custom metric (`Trend`, `Rate`, `Counter`, `Gauge`) | **Yes** (exits non-zero on breach; supports `abortOnFail: true` + `delayAbortEval`) | Required for SLO verification (Objective B) and CI/CD gates; optional safety circuit-breaker for breakpoint tests (Objective A) |

**Best Practices:**
- **Never rely on `http_req_failed` alone:** Pair it with `checks: ['rate>0.99']` to catch silent business errors.
- **Separate expected non-2xx responses:** When testing rate limiting (`429`), conflict/idempotency (`409`), or load shedding (`503`), use `http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409))` or track expected statuses in custom `Counter`/`Rate` metrics so `http_req_failed` reflects true unexpected failures.
- **Tag requests by endpoint/step:** Pass `{ tags: { endpoint: 'checkout' } }` to `http.post(...)` and set per-tag thresholds like `'http_req_duration{endpoint:checkout}': ['p(95)<500']` so fast health/read calls do not hide slow writes.

### 4.2. The 6 Standard k6 Test Types

| Test Type | Primary Objective | Load Profile | Typical Duration | Recommended Executor | What It Validates |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Smoke** | Sanity & script verify | Minimal (1–5 VUs or 1–5 RPS) | 30s – 2m | `constant-vus` / `shared-iterations` | Script syntax, auth, seed data, zero baseline errors |
| **Average-Load** | Objective B (SLO) | Ramp-up → steady normal load → ramp-down | 10m – 30m | `ramping-vus` or `ramping-arrival-rate` | Day-to-day SLO compliance and baseline resource usage |
| **Stress** | Objective A & B | Ramp above expected peak (e.g., 1.5x–3x) → hold → ramp-down | 15m – 45m | `ramping-arrival-rate` or `ramping-vus` | Stability past peak, load shedding/backpressure, **post-load recovery** |
| **Soak (Endurance)** | Objective B (Stability) | Steady average-to-high load over long period | 1h – 12h+ | `constant-arrival-rate` or `constant-vus` | Memory leaks, DB/socket pool leaks, disk/log growth, GC drift |
| **Spike** | Objective A (Resilience) | Low baseline → sudden extreme surge → rapid drop → baseline | 5m – 15m | `ramping-arrival-rate` | Autoscaling lag, queueing, rate limiters, circuit breakers, recovery speed |
| **Breakpoint** | Objective A (Capacity) | Continuous upward ramp until SLO/system breaks | Until abort (10m – 60m) | `ramping-arrival-rate` + `abortOnFail` | Exact capacity ceiling (max RPS/VUs before latency/error knee) |

---

## Stage 5 — Verify Results & Diagnose Root Causes

### 5.1. Acceptance Metrics (Pass / Fail Gates)

Always include `summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max']` in `options` so `p(99)` is never missing from summaries.

| Category | k6 Metric | What to Verify |
| :--- | :--- | :--- |
| **Test Integrity** *(check first!)* | `dropped_iterations`, `vus_max`, achieved `http_reqs` rate | `dropped_iterations == 0` (or `< 0.5%`). If high, the **load generator** ran out of VUs/CPU—mark result **INCONCLUSIVE**, raise `maxVUs` or scale generator, and re-run. |
| **Reliability** | `http_req_failed`, `checks`, custom error `Rate`/`Counter` | Unexpected error rate within SLO (e.g., `< 0.1%` or `< 1%`); `checks` pass rate meets target (e.g., `> 99%`). |
| **Latency** | `http_req_duration` (`med`, `p(95)`, `p(99)`, `max`) + per-tag `http_req_duration{endpoint:...}` | Tail latencies (`p(95)`, `p(99)`) meet SLOs; check gap between `med` and `p(99)` for bimodal stalls or lock contention. |
| **Throughput** | `http_reqs` (req/s), `iterations` (iter/s) | Achieved RPS matches target RPS (open model) or meets capacity requirement (closed model). |

### 5.2. Diagnostic Metrics (Root-Cause Analysis)

When a threshold fails or latency spikes, break down `http_req_duration` and correlate with server telemetry:

| k6 Timing Metric | Elevated Value Indicates | Where to Investigate Next |
| :--- | :--- | :--- |
| `http_req_blocked` | Client-side socket/DNS wait or exhausted ephemeral ports | Load generator CPU/ulimit, DNS caching, keep-alive settings |
| `http_req_connecting` / `http_req_tls_handshaking` | TCP backlog full, LB/firewall throttling, missing connection reuse | Server `somaxconn`/accept queue, TLS session resumption, keep-alive |
| `http_req_sending` | Large request bodies or client upload saturation | Payload size, client network bandwidth |
| `http_req_waiting` **(TTFB)** | **Server-side processing bottleneck** (most common) | App CPU/GC pauses, thread pool saturation, DB connection pool wait, slow SQL/locks, downstream API latency |
| `http_req_receiving` | Large response payloads or server egress saturation | Missing pagination/compression (`gzip`), network bandwidth |

**Server-Side Correlation Checklist:**
- **Compute & Runtime:** CPU utilization, heap memory trend (soak), GC pause duration, worker/HTTP thread pool active vs. max.
- **Database & Cache:** Connection pool active/pending/timeouts, slow query logs (`EXPLAIN ANALYZE`), row/table lock waits & deadlocks, cache hit ratio.
- **Traffic Protection:** Rate-limiter (`429`), bulkhead/load-shedding (`503`), circuit-breaker state transitions.

### 5.3. Verification Report Format

Conclude every k6 test analysis with a structured verdict:
1. **Verdict:** `PASS` | `FAIL` | `INCONCLUSIVE` (use `INCONCLUSIVE` if `dropped_iterations` is significant or test setup was flawed).
2. **Test Summary:** Scope (Stage 1), Objective (Stage 2), Workload Model & Target Load (Stage 3), Test Type (Stage 4).
3. **SLO & Metrics Table:** Target vs. Actual for `http_reqs`, `http_req_failed`, `checks`, `http_req_duration` (`p(50)`/`p(95)`/`p(99)`), `dropped_iterations`, and per-endpoint tags.
4. **Bottleneck & Root-Cause Diagnosis:** HTTP timing phase breakdown + correlated server telemetry.
5. **Recommended Next Action:** Concrete fix or follow-up test (e.g., tune pool size, add index, re-run smoke → average → stress).

---

## Agent Validation Checklist

Before delivering a k6 script or verification report:
- [ ] Scope (Isolated / Integration / E2E) and Objective (Limit Discovery vs. SLO Verification) are explicitly stated.
- [ ] Executor matches workload model (`arrival-rate` for open RPS tests; `vus` + `sleep()` for closed user flows).
- [ ] `summaryTrendStats` includes `p(99)` and requests are tagged by endpoint/step.
- [ ] Both `check()` (functional correctness) and `thresholds` (SLO or abort gates) are intentionally configured, with expected non-2xx statuses handled cleanly.
- [ ] Generator health (`dropped_iterations`) is verified before declaring `PASS` or `FAIL`.
