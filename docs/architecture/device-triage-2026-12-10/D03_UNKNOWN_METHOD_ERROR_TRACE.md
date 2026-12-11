# D03 — UNKNOWN METHOD ERROR TRACE

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 Task 4  
**Reproduced:** 2026-12-11 00:18 +07:00  
**APK:** `377945fb…9e59` · **HEAD:** `ea41dc3`

---

## 1. Input

```bash
content call --uri content://com.cortex.engine.systemcall --method engine.v1.does_not_exist
```

| Field | Value |
|---|---|
| Authority | `com.cortex.engine.systemcall` |
| Process | `com.cortex:engine` |
| Method string | `engine.v1.does_not_exist` |
| arg | `null` |
| extras | `null` |

## 2. Dispatch result

```text
Result: null
```

No `Cortex.SystemCall` log line was produced. Compare with the control call in the same session, which logged `resolve package_manager -> true`.

## 3. Source trace

| Step | Location | Behavior |
|---|---|---|
| Entry | `SystemCallProvider.call` | `method != METHOD_RESOLVE` → `super.call(method, arg, extras)` (line 31–32) |
| Default | `android.content.ContentProvider.call` | returns `null` when not overridden |
| Exception | none thrown | no try/catch involved |
| Caller | `content` CLI | prints `Result: null` |

There is no:
- error mapping,
- result-code bundle,
- log entry,
- exception.

## 4. Caller-visible result

| Consumer | Sees |
|---|---|
| `content call` CLI | `Result: null` |
| A Kotlin caller | `Bundle?` = null, indistinguishable from "provider returned nothing" |
| A Dart caller via Facade (future) | would have to interpret null; no typed distinction |

## 5. Prototype error semantics

| Evidence | Finding |
|---|---|
| F3 manifest | `SystemCallProvider` declared, exported, no method table |
| F2/F4 | No recovered `call()` dispatch for `SystemCallProvider` |
| OQ-08 | contract of `SystemCallProvider` **UNKNOWN** |
| AOSP | `ContentProvider.call()` default returns null for unhandled methods — platform behavior, not app-specific |

**Prototype-confirmed:** provider exists and is exported.
**Prototype-unknown:** whether the prototype returns null, a Bundle error, or throws for an unknown method.

**Consequence:** there is **no evidence** that a typed error code is required for parity. Adding one would be an invention.

## 6. Comparison with Cortex's own contract

`EngineContract` defines `RESULT_BAD_REQUEST = 3`, and `ProxyBridge` returns typed errors for attach paths. `SystemCallProvider` does this only for `resolve` (version mismatch, missing name, service not found). The unknown-method case is outside that pattern.

So Cortex is internally inconsistent, but **not provably divergent from the prototype**.

## 7. Classification

| Aspect | Status |
|---|---|
| Behavior | **CONFIRMED** — null returned, no log, no typed error |
| Defect vs prototype | **UNKNOWN** — prototype semantics unrecovered |
| Defect vs Cortex's own error contract | **CONFIRMED inconsistency** (resolve is typed, unknown is not) |
| Security impact | none observed |
| Data impact | none |

## 8. Why no fix is proposed as mandatory

The minimal, evidence-respecting fix would be to return `RESULT_BAD_REQUEST` for unknown methods on `SystemCallProvider` — consistent with the existing `RESULT_*` vocabulary and with `ProxyBridge`'s pattern. But:

1. It changes runtime source (prohibited this round).
2. It asserts a behavior the prototype does not evidence.
3. `RESULT_BAD_REQUEST` semantics for this surface are not specified in any approved ADR.

It is therefore listed as **Option B (needs approval)**, not as a confirmed regression.

## 9. Options (no decision made)

| Option | Behavior | Evidence basis | Risk |
|---|---|---|---|
| A | Keep null (AOSP default) | platform default | callers cannot distinguish unknown from empty |
| B | Return `RESULT_BAD_REQUEST` bundle | Cortex's own `RESULT_*` pattern | invents a parity claim if prototype differs |
| C | Return null but log at `W` level | diagnosability | still untyped for callers |

Option B requires an ADR confirming that engine-provider errors are typed; Option A requires documenting null as the contract.
