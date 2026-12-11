# Contract V2 — Compatibility Test Evidence

**Status:** STATIC EVIDENCE SUBMITTED — **NOT APPROVED** (directive 2026-12-10 21:46)  
**Static:** 22/22 PASS (static only)  
**Runtime:** NOT VERIFIED (no build/install)  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Review doc:** `docs/architecture/CONTRACT_V2_COMPATIBILITY.md` (submitted, not approved)  
**Test timestamp:** 2026-12-10 20:12–20:25 +07:00

## 1. Scope and limitation

No build, install, or runtime test was performed. This evidence proves the **protected V2 surface is unchanged** and that planned additions are additive on paper. It cannot prove Bundle/Binder behavior on device; that remains a post-authorization test.

## 2. Protected file fingerprints (baseline)

| File | SHA-256 |
|---|---|
| `engine/api/src/main/kotlin/com/cortex/engine/api/EngineContract.kt` | `2f8d37aee45b95f8ef7ab1fd4880e2c0b7c9ab40d891a87db34cd7ea9715a45f` |
| `engine/core/src/main/kotlin/com/cortex/engine/core/EngineBundles.kt` | `a61aaa1057347e085daa56c17a871c4b704a8d14b841ccdc7d26db2dc1a4d535` |
| `engine/core/src/main/kotlin/com/cortex/engine/core/ClientConfig.kt` | `7a7020813327238a6de393ad6d921d40916c4d694ae5fdbc6cc45922a725bede` |

`git diff ea41dc3 -- <these files>` = empty. No tracked source change.

## 3. Static compatibility checks — 22/22 PASS

Command: inline Python static checker (read-only), output saved at
`/var/minis/workspace/verify-evidence/contract-v2-static.txt`.

| # | Check | Result |
|---:|---|---|
| 1 | `VERSION == 2` | PASS |
| 2 | `METHOD_ATTACH = engine.v1.attach` | PASS |
| 3 | `METHOD_RESOLVE = engine.v1.resolve` | PASS |
| 4 | `METHOD_PING = engine.v1.ping` | PASS |
| 5 | `KEY_CONTRACT_VERSION` unchanged | PASS |
| 6 | `KEY_CLIENT_CONFIG` unchanged | PASS |
| 7 | `KEY_CLIENT_BINDER` unchanged | PASS |
| 8 | `KEY_SERVICE_NAME` unchanged | PASS |
| 9 | `KEY_SERVICE_BINDER` unchanged | PASS |
| 10 | `KEY_RESULT_CODE` unchanged | PASS |
| 11 | `RESULT_OK = 0` | PASS |
| 12 | `RESULT_VERSION_MISMATCH = 1` | PASS |
| 13 | `RESULT_SERVICE_NOT_FOUND = 2` | PASS |
| 14 | `RESULT_BAD_REQUEST = 3` | PASS |
| 15 | `RESULT_ATTACH_REJECTED = 4` | PASS |
| 16 | `RESULT_NATIVE_UNAVAILABLE = 5` | PASS |
| 17 | `RESULT_HOOKS_UNAVAILABLE = 6` | PASS |
| 18 | `RESULT_INSTRUMENTATION_UNAVAILABLE = 7` | PASS |
| 19 | `ClientConfig` constructor field order | PASS (12 fields; exact) |
| 20 | `writeToParcel` order matches constructor | PASS (12 fields; exact) |
| 21 | `ClientConfig.isValid` version check | PASS |
| 22 | `EngineBundles` writes version + exact equality | PASS |

**Static verdict: PASS.** Existing V2 surface is frozen as inspected.

## 4. `tools/audit.py` result (policy blocker — resolved)

Initial `python3 tools/audit.py` → exit 1, 14 "mentions the reference project name" problems in evidence/parity docs.  
Architect decision: scoped allowlist for `docs/reference/` + `docs/architecture/` documentation only, never product code/config. `tools/audit.py` was edited with that scoped exception (no documentation excluded).  
Re-run: `python3 tools/audit.py` → **audit: clean, exit 0**. This is a documentation-policy check, not a runtime compatibility test.

## 5. Compatibility matrix result

| Surface | Static result |
|---|---|
| `ClientConfig` parcel | Unchanged, 12 fields, order exact |
| Existing methods | Unchanged |
| Existing keys | Unchanged |
| Existing result codes | Unchanged |
| EngineBundles version check | Unchanged |
| Planned additions | Additive method/key names only (paper review) |

## 6. Runtime tests still required (not run)

1. Bundle round-trip on device for status/list/logs.
2. New Host + old server → typed `PROVIDER_UNAVAILABLE`.
3. Unknown method → `BAD_REQUEST`.
4. Malformed JSON → `INTERNAL`.
5. Deadline → `DEADLINE_EXCEEDED`, UI responsive.
6. Device status `process=com.cortex:engine`; `PingBinder` = stub.

## 7. Verdict

**Static compatibility: PASS.** **Runtime compatibility: NOT VERIFIED.** Final approval must wait for runtime evidence after build authorization.
