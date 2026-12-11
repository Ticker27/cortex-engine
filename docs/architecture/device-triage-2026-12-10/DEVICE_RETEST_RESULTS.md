# DEVICE RETEST RESULTS

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 Task 5  
**Retested:** 2026-12-11 00:17–00:22 +07:00  
**APK:** `377945fb3172efa50860234574ee974be39db925d352b83942cf6981a1579e59`  
**HEAD:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Device:** Redmi 25062RN2DA / Android 16 / SDK 36 / arm64-v8a

---

## 1. Retests performed

| Test | Procedure | Result | Evidence |
|---|---|---|---|
| R1 background launch | HOME → broadcast `op launch` | **BAL_BLOCK** (`result code=102`, `isPendingIntent=false`), then allowed on retry with visible window | `t20-D01-background.txt` |
| R2 foreground launch | MainActivity visible → broadcast `op launch` | **PASS** — guest Activity instantiated, Context swapped | `t16-foreground-launch.txt` |
| R3 ping on engine provider | `content call … engine.v1.ping` | **FAIL** — `Result: null` | `t21-D02-D03-ping-unknown.txt` |
| R4 unknown method | `content call … engine.v1.does_not_exist` | **FAIL (untyped)** — `Result: null` | same |
| R5 resolve control | `… engine.v1.resolve` + version + service | **PASS** — `result_code=0` + binder | same |
| R6 import guest | `op import` | **PASS** — staged 2,358,857 B | `t20` |
| R7 guest IO | inspect translated path | **PASS** — `hello.txt` 12 B at translated path | `t17-guest-io.txt` |
| R8 native hooks | logcat after attach | **PASS** — `installHooks: complete (6/6)` | `t10-launch.txt` |
| R9 F-01 regression | crash buffer | **PASS** — no SIGSYS | `t17`, `t18` |

---

## 2. Coverage items previously NOT RUN — status after review

| Item | Entry point available? | Expected behavior evidenced? | Environment ready? | Status |
|---|---|---|---|---|
| **Dart MethodChannel** | Yes (`cortex/engine` channel) | **No** — prototype channel name/payloads are OQ-01 UNKNOWN | Partially (no UI automation; Dart not driven) | **UNKNOWN** |
| **Deny-rule matrix** | **No** — rules only via Kotlin `IIoPolicy`/JNI; no external command surface | Partially (`deny` semantics in `io_policy.cpp`) | Not reachable without a debug entry point | **BLOCKED** |
| **Permission dialog** | No request call path found in Cortex | **No** — prototype request/check UNKNOWN | Would require UI interaction + a request site | **NOT RUN** |
| **Remove flow** | **No** — `TestReceiver` ops are `status/import/launch/probe` only (`TestReceiver.kt:38–59`); no remove op | `PackageRepository.remove` exists but has no caller (`PackageRepository.kt:62`) | Not reachable | **BLOCKED** |

### Why these were not forced

- **Dart MethodChannel:** driving it would test Cortex's own channel, not prototype parity, because the prototype channel is unrecovered. `UiAutomator`/Flutter driver is not part of the allowed tooling here.
- **Deny-rule matrix:** adding a rule requires calling `Engine.io.addRule` inside a process. There is no CLI/test hook for it, and adding one is a source change (prohibited).
- **Permission dialog:** no request site exists in Cortex; forcing a dialog would test Android, not the engine.
- **Remove flow:** no operational entry point; adding one is a source change.

---

## 3. Dependencies required to unblock

| Blocked item | Dependency |
|---|---|
| Deny-rule matrix | A read-only debug entry point (e.g. TestReceiver `io_rule` op) **or** an instrumented test process — requires source change + approval |
| Remove flow | An operational entry point (TestReceiver `remove` op) + approved data-risk assessment (deletion) |
| Dart MethodChannel | Prototype channel recovery (OQ-01) + Flutter driver harness |
| Permission dialog | Evidence of a prototype permission request site + UI automation |

None of these is a test-environment defect; they are missing product/test surfaces.

---

## 4. Regression check after retests

| Check | Result |
|---|---|
| New tombstone / SIGSYS | none |
| New ANR | none |
| Process stability | main + `:engine` + `:p0` alive |
| App data cleared by test | no |
| Uninstall performed | no |

---

## 5. Summary counts (this retest round)

| Status | Count |
|---|---:|
| PASS | 5 (R2, R5, R6, R7, R8) |
| FAIL | 3 (R1 background, R3 ping, R4 unknown) |
| BLOCKED | 2 (deny-rule matrix, remove flow) |
| UNKNOWN | 1 (Dart MethodChannel) |
| NOT RUN | 1 (permission dialog) |
