# D01 — BAL_BLOCK ROOT CAUSE

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 Task 2  
**Reproduced:** 2026-12-11 00:17–00:20 +07:00  
**Device:** Redmi 25062RN2DA / Android 16 / SDK 36  
**APK:** `377945fb3172efa50860234574ee974be39db925d352b83942cf6981a1579e59`  
**HEAD:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`

---

## 1. Reproduction

| Phase | Procedure | Result |
|---|---|---|
| A | Launch `MainActivity`, import guest, press HOME, broadcast `op launch --ei slot 0` | **BAL_BLOCK on first START** |
| B | Bring `MainActivity` to foreground, repeat broadcast | **START allowed** |
| C | Check guest activity creation | Foreground: created. Background first attempt: blocked, then allowed once a visible window existed |
| D | Check ActivityRecord state | Blocked attempt: `app=null`; allowed attempt: `app=ProcessRecord{…:p0}` |
| E | Check caller result | `Cortex.Test: launch ok=true` in both cases |

---

## 2. Framework log (verbatim, truncated to key fields)

```text
E ActivityTaskManager: Background activity launch blocked! goo.gle/android-bal
  [callingPackage: com.cortex;
   callingPackageTargetSdk: 35;
   callingUid: 10354;
   callingPid: 31587;
   appSwitchState: 2;
   callingUidHasVisibleActivity: false;
   callingUidHasVisibleNotPinnedActivity: false;
   callingUidHasNonAppVisibleWindow: false;
   callingUidProcState: FOREGROUND_SERVICE;
   intent: Intent { flg=0x14000000 xflg=0x4 cmp=com.cortex/.engine.stub.ProxyActivity$P0 (has extras) };
   inVisibleTask: false;
   balAllowedByPiCreator: BSP.ALLOW_BAL;
   resultIfPiCreatorAllowsBal: BAL_BLOCK;
   isPendingIntent: false;
   autoOptInReason: notPendingIntent;
   realCallingPackage: com.cortex;
   realCallerApp: ProcessRecord{… 31587:com.cortex/u0a354};
   realInVisibleTask: false;
   balRequireOptInByPendingIntentCreator: true]

I ActivityTaskManager: START u0 {cmp=com.cortex/.engine.stub.ProxyActivity$P0 (has extras)}
  with LAUNCH_MULTIPLE from uid 10354 from pid 31587 callingPackage com.cortex
  (BAL_BLOCK) result code=102

I ActivityTaskManager: START u0 {same intent}
  (sr=13125202) (BAL_ALLOW_VISIBLE_WINDOW) result code=0
```

Evidence file: `device-test-2026-12-10/t20-D01-background.txt`

### Key captured fields

| Field | Value | Meaning |
|---|---|---|
| `callingUidProcState` | `FOREGROUND_SERVICE` | app has a running FGS but **no visible activity** |
| `callingUidHasVisibleActivity` | `false` | no visible window ⇒ no BAL exemption |
| `isPendingIntent` | `false` | launch is a direct `startActivity`, not a PendingIntent send |
| `autoOptInReason` | `notPendingIntent` | system will not auto-opt-in |
| `balRequireOptInByPendingIntentCreator` | `true` | Android 14+ requires PendingIntent path |
| `(BAL_BLOCK) result code=102` | start cancelled | framework refused the launch |
| Later `BAL_ALLOW_VISIBLE_WINDOW result code=0` | allowed | a visible window appeared, exemption applied |

---

## 3. Where does BAL_BLOCK occur?

**Android framework — `ActivityTaskManager` (`system_server`).**

- Not in `GuestLauncher`, `ProxyBridge`, `ClientBootstrap`, or native code.
- `startActivity()` is called by `GuestLauncher.launch` (`GuestLauncher.kt:152–154`) and returns normally; the cancellation happens asynchronously in the system server and is reported only through the return code of the Binder transaction (not surfaced to `Context.startActivity`).
- Evidence: the log line is emitted by `ActivityTaskManager` (pid 2708 = system_server), not by any `com.cortex` process.

## 4. What the caller receives

| Layer | Received value |
|---|---|
| `Context.startActivity()` | **returns normally, no exception** |
| `GuestLauncher.launch` | `LaunchResult(true)` — `GuestLauncher.kt:153–154` |
| `Cortex.Test` (broadcast handler) | `launch ok=true slot=0 err=null` |
| ActivityRecord | blocked attempt: `app=null`; no `Cortex.Instr` line, no guest Activity created |

### Why `launch ok=true` despite no activity

`GuestLauncher` sets success purely from "no exception thrown":

```kotlin
return try {
    context.startActivity(intent)
    LaunchResult(true)          // <- unconditional
} catch (t: Throwable) {
    LaunchResult(false, t.message)
}
```

`startActivity` does not throw when BAL blocks the launch; the cancellation is silent from the caller's perspective. There is no verification that an Activity instance was created, no callback, and no session/instance handle.

**Classification: CONFIRMED — false success is a Cortex reporting defect, independent of the framework block.**

## 5. Prototype evidence for background launch

| Evidence | Finding |
|---|---|
| F3 decoded manifest | `com.snake.helper.ProxyActivity$P0` → `android:exported="true"`, `android:process=":p0"` |
| F3 component list | 4 × `ProxyPendingActivity$P0..P3` exist — a **PendingIntent-oriented** activity family |
| F3 component list | 4 × `ProxyContentProvider$P0..P3` (`exported=true`) and `SystemCallProvider` (`exported=true`) |
| Android BAL rules | A launch sent as a **PendingIntent** carries the creator's BAL opt-in; a direct `startActivity` from a background app is blocked unless a visible window/FGS exemption applies (`isPendingIntent=false` in our log) |

**Interpretation (INFERENCE, not FACT):** the existence of `ProxyPendingActivity` is consistent with the prototype launching activities through PendingIntent or an exported proxy, which is the standard way to satisfy BAL. The exact mechanism is **not recovered** and must not be implemented from the name alone.

**Prototype-confirmed:** exported attributes and the Pending-activity family exist.
**Prototype-unknown:** whether the prototype uses PendingIntent for slot launch, and what its launch-result contract is.

## 6. Expected behavior of this call point

| Aspect | Expected (proposed, needs Architect decision) |
|---|---|
| Launch from foreground | must succeed and report success only after an Activity instance exists |
| Launch from background without BAL eligibility | must **not** report success; return a typed failure such as `LAUNCH_BLOCKED_BACKGROUND` |
| BAL compliance | must not bypass restrictions; use a PendingIntent path only if prototype evidence supports it |
| Result semantics | success = Activity created (observable via instrumentation hook), not "no exception" |

## 7. Failure taxonomy

| ID | Cause | Owner |
|---|---|---|
| D-01a | Framework BAL block (environment/platform) | Android — not a Cortex defect |
| D-01b | Cortex reports success without verifying Activity creation | **Cortex defect** |
| D-01c | No BAL-eligible launch path exists in Cortex (prototype has `ProxyPendingActivity`) | **Parity gap, UNKNOWN mechanism** |

## 8. What was NOT done

- No attempt to bypass BAL (no `SYSTEM_ALERT_WINDOW`, no PendingIntent injection, no foreground-service type change).
- No source change.
- No claim that prototype behavior is known beyond the manifest facts.
