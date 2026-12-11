# Phase 1A — UNKNOWN / Open Questions

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Rule:** UNKNOWN is not implemented by invention. Each item needs evidence or an Architect decision.

## 1. Phase 1A-specific unknowns

| ID | Unknown | Why it matters | Needed evidence/decision |
|---|---|---|---|
| P1A-U01 | Is ADR-006 accepted as written? | gates branch | Architect signature |
| P1A-U02 | Does `ContentResolver.call` runtime behavior match static assumptions? | typed status may fail on device | runtime provider tests |
| P1A-U03 | What is the correct application deadline behavior if the provider hangs? | UI responsiveness | test with delayed provider |
| P1A-U04 | Does `:engine` remain alive when UI calls? | process-boundary proof | device process/log evidence |
| P1A-U05 | What exact status fields are required by the UI? | contract scope | UI/Host agreement |
| P1A-U06 | Can `MainActivity` be rewired without changing Dart method names? | compatibility | static/runtime test |
| P1A-U07 | Is `PingBinder` visible to hosts as a service? | honesty requirement | status payload + UI output |
| P1A-U08 | Does server-unavailable need a retry policy? | error semantics | Architect decision |
| P1A-U09 | Is the integration inventory complete? | branch gate | review/acceptance |
| P1A-U10 | Are there unauthorized runtime changes not present in `git diff`? | source integrity | commit/tree audit |

## 2. Prototype unknowns carried from evidence

| ID | Unknown | Status |
|---|---|---|
| OQ-01 | Prototype MethodChannel names/payloads | UNKNOWN |
| OQ-02 | 13 Native/flagger method semantics | UNKNOWN (12), PROBABLE (1) |
| OQ-03 | 44 `.init_array` constructors | UNKNOWN |
| OQ-04 | RWX/dynamic JNI stub purpose | UNKNOWN |
| OQ-05 | Full attributes of 51 components | UNKNOWN |
| OQ-06 | Slot allocation/generation/release | UNKNOWN |
| OQ-07 | Guest storage/install paths | UNKNOWN |
| OQ-08 | `SystemCallProvider` contract beyond name | UNKNOWN |
| OQ-09 | Daemon/VPN behavior | UNKNOWN |
| OQ-10 | `/proc/self/maps` reader + native inspection | PROBABLE at most |
| OQ-11 | Endpoint semantics | UNKNOWN |
| OQ-12 | `flagger` invocation path | UNKNOWN |

## 3. Parity gaps

PG-01 InternalWebBrowser · PG-02 FileProvider · PG-03 native semantics · PG-04 MethodChannel · PG-05 slot generation · PG-06 storage mapping · PG-07 managers · PG-08 daemon/VPN · PG-09 dynamic mechanisms · PG-10 Firebase/GMS.

## 4. Rule

None of these may be converted to IMPLEMENTED without source and test evidence. Later phases own the prototype unknowns; Phase 1A owns only P1A-U01…U10.
