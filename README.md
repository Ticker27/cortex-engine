# Snake Engine

Android sandbox engine: a Flutter host process, a `:engine` server process, and N
guest slots. Structure follows the pattern extracted from `SNAKE.apk`, rebuilt
with readable names, a versioned wire contract, and a testable core.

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
| `engine/native` | `libsnake_engine.so` — IO policy table, arm64 inline hook, JNI bridge |
| `host/` | Flutter app + `HostApp` + `MainActivity` bridge |

Two Gradle roots on purpose: `engine-build/` builds and tests the engine alone,
`host/android/` pulls the same modules in when Flutter builds the APK.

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
| B3 | package/storage repository + APK install | — |
| B4 | IO policy wired into `openat`/`faccessat` | partial (rule engine + hook skeleton) |
| B5 | dynamic slot reclaim | — |
| B6 | UI polish, VPN routing, daemon hardening | — |

Native facts worth knowing before B2:

- `inline_hook.cpp` refuses any target whose first four instructions are
  PC-relative. That is deliberate: copying a prologue without relocating it
  produces a trampoline that jumps into the wrong address. B2 needs a real
  relocator (Dobby/xHook class) or a version table for ART entry offsets.
- `installHooks()` currently hooks `openat` and `faccessat` only, and returns
  false when neither patch lands. Anything that fails is logged, never silently
  ignored.

## Build

Local:

```bash
# engine only (no Flutter needed)
cd engine-build && gradle :engine:core:assembleDebug

# full APK
cd host && flutter pub get && flutter build apk --debug
```

CI (`.github/workflows/build.yml`) installs JDK 17, Gradle 8.9, Flutter stable,
Android SDK 35 and NDK 27, builds both modules, uploads the AARs and the APK, and
attaches the APK to a GitHub release when a `v*` tag is pushed.

## Notes

- `slots` is currently multiplied by hand: `Engine.SLOT_COUNT = 4` and the
  manifest declares `:p0..:p3`. Both must move together until the codegen task
  lands (B5).
- `ClientConfig` field order is the wire format. Append fields, never reorder,
  and bump `EngineContract.VERSION`.
