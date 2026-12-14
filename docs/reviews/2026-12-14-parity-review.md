# Parity review — Cortex Engine vs the reference engine

Date: 2026-12-14
Scope: 3,202 lines of Kotlin/C++ (engine api/core/stub/native), host bridge, CI.
Method: static read of the tree at `97078d8` + comparison against the reference
engine's mechanisms recovered from the reference APK (static analysis only). No device run was performed for this review.

CI at the time of review: audit ✅, engine AAR ✅, Flutter host APK ✅ — the tree
builds; the failures below are runtime-semantic, not compiler errors.

---

## 1. Verdict

The **plumbing is correct**: slot processes wake through a provider before
`Application.onCreate`, `ClientConfig` is versioned, instrumentation is swapped,
native IO rules redirect `open/openat`, and B3/B4/B5 probes are verified on device.

A **real third-party app cannot run yet**. The missing pieces are exactly the ones
the reference engine implements in its client/server/PMS facades (bindApplication, PMS facade,
activity-info rewriting, intent proxying). Today the engine can host a probe
activity; it cannot host an app that touches `PackageManager`, starts a second
activity, or inflates its own resources.

**Failure chain for a real APK (e.g. a Miniclip title), in order:**

1. `EngineInstrumentation.newActivity` returns the guest `Activity`, but
   `Activity.attach()` has already bound the **stub** `ActivityInfo`
   (`com.cortex` / `ProxyActivity$P0`) and the host `mBase`.
2. `GuestContext.wrap` cleared `mTheme`, but `ContextThemeWrapper.mResources`
   still pointed at the **host** resource table → first guest `setContentView`
   throws `Resources$NotFoundException`. *(fixed in this branch)*
3. `getPackageManager().getPackageInfo(getPackageName())` reaches the **host**
   PMS → `NameNotFoundException` (guest is not installed).
4. Guest `Application.onCreate` never runs (no `handleBindApplication` hook), so
   SDK/Firebase/analytics init is skipped and `getApplication()` returns the host.
5. A second `startActivity` from guest code targets a component that is not
   declared in the host manifest → `ActivityNotFoundException`.

---

## 2. Mechanism parity matrix

Legend: ✅ present · ⚠ present but incomplete · ❌ missing.

| Mechanism (reference) | Reference implementation | Cortex | State |
|---|---|---|---|
| Multi-slot process pool | `:p0..:p3` + 16 stub components | manifest + `SlotAllocatorImpl` | ⚠ allocator not used by launch |
| Provider-based bootstrap | `ProxyContentProvider` + reference bootstrap method | `ProxyContentProvider` + `engine.v1.attach` | ✅ |
| Binder bus / service locator | `SystemCallProvider` `call("VM")` → reference binder key | `SystemCallProvider` `engine.v1.resolve` | ✅ (safer: not exported) |
| Server managers | reference server + reference PMS facade (26 PMS methods) | `EngineServer` → `PingBinder` per name | ❌ stub only |
| bindApplication / guest `Application` | `jv0.O2`, `LoadedApk` injection | — | ❌ |
| Activity instance swap | `Instrumentation` + `ActivityClientRecord` patch | `ActivityThreadPatcher` + `EngineInstrumentation` | ⚠ instance only |
| ActivityInfo / Intent rewrite | `ActivityInfo` + `r.intent` patched before launch | — | ❌ |
| Guest `startActivity` proxy | ATMS/`Instrumentation.execStartActivity` rewrite | — | ❌ |
| Path redirection | reference path table + native `awl/aior` | `IoPolicyImpl` + inline hooks | ⚠ open/openat only |
| Guest resources | `AssetManager` per package | `GuestContext` (mBase/mResources) | ⚠ mResources fixed now |
| PMS facade for guest | reference PMS facade | — | ❌ |
| Service/Job/Broadcast hosting | `ProxyService`/`ProxyJobService` dispatch | `ProxyBridge.onBindService` returns null | ❌ |
| Pending-intent forwarding | `ProxyPendingActivity` → `startActivity(target)` | `ProxyPendingActivity.onCreate` → `finish()` | ❌ |
| Guest package install | `AppInstaller`/`PackageRepository` | same | ✅ |
| Shell storage tree | `root/data/...` | `RootLayout` | ✅ |
| Daemon + alarm re-arm | `DaemonService` 1.0–1.5 s | `DaemonService` alarm | ✅ |

---

## 3. Defects found (ordered by impact)

### P0 — blocks any real application

| # | Where | Problem | Fix |
|---|---|---|---|
| 1 | `EngineServer.kt` | Every service name resolves to a `PingBinder`; no `PackageManager`/`ActivityManager`/`AccountManager` transaction is implemented | Implement the PMS subset first (see §4) |
| 2 | `EngineInstrumentation.kt` | Guest instance only; `ActivityInfo`, `Activity.mComponent`, `mTitle`, theme and `r.intent` stay stub | Patch `ActivityClientRecord` before `performLaunchActivity` (or rewrite in `newActivity` + set fields) |
| 3 | `EngineInstrumentation.kt` | No `execStartActivity` override → guest `startActivity` cannot be redirected | Override and rewrite guest component → `ProxyActivity$P{n}` + extras |
| 4 | `activity/` | No `handleBindApplication` / `LoadedApk` injection; guest `Application` never created | Hook `ActivityThread.handleBindApplication`, build `LoadedApk` for the guest APK, call `makeApplication` |
| 5 | `GuestContext.kt` | `mResources` not cleared → host resources win | **fixed in this branch** |
| 6 | `GuestContext.kt` | `getApplicationInfo()` had `sourceDir = dataDir`, no `nativeLibraryDir` | **fixed in this branch** |
| 7 | `GuestContextWrapper` | `getPackageManager()` not overridden → host PMS returns `NameNotFound` for the guest | Delegate to engine PMS facade (needs #1) |

### P1 — correctness / consistency

| # | Where | Problem | Fix |
|---|---|---|---|
| 8 | `ClientBootstrap.attach` | Re-attach to the same slot was ignored and old IO rules survived a slot reuse | **fixed in this branch** (clear + track package) |
| 9 | `jni_bridge.cpp` | `ok \|= installOne(...)` reported success when only `mkdirat` installed; `open64` reused `orig_open` | **fixed in this branch** (per-symbol log, require open/openat) |
| 10 | `jni_bridge.cpp` | Hooks cover only `open/openat/faccessat/mkdirat/statx`; `stat/lstat/fstatat/access/readlink/rename/unlink/rmdir` pass through | Add `stat`, `lstat`, `fstatat`, `access`, `readlink` (reference redirects the same set) |
| 11 | `SlotAllocatorImpl` | `acquire()`/`release()` are never called; `MainActivity.launch` uses the caller-supplied slot | Acquire in the launch bridge, release on `onDestroy`/process death |
| 12 | `GuestLauncher.launch` | Uses `activities.first()`; may pick a splash/alias instead of the launcher entry | Resolve `ACTION_MAIN`/`CATEGORY_LAUNCHER` from the archive `PackageInfo` |
| 13 | `ProxyBridge` | `onBindService` returns null; `onStartJob` false → guest services/jobs dead | Implement bind/start dispatch through `ClientBinder` |
| 14 | `ProxyPendingActivity` | Finishes instead of forwarding the pending intent (reference pending-intent record) | Read target intent + `startActivity` |
| 15 | `ProxyBroadcastReceiver` | Logs and finishes; no guest dispatch | Route through `ClientBinder` |

### P2 — cosmetic / future

| # | Where | Problem |
|---|---|---|
| 16 | `EngineContract` | `VERSION = 2` while every key is `engine.v1.*` |
| 17 | `ProxyBridge.handleAttach` | Returns `ClientBinder` but the server never stores it (no liveness/ownership check) |
| 18 | `MainActivity.statusPayload` | `busy` is always 0 because the allocator is unused (#11) |
| 19 | IO rules | `UID_ANY` works only because each slot is a separate process; document that isolation depends on process-per-slot |

---

## 4. Suggested order of work (small, verifiable steps)

**Step A — finish B2 (activity identity).**
1. In `EngineInstrumentation.newActivity`, also rewrite the intent component to the
   stub before returning, and set `activity.intent`.
2. Override `execStartActivity`: if `intent.component.packageName == guestPackage`,
   map it to `ProxyActivity$P{slot}` and move the original component into
   `EXTRA_GUEST_CLASS`; otherwise pass through.
3. Acceptance: a two-activity guest opens the second screen.

**Step B — guest resources and info.** (this branch)
Acceptance: guest inflates its own layout, `getApplicationInfo().sourceDir`
points at the guest APK, `getFilesDir()` resolves under `root/`.

**Step C — guest `Application`.**
Hook `ActivityThread.handleBindApplication(ActivityThread, AppBindData)`; replace
`data.info` with a guest `LoadedApk`; call `makeApplication` **before** the
activity launches. Acceptance: `Application.onCreate` log line from the guest.

**Step D — PackageManager facade (B5b).**
Implement `package_manager` in `EngineServer` with the six calls every app needs
first: `getPackageInfo`, `getApplicationInfo`, `getInstalledPackages`,
`resolveActivity`, `queryIntentActivities`, `getLaunchIntentForPackage`.
Acceptance: guest reads its own version/label and resolves its own activities.

**Step E — services/jobs/broadcast, pending intents, slot lifecycle.**

**Step F — VPN/daemon hardening (B6).**

---

## 5. What this branch changes

| file | change |
|---|---|
| `GuestContext.kt` | clear `mResources`; accept and use the guest lib dir; correct `ApplicationInfo` (sourceDir/publicSourceDir/nativeLibraryDir) |
| `EngineInstrumentation.kt` | pass the guest lib dir into `GuestContext.wrap` |
| `ClientBootstrap.kt` | allow re-attach to a different package; clear stale IO rules on slot reuse; track the attached package |
| `jni_bridge.cpp` | per-symbol hook result, separate `orig_open64`, return success only when `open`/`openat` is installed |
| `EngineInstrumentation.kt` | **Step A**: `execStartActivity` rewrites guest components to this slot's stub and carries the original class in the same extras |
| `GuestApplications.kt` (new) | **Step C (lite)**: builds the guest `Application`, calls `attach`/`attachBaseContext` + `onCreate`, and installs it into the launching Activity via `mApplication` |
| `GuestContext.kt` | `contextForApplication()` so the guest Application sees guest resources/package/dirs |

Still open on purpose: activity-info rewriting inside `ActivityClientRecord`
(P0-2), the PMS facade (P0-1/P0-7), the service/job/receiver dispatch (P1-13..15).
Those need the next phase and a device run; the acceptance tests above define
when they are done.

---

## 6. How to verify on device (short)

```bash
# 1. build + install host
gradle -p host/android assembleDebug && adb install -r host/android/app/build/outputs/apk/debug/*.apk

# 2. install a small two-activity guest, launch it from the UI, then:
adb logcat -s Cortex.AT Cortex.Instr Cortex.GuestContext Cortex.ClassLoader Cortex.EngineServer

# 3. expected after Step A/B:
#    Cortex.GuestContext: base swapped: <pkg>
#    Cortex.Instr: guest activity instantiated: <pkg>.<Activity>
#    no Resources$NotFoundException, no ActivityNotFoundException
```
