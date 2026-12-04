# Cortex Engine

Android sandbox engine: a Flutter host process, a `:engine` server process, and N
guest slots. The architecture (slot pool, provider-based bootstrap, service
locator, native policy layer) follows an earlier engine design; the analysis of
that reference build lives outside this repository and is not a dependency.

```
host (Flutter)                                 :engine              :p0 .. :p3
┌────────────┐   MethodChannel   ┌──────────────────────┐   provider.call()   ┌──────────────┐
│ Dart UI    │ ────────────────► │ EngineServer         │ ◄────────────────── │ ProxyContent │
│ MainActivity│                  │ ServiceRegistry      │                     │ Provider$Pn  │
└────────────┘                   │ SlotAllocator        │ ── ClientConfig ──► │ ClientBoot   │
                                 │ IoPolicy (native)    │                     │ ProxyActivity│
                                 └──────────────────────┘                     └──────────────┘
```

## Layout

| path | role |
|---|---|
| `engine/api` | contracts only, no Android dependency — compiles on a bare JVM |
| `engine/core` | role detection, registry, slot allocator, IO policy, proxy bridge |
| `engine/stub` | the 16 manifest entry points (`ProxyActivity$P0..`, providers, daemon) |
| `engine/native` | `libcortex.so` — IO policy table, arm64 inline hook, JNI bridge |
| `engine/core/storage` | `RootLayout` — the on-device shell tree |
| `host/` | Flutter app + `HostApp` + `MainActivity` bridge |

Two Gradle roots on purpose: `engine-build/` builds and tests the engine alone,
`host/android/` pulls the same modules in when Flutter builds the APK.

## On-device storage

Everything a guest touches lives under `<host data>/root`, laid out like the
platform's own tree:

```
root/
  system/{accounts.conf, uid.conf, user.conf, shared-user.conf}
  data/app/<pkg>/{base.apk, lib/<abi>/, package.conf}
  data/user/0/<pkg>/{files, cache, databases, lib}
  data/user_de/0/<pkg>/
  cache/  proc/
```

A guest sees `/data/app/<pkg>/base.apk` and `/data/user/0/<pkg>`; the IO policy
maps those onto `root/` through `openat`/`faccessat`/`mkdirat`/`statx` hooks. The
host's own `files/` paths are never handed to a guest.

## Contract

Everything crossing a process boundary is in `EngineContract`:

| key | meaning |
|---|---|
| `engine.v1.attach` | provider method: hand a `ClientConfig` to a new slot process |
| `engine.v1.resolve` | provider method: name → `IBinder` |
| `engine.v1.ping` | liveness probe |
| `engine.v1.client_config` | parcelled `ClientConfig` |
| `engine.v1.service_binder` | resolved binder |

`EngineContract.VERSION` is written into every bundle; a mismatch returns
`RESULT_VERSION_MISMATCH` instead of a null binder.

## Status

| phase | scope | state |
|---|---|---|
| B0 | api + core contracts, slot allocator, registry | done |
| B1 | stub components + provider bootstrap handshake | done |
| B2 | ART entry-point hook (guest activity launch) | next |
| B3 | package/storage repository + guest classloader + launch | **verified on device** — see `docs/evidence/b3-guest-activity.png` |
| B4 | guest Context + Resources (packageName, filesDir, asset manager) | **verified on device** — `docs/evidence/b4-guest-context.png` |
| B5 | shell storage tree + enforced io policy (open/openat/mkdirat/statx) | **verified on device** — `docs/evidence/b5-shell-io.png`, `docs/logs/2026-12-05-b5-device.log` |
| B4b | IO policy wired into `openat`/`faccessat` | partial (rule engine + hook skeleton) |
| B5b | guest Application + PackageManager, multi-slot | next |
| B6 | UI polish, VPN routing, daemon hardening | — |

Native facts worth knowing before B2:

- `inline_hook.cpp` refuses any target whose first four instructions are
  PC-relative. That is deliberate: copying a prologue without relocating it
  produces a trampoline that jumps into the wrong address. B2 needs a real
  relocator (Dobby/xHook class) or a version table for ART entry offsets.
- `installHooks()` currently hooks `openat` and `faccessat` only, and returns
  false when neither patch lands. Anything that fails is logged, never silently
  ignored.

## Device-verified behaviour (B3 + B4)

Slot 0 runs `com.cortex.guest.GuestActivity` through a `DexClassLoader` over
`/data/user/0/com.cortex/files/virtual/apps/com.cortex.guest/base.apk`
(`docs/evidence/b3-guest-activity.png`).

B4 swaps the activity's base context — `ContextWrapper.mBase` directly, because the
framework already called `attachBaseContext` and rejects a second call. The guest now
reports:

```
package: com.cortex.guest
filesDir: /data/user/0/com.cortex/files/virtual/data/com.cortex.guest/files
```

(`docs/evidence/b4-guest-context.png`, log in `docs/logs/2026-12-04-b4-device.log`).
Still host-owned: `getApplicationContext()` and the package manager.

## Build

Toolchain pinned in CI: JDK 17, Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21,
Flutter 3.24.5, compileSdk/targetSdk 35, NDK 27.0.12077973, minSdk 28.

Local:

```bash
# engine only (no Flutter needed)
gradle :engine:core:assembleDebug

# host APK — Gradle is the source of truth for the output path
cd host && flutter pub get
cd android && ./gradlew :app:assembleDebug
# -> android/app/build/outputs/apk/debug/app-debug.apk
```

`flutter build apk` may report "failed to produce an .apk" on this tree: the
Flutter tool looks for the artifact under `host/build/app/outputs/flutter-apk`,
while the Gradle build writes it under `host/android/app/build/outputs/apk`. The
CI job calls Gradle directly for that reason.

CI (`.github/workflows/build.yml`): `audit` → `engine` (Kotlin + NDK) → `host`
(APK) → release on `v*` tags. `python3 tools/audit.py` runs first and blocks the
build on any manifest/source/JNI/channel mismatch.

## Notes

- `slots` is currently multiplied by hand: `Engine.SLOT_COUNT = 4` and the
  manifest declares `:p0..:p3`. Both must move together until the codegen task
  lands (B5).
- `ClientConfig` field order is the wire format. Append fields, never reorder,
  and bump `EngineContract.VERSION`.
