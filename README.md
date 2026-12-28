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
| `engine/core` | role detection, registry, slot allocator, IO policy, proxy bridge, guest launch machinery (`activity/`, `apps/`, `client/`, `storage/`) |
| `engine/stub` | slot-process components: content providers, `ProxyActivity$P0..P3`, daemon, broadcast receiver, VPN service |
| `engine/native` | `libcortex.so` — IO policy table, arm64 inline hook, JNI bridge, Dart-FFI ABI |
| `engine/core/storage` | `RootLayout` — the on-device shell tree |
| `host/` | Flutter app + `HostApp` + `MainActivity` bridge + the `host/android` Gradle project |
| `samples/guest` | zero-dependency guest sample (manifest + `GuestActivity`) used by B5b launch paths |
| `tools/audit.py` | static consistency audit — the first CI job |

One Gradle root at `host/android/`: `settings.gradle.kts` includes `:engine:*` and
`:samples:guest`, so the engine modules and the host APK build from the single
settings file. There is no separate `engine-build/` root.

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
| `CODE_SLOT_ACQUIRE` / `RELEASE` / `STOP` / `LIST` | slot control-plane binder transactions on the engine's `SlotManagerBinder` (B5b) |
| `engine.v1.slot_id` / `slot_token` / `slot_package` / `slot_state` | slot control-plane payload keys |

`EngineContract.VERSION` is written into every bundle; a mismatch returns
`RESULT_VERSION_MISMATCH` instead of a null binder.

The slot control plane (B5b): the `:engine` process is the single authority for
slot bookkeeping. `SlotManagerBinder` answers acquire/release/stop/list against
the engine's slot pool; the host binds to it through `EngineControlService`
before every launch, a slot is released when its guest activity is destroyed,
and `stop` both frees the slot and tells the slot process to finish the guest.
The guest's `Application` is synthesized from the guest manifest at attach time
(the framework builds the stub's Application before the engine attaches, so the
guest instance is installed by swapping `ActivityThread.mInitialApplication`
and `LoadedApk.mApplication`), and the guest's `PackageManager` is the real
instance with its `IPackageManager` binder field swapped for an index-backed
proxy.

## Status

| phase | scope | state |
|---|---|---|
| B0 | api + core contracts, slot allocator, registry | done |
| B1 | stub components + provider bootstrap handshake | done |
| B2 | ART entry-point hook (guest activity launch) | partial — arm64 inline hook for the six syscalls is in place and device-verified; a real relocator for ART entry points is still pending |
| B3 | package/storage repository + guest classloader + launch | **verified on device** — see `docs/evidence/b3-guest-activity.png` |
| B4 | guest Context + Resources (packageName, filesDir, asset manager) | **verified on device** — `docs/evidence/b4-guest-context.png` |
| B5 | shell storage tree + enforced io policy (open/openat/mkdirat/statx) | **verified on device** — `docs/evidence/b5-shell-io.png`, `docs/logs/2026-12-05-b5-device.log` |
| B4b | IO policy wired into `openat`/`faccessat` | implemented — the policy table is enforced through all six syscall hooks (`openat`, `open`, `open64`, `faccessat`, `mkdirat`, `statx`), exercised by the B5 device run |
| B5b | guest Application + PackageManager, multi-slot | done — guest Application synthesized at attach, PackageManager answered from the engine index, slot control plane with bearer tokens |
| B6 | UI polish, VPN routing, daemon hardening | — |

Native facts worth knowing before B2:

- `inline_hook.cpp` relocates the first four instructions of a target into a
  trampoline: `adrp` and integer `LDR` literals are rewritten to compute the
  same addresses from the new location, other PC-relative forms (branches,
  `adr`, `cbz`, `tbz`) are refused so a prologue can never jump to a wrong
  address. Literal pools are kept within the 19-bit `imm19` range (±1 MiB).
- `Native.installHooks()` installs inline hooks for every path-bearing syscall
  wrapper (`openat`, `open`, `open64`, `creat`, `faccessat`, `mkdirat`,
  `unlinkat`, `renameat`, `statx`, `execve`, … — 31 symbols) shared with the
  Dart-FFI surface in `vcore_abi.cpp`. Each patch is logged; failures are
  reported and never silently ignored.

## Device-verified behaviour (B3 + B4)

Slot 0 runs `com.cortex.guest.GuestActivity` through a `DexClassLoader` over
the engine's shell tree, `<host data>/root/data/app/com.cortex.guest/base.apk`
(`docs/evidence/b3-guest-activity.png`).

B4 swaps the activity's base context — `ContextWrapper.mBase` directly, because the
framework already called `attachBaseContext` and rejects a second call. The guest now
reports:

```
package: com.cortex.guest
filesDir: /data/user/0/com.cortex.guest/files   (mapped by the IO policy onto <host data>/root/data/user/0/com.cortex.guest/files)
```

(`docs/evidence/b4-guest-context.png`, log in `docs/logs/2026-12-04-b4-device.log`).
B5b replaces the two remaining host-owned pieces: the engine synthesizes a guest
`Application` (built from the guest manifest, attached to the activity thread) and
swaps the guest's `PackageManager` for one answered from the engine package index,
with the slot manager as the single launch/destroy authority.

## Build

Toolchain pinned in CI: JDK 17, Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21,
Flutter 3.24.5, compileSdk/targetSdk 35, NDK 27.0.12077973, minSdk 28.

Local (the host ships `host/android/gradlew`, which falls back to a
system Gradle when the wrapper jar has not been generated yet; CI uses the
runner's Gradle 8.11.1):

```bash
# engine only (no Flutter needed) — run from the single Gradle root
cd host/android && ./gradlew :engine:core:assembleDebug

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
