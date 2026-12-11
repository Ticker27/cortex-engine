# Cortex Call-Point Register (baseline `ea41dc3`)

**Rule:** no new call point without an entry here. Status vocabulary: Implemented / Partial / Stub / Not implemented / Not verified / Violation.  
**Parity requirement:** this register is reviewed under `docs/architecture/PARITY_REQUIREMENT.md`. Prototype-side entries (including `MISSING` counterparts) live in `docs/architecture/PROTOTYPE_TO_CORTEX_CALL_MAPPING.md`; this file records the Cortex side only.  
**Source of truth:** current tracked source at `fix/phase-1.1-callflow-guard` @ `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`.

| ID | Entry point | Owner | Direction | Contract (current) | Identity | State / failure semantics | Evidence | Status |
|---|---|---|---|---|---|---|---|---|
| CP-HOST-001 | Dart → MethodChannel `cortex/engine` | Host/Dart | UI → Host | method: status/logs/apps/translate/import/install/launch/launchProbe; untyped `Map`/`List` | packageName, slot | errors mapped to MethodChannel errors; no request ID/timeout | `host/lib/main.dart`; `MainActivity.kt:21–96` | Partial |
| CP-HOST-002 | `HostApp.attachBaseContext` → `Engine.install` | Host/Engine | Host → Core | `install(Context)`; process role from real process name | process name | idempotent per process; installed flag | `HostApp.kt:15–18`; `Engine.kt:65–92` | Implemented |
| CP-HOST-003 | `MainActivity` → Core objects directly | Host/Dart (current) | UI → Core | direct calls to `Engine`, `GuestLauncher`, `AppInstaller`, `PackageRepository`, `EngineLog` | slot, package | bypasses API; status reflects main process, not `:engine` | `MainActivity.kt:3–14, 29–90, 106–116` | Violation |
| CP-CTRL-001 | `SystemCallProvider.call` → `registry.resolve` | Control/API | Host/Client → Server | method `engine.v1.resolve`; service name; result code + binder | caller UID checked by Binder; no request ID | version mismatch/service-not-found codes; no timeout/ID | `SystemCallProvider.kt:30–65` | Partial |
| CP-CTRL-002 | `SystemCallProvider.onCreate` → `Engine.install` | Control/API | Server → Core | process-local install | process name | normally idempotent after HostApp | `SystemCallProvider.kt:24–28` | Implemented |
| CP-SERVICE-001 | `EngineServer.start` → `PingBinder` | Control/API | Server → Registry | placeholder binders for all service names | none | ping only; no real manager semantics | `EngineServer.kt:21–33`, `PingBinder` | Stub |
| CP-API-001 | `Engine.onClientAttached(config)` | Control/API | Provider → Core | internal `ClientConfig`; returns result via `ClientBootstrap` | package/user/slot/generation fields present | no server-side generation check | `Engine.kt:119–122` | Implemented |
| CP-PROV-001 | `ProxyContentProvider.call` → `ProxyBridge.onProviderCall` | Guest/Runtime | Provider → Runtime | method attach/ping; `ClientConfig` parcel | provider slot ID passed | unknown method → super; attach errors as result codes | `ProxyContentProvider.kt:24–25`; `ProxyBridge.kt:70–80` | Implemented |
| CP-PROV-002 | `ProxyBridge.handleAttach` → `Engine.onClientAttached` | Guest/Runtime | Runtime → Core | `ClientConfig`; `RESULT_*` codes | package, process, slot cross-checked | bad request/version/slot mismatch; duplicate attach handled in bootstrap | `ProxyBridge.kt:82–108` | Partial (positive path only) |
| CP-GUEST-001 | `ClientBootstrap.attach` | Guest/Runtime | Runtime → Native/Instrumentation | `ClientConfig` → `RESULT_*`; calls `Native.init`, rules, `installHooks`, `ActivityThreadPatcher.install` | package, process, slot; generation not present | rejects native/hooks/instrumentation failures; clears rules on reject | `ClientBootstrap.kt:31–95` | Implemented (`p0`; `p1–p3` unverified) |
| CP-NATIVE-001 | `Native` JNI surface | Native IO | Kotlin → C++ | init/add/remove/translate/denied/rule count/install hooks | current Linux UID (`getuid`) | returns booleans; native loaded directly from APK | `Native.kt:30–68`; `jni_bridge.cpp:134–227` | Implemented |
| CP-ACT-001 | `ActivityThreadPatcher.install` | Guest/Runtime | Runtime → ART | replaces `ActivityThread.mInstrumentation` | process-local | returns false on failure; no rollback after partial | `ActivityThreadPatcher.kt:33–70` | Implemented |
| CP-ACT-002 | `EngineInstrumentation.newActivity/callActivityOnCreate` | Guest/Runtime | ART → Guest | returns guest Activity; wraps Context before `onCreate` | package/dataDir from intent | wrap failure not propagated; activity continues with host context | `EngineInstrumentation.kt:23–49`; `GuestContext.kt:37–60` | Partial |
| CP-LAUNCH-001 | `GuestLauncher.launch/attach` | Guest/Runtime | Host/Test → Provider/Activity | caller supplies slot ID; `ClientConfig`; starts `ProxyActivity$Pn` | slot ID, package, user | attach failure returns false; no server reservation | `GuestLauncher.kt:130–193` | Implemented (manual slot) |
| CP-SLOT-001 | `SlotAllocator.acquire/release/slotOf` | Guest/Runtime | None (API only) | `SlotResult`; generation counter | slot ID | no production caller; status shows free slots | `SlotAllocatorImpl.kt:40–58`; `MainActivity.kt:111–112` | Stub / not wired |
| CP-IO-001 | Native hooks → `io_policy` → syscall | Native IO | C++ → Kernel | path/uid/flags → translated path; deny; syscall | current UID; rules `UID_ANY` | `faccessat` flags → ENOSYS; `statx` unverified; raw syscalls bypass hooks | `jni_bridge.cpp:37–120`; `io_policy.cpp:20–99` | Partial |
| CP-STORAGE-001 | `Engine.install` → `EngineLog.install` → `RootLayout.prepare` → `PackageRepository.load` | Storage | Core → Filesystem | paths per `RootLayout`; no migration | package/user | directory failures not fully surfaced; no cross-process lock | `Engine.kt:76–84`; `RootLayout.kt:103–123` | Implemented (current layout only) |
| CP-PKG-001 | `AppInstaller.install` → stage/extract/metadata/index | Storage | Host/Server → Filesystem | APK staging, lib extraction, `package.conf`, `packages.json`, `uid.conf` | package/user | partial rollback; removal cleanup incomplete | `AppInstaller.kt:31–161`; `PackageRepository.kt:53–74` | Partial |
| CP-HEALTH-001 | Guest → Engine Server health/result | Guest/Runtime | Guest → Server | **no call point exists** | — | no health/result channel | — | Not implemented |

## Forbidden reverse edges

- UI/Dart must not call `GuestLauncher`, `AppInstaller`, `PackageRepository`, `Native`, or `Engine.slots` directly after Phase 1.
- Guest process must not call Host UI.
- Native/policy must not depend on Host state.

## Notes

- `CP-HOST-003` is the primary Phase 1 target.
- `CP-SLOT-001` is Phase 2.
- `CP-IO-001` residuals are Phase 4.
- `CP-STORAGE-001`/`CP-PKG-001` residuals are Phase 3.
