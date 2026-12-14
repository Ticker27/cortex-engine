# Cortex Engine — status and path to a working sandbox

This is the single status document. Recent history looked like a loop: compile
fixes, an audit rule, a hidden-API detour — none of which said whether a real
guest app can run. The engine still has no runtime test loop, so every device
test is manual and only visible in logcat. That changes here.

## 1. What the project is

```
host APK (Flutter UI)
 ├─ :engine   EngineServer   — service bus, package repository, slot allocator
 └─ :p0..:p3  slot processes — one guest app per process, client bootstrapped
```

A guest app is parsed by `AppInstaller`, extracted under
`/data/user/0/<host>/root/...`, and launched through a stub component
(`ProxyActivity$P<n>`) whose `Instrumentation` is replaced so the guest class is
instantiated with the guest class loader and resources.

## 2. What works today

| Area | State | Evidence |
|---|---|---|
| Process roles (`:engine`, `:pN`, main) | done | `Engine.roleOf`, B1 probe |
| Binder bus + versioned attach | done | `SystemCallProvider`, `ProxyBridge`, `EngineBundles` |
| Slot allocator / package repository | partially wired | launch passes a slot; allocator is never acquired |
| Guest install + class loader | done | `AppInstaller`, `GuestClassLoaders` |
| Guest resources + Application | new, unverified | `GuestContext.mResources`, `GuestApplications` |
| IO redirection (open/openat/faccessat/mkdirat/statx) | done | `io_policy.cpp`, B5 log |
| Instrumentation swap | done | B3/B4 device runs |
| Launch record rewrite | new, unverified | `LaunchRecordPatch` |
| Guest `startActivity` -> slot | new, unverified | `EngineInstrumentation` @JvmName proxy |
| Hidden-API exemption | new, unverified | `HiddenApi.unseal()` |
| PMS / AMS facades | missing | `EngineServer` registers `PingBinder` only |
| Guest services / jobs / receivers | missing | `ProxyBridge.onBindService` returns null |
| LoadedApk for guest | missing | no `handleBindApplication` hook |
| VPN / daemon / multi-user | missing | B6 |

## 3. Why it looked like a loop

1. No runtime signal: each change ended at "CI green"; whether a guest moved
   forward was only visible in a manual logcat.
2. The consistency audit forbids naming the reference project, so a review
   document failed the build before any code ran.
3. `Instrumentation.execStartActivity` is `@hide`. The first override failed to
   compile, was reverted, then re-landed with `@JvmName` plus a runtime
   exemption.

## 4. New verification loop

Every process mirrors its log to an **external** file, readable without
root/run-as and surviving process death:

```
/sdcard/Android/data/<host>/files/logs/engine.log
```

Lines carry the process: `13:02:11.221 I/:p0/Cortex.AT: instrumentation replaced`.

Key lines for the next device run:

```
Cortex.HiddenApi  hidden API exemptions installed   (or: unseal failed)
Cortex.AT         instrumentation replaced
Cortex.Launch     launch-record hook installed
Cortex.Instr      guest activity instantiated: <class>
Cortex.Instr      startActivity -> slot 0: <guest class>
```

## 5. Milestones

| # | Milestone | Acceptance test |
|---|---|---|
| M0 | Baseline | host + sample guest install; probe shows guest text |
| M1 | Guest Application | guest `Application.onCreate` runs; `getApplication()` returns it |
| M2 | Activity identity | `getComponentName()` == guest package/class; guest theme |
| M3 | Second activity | guest `startActivity` opens another guest screen, back stack works |
| M4 | PackageManager facade | `getPackageInfo(guestPkg)` resolves; version/label correct |
| M5 | Services / receivers | guest `startService`, bind, registered receivers work |
| M6 | LoadedApk + jobs + VPN | app reading `getApplicationInfo().sourceDir` + scheduling a job survives |

The branch `review/parity-2026-12-14` lands M1, M2 and the startActivity half of
M3. They compile, but are not device-verified; the lines above are the check.

## 6. Next code, in order

1. **Verify M2 on device** (no new code): install, launch guest, read
   `engine.log`. No `Cortex.Launch` line means the message shape differs on that
   API version; log the class name and adapt `LaunchRecordPatch`.
2. **M4**: PackageManager facade. Decide between an `IPackageManager` stub
   (AOSP) or a `PackageManager` subclass generated from the SDK abstract methods.
3. **M5**: `ProxyBridge.onBindService` + service proxy per slot; job dispatch.
4. **M6**: `handleBindApplication` + LoadedApk injection; jobs and VPN after.

## 7. Rule for the next changes

No PR without either a new `engine.log` line proving the path executed, or a
unit test over pure logic (slot allocation, bundle contract, path map).
That is the difference between "CI green" and "the engine moved".
