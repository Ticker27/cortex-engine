# D02 — ENGINE PING DISPATCH TRACE

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 Task 3  
**Reproduced:** 2026-12-11 00:18 +07:00  
**APK:** `377945fb…9e59` · **HEAD:** `ea41dc3`

---

## 1. Device result

```text
$ content call --uri content://com.cortex.engine.systemcall --method engine.v1.ping
Result: null

$ content call --uri content://com.cortex.engine.systemcall --method engine.v1.resolve \
    --extra engine.contract.version:i:2 --extra engine.v1.service_name:s:package_manager
Result: Bundle[{engine.v1.service_binder=BinderProxy@f877ee, engine.v1.result_code=0,
                engine.contract.version=2, engine.v1.service_name=package_manager}]
```

Server log after both calls:

```text
D Cortex.SystemCall: resolve package_manager -> true
(no line for ping)
```

Evidence: `device-test-2026-12-10/t21-D02-D03-ping-unknown.txt`

---

## 2. Source trace (read-only)

### 2.1 Provider resolution

`com.cortex/.engine.systemcall` → `SystemCallProvider` (stub manifest), running in `:engine`.

### 2.2 Method dispatch

`engine/stub/src/main/kotlin/com/cortex/engine/stub/SystemCallProvider.kt:30–33`

```kotlin
override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
    if (method != EngineContract.METHOD_RESOLVE) {
        return super.call(method, arg, extras)     // <- ping goes here
    }
    ...
}
```

`ContentProvider.call()` default implementation returns **null**. There is no other branch.

### 2.3 Handler registration

`ProxyBridge.onProviderCall` **does** implement ping:

`engine/core/src/main/kotlin/com/cortex/engine/core/ProxyBridge.kt:70–79`

```kotlin
fun onProviderCall(providerSlotId: Int, method: String, arg: String?, extras: Bundle?): Bundle? =
    when (method) {
        EngineContract.METHOD_ATTACH -> handleAttach(providerSlotId, extras)
        EngineContract.METHOD_PING -> EngineBundles.bundleOf(
            EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_OK,
            "process" to Engine.processName,
            "role" to Engine.role.name,
        )
        else -> null
    }
```

### 2.4 Which provider calls ProxyBridge

`engine/stub/src/main/kotlin/com/cortex/engine/stub/ProxyContentProvider.kt:24–25`

```kotlin
override fun call(method: String, arg: String?, extras: Bundle?): Bundle? =
    ProxyBridge.onProviderCall(slotId, method, arg, extras) ?: super.call(method, arg, extras)
```

**Conclusion:** `METHOD_PING` is implemented on the **slot provider** (`com.cortex.proxy_provider_<n>`, process `:pN`), **not** on the engine provider (`com.cortex.engine.systemcall`, process `:engine`).

### 2.5 Actual engine invocation and return construction

| Intended (ProxyBridge) | Actual (SystemCallProvider) |
|---|---|
| builds Bundle with `RESULT_OK`, `process`, `role` | never invoked |
| returns to caller | `super.call` → `null` |

### 2.6 Error handling

None — no typed error, no log line, no fallback.

---

## 3. Root cause statement

**The method name is implemented, but on a different provider than the one the test called.**

- `EngineContract.METHOD_PING` is a wire constant with no statement of which authority handles it.
- `SystemCallProvider` handles only `METHOD_RESOLVE`.
- Therefore `engine.v1.ping` against `…engine.systemcall` returns `null` **by design of the current dispatch**, not because the handler is missing from the codebase.

**Classification: contract ambiguity + dispatch gap. Not a crash. Not a data defect.**

---

## 4. Prototype evidence

| Evidence | Content |
|---|---|
| F3 decoded manifest | `com.snake.helper.SystemCallProvider` `exported=true`, `authorities="com.snake.helper.SystemCallProvider"` |
| F3 | `ProxyContentProvider$P0..P3` `exported=true` |
| OQ-08 | "Whether SystemCallProvider exposes binder resolution, service management, or another contract — UNKNOWN" |
| F8 / F2 | No recovered method table for `SystemCallProvider.call` |

**Prototype-confirmed:** both providers exist and are exported.
**Prototype-unknown:** whether the engine-level provider answers a ping; whether a ping method exists at all in the prototype.

Therefore:
- Cortex's `METHOD_PING` is **our own addition** (its presence in `EngineContract` does not make it a prototype parity requirement).
- Whether `engine.v1.ping` must be answered by `SystemCallProvider` is an **Architect decision**, not something to infer.

---

## 5. Expected vs actual

| Aspect | Expected (prototype) | Actual (Cortex) |
|---|---|---|
| Engine provider ping | **UNKNOWN** — no evidence | `null` |
| Slot provider ping | **UNKNOWN** | returns Bundle (`RESULT_OK`, process, role) |
| Unknown method on provider | **UNKNOWN** | `null` (AOSP default) |
| Typed error | not evidenced | absent |

## 6. Why this is not fixed here

Adding a `METHOD_PING` branch to `SystemCallProvider` would be a runtime-source change and would also **invent** a contract the prototype does not confirm. Prohibited by this directive.

## 7. Options for the Architect (no decision made)

| Option | Effect | Requires |
|---|---|---|
| A | Document that ping is slot-provider-only; test via `proxy_provider_0` | contract doc update |
| B | Add ping to `SystemCallProvider` as an additive V2 method | runtime change + ADR-006 approval |
| C | Remove `METHOD_PING` from the engine-level surface if unused | breaking change → V3 |

**Verification of A is possible today** (read-only test against the slot provider) but the slot provider requires a live `:pN` process; not performed in this round because the slot activity launch path is BAL-limited.
