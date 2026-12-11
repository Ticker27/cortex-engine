# Prototype → Cortex Call Mapping

**Requirement:** `docs/architecture/PARITY_REQUIREMENT.md` (binding)  
**Prototype:** `com.snake` 2.2.6 — APK `f8476086…96d561`  
**Baseline:** Cortex `ea41dc3`  
**Rule:** every prototype call point is listed; no call point is dropped because it is difficult. Status is evidence-based, never aspirational.  
**Coverage:** 42 rows = created rows, not complete coverage. See `PROTOTYPE_SOURCE_INVENTORY.md` for per-category counts and gaps. Test links: `PARITY_TEST_REGISTER.md`.

## Status vocabulary

| Code | Meaning |
|---|---|
| `MAPPED` | Cortex target exists and behavior is verified for the described scope |
| `PARTIAL` | Target exists; only part of the prototype behavior is implemented/verified |
| `STUB` | Component/class exists but behavior is not implemented; must not be reported as working |
| `MISSING` | No Cortex counterpart |
| `UNKNOWN` | Prototype behavior not recovered; cannot map semantics |
| `ALLOWED-CHANGE` | Brand/endpoint/internal implementation may differ under Architect rules |
| `THIRD-PARTY` | Host integration (Firebase/GMS/etc.), not an engine call point; product decision needed |

## A. Host, bootstrap and IPC

| Prototype call point | Evidence | Cortex target | Status | Gap / next action | Phase |
|---|---|---|---|---|---|
| `com.Entry` launcher Activity | F3 | `host/.../MainActivity.kt` | PARTIAL | Host entry exists; UI behavior parity not established | 1/7 |
| `com.snake.App` Application | F3 | `host/.../HostApp.kt` | PARTIAL | Bootstrap exists; lifecycle parity not established | 1 |
| `System.loadLibrary("engine")` in `App.<clinit>` | F2, F4 | `Native` loads `libcortex.so` | PARTIAL | Same mechanism, different library identity (allowed); registration surface differs | 4 |
| `SystemCallProvider` | F3 | `engine/stub/SystemCallProvider.kt` | PARTIAL | Only `engine.v1.resolve`; full protocol UNKNOWN | 1 |
| `ProxyContentProvider$P0..P3` | F3 | same names in Cortex stub | PARTIAL | Attach path only; full provider protocol UNKNOWN | 2 |
| `ProxyActivity` + `$P0..P3` + `$P0_L..P3_L` | F3 | same families in Cortex stub | PARTIAL | `p0` launch only; `_L`/pending lifecycle not parity-tested | 2/5 |
| `TransparentProxyActivity$P0..P3` | F3 | same families | STUB | Class exists; behavior not implemented/verified | 2/5 |
| `ProxyPendingActivity$P0..P3` | F3 | same families | STUB | Behavior UNKNOWN | 2/5 |
| `ProxyService$P0..P3` | F3 | same families | STUB | Service dispatch not implemented | 6 |
| `ProxyJobService$P0..P3` | F3 | same families | STUB | Job dispatch not implemented | 6 |
| `DaemonService` + `DaemonService$DaemonInnerService` | F3 | `DaemonService.kt` | STUB/PARTIAL | Starts a foreground service; prototype behavior UNKNOWN | 8 |
| `ProxyVpnService` | F3 | `ProxyVpnService.kt` | STUB/UNKNOWN | Routing behavior UNKNOWN | 8 |
| `ProxyBroadcastReceiver` | F3 | `ProxyBroadcastReceiver.kt` | STUB | Routing contract UNKNOWN | 6/8 |
| `InternalWebBrowser` | F3 | — | **MISSING** | Must be implemented or explicitly product-excluded | 6/7 |
| `com.snake.helper.FileProvider` | F3 | — | **MISSING** | FileProvider surface absent | 6 |
| `androidx.core.content.FileProvider` | F3 | — | THIRD-PARTY/MISSING | Product decision whether host parity requires it | 6 |
| Firebase components (`FirebaseInstanceIdReceiver`, `FirebaseMessagingService`, `ComponentDiscoveryService`, `FirebaseInitProvider`) | F3 | — | THIRD-PARTY | Not an engine call point; product decision | 8 |
| GMS components (`AppMeasurementReceiver/Service/JobService`, `GoogleApiActivity`, `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`) | F3 | — | THIRD-PARTY | Not an engine call point; product decision | 8 |
| `androidx.startup.InitializationProvider`, `ProfileInstallReceiver` | F3 | — | THIRD-PARTY | Optional host framework integration | 8/9 |

**Component count:** prototype F3 = 51 components. The rows above cover every family and every member; third-party groups list all members. No component is intentionally omitted.

## B. Flutter / Dart

| Prototype call point | Evidence | Cortex target | Status | Gap / next action | Phase |
|---|---|---|---|---|---|
| Dart AOT `libapp.so` + `libflutter.so` pair | F5/F6, E-06 | Flutter host (`host/lib`) | PARTIAL | Same framework family; exact Flutter/Dart version pairing not established | 1/7 |
| `PlatformConfigurationNativeApi::*` (11) | F6 | Flutter embedding | PARTIAL | Framework-level; verify Cortex Flutter version compatibility | 7 |
| MethodCall closures `_pfc`, `_cec`, `_eec` | F8, E-04 | `cortex/engine` MethodChannel | **UNKNOWN** | Prototype channel name, method names, payloads not recovered. Do not invent | 7 |
| Dart object-pool endpoints (`rest.snakeseller.com`, `snakeengine.com`) | F5/F8 | Cortex endpoints | ALLOWED-CHANGE | Brand/endpoints may change; runtime request semantics UNKNOWN | 7/8 |
| Social/store strings | F5/F8 | Cortex UI (optional) | ALLOWED-CHANGE | Product surface, not engine behavior | 7 |

## C. JNI / Native

| Prototype call point | Evidence | Cortex target | Status | Gap / next action | Phase |
|---|---|---|---|---|---|
| 13 custom `ACC_NATIVE` declarations (`Native` 11, `flagger` 2) | F2/F4, E-03 | Cortex JNI surface (9 methods) | **UNKNOWN** | No semantic mapping; method purposes UNKNOWN | 4/5 |
| 3 `RegisterNatives` sites (n=1,2,10) | F4/F4d | `JNI_OnLoad` + explicit table | PARTIAL | Mechanism differs (explicit vs dynamic); registration count parity not semantics | 4 |
| `JNI_OnLoad` at `0xf3fa0` | F4/F4c | Cortex `JNI_OnLoad` | PARTIAL | Entry exists; prototype init behavior (RWX/trampoline) UNKNOWN | 4 |
| `.mytext` 244-byte executable stub | F4b | Inline hook trampoline | UNKNOWN | Behavioral purpose not recovered; do not copy blindly | 4/5 |
| 2 RWX anonymous mmap + synthesized B opcodes | F4c/F7 | Cortex inline hook | ALLOWED-CHANGE/UNKNOWN | Internal implementation may differ; capability parity needs proof | 4 |
| 44 `.init_array` constructors | F4/F7 | Cortex init | UNKNOWN | 37 timeouts / 7 no-function in Ghidra; investigation task | 4/5 |
| Imported inspection capabilities (`dl_iterate_phdr`, `prctl`, `process_vm_readv`, etc.) | F4 | Cortex native imports | UNKNOWN/ALLOWED-CHANGE | Capability use per path not proven; do not clone anti-tamper without decision | 4/9 |

## D. Slot, lifecycle, storage, errors

| Prototype behavior | Evidence | Cortex target | Status | Gap / next action | Phase |
|---|---|---|---|---|---|
| P0–P3 slot families and process model | F3, E-01 | `Engine.SLOT_COUNT=4`, stub processes | PARTIAL | Allocator not wired; generation semantics missing | 2 |
| Slot allocation/release/reuse/crash recovery | UNKNOWN | `SlotAllocatorImpl` | **UNKNOWN/STUB** | Must be recovered or explicitly product-defined; no invented semantics | 2 |
| Attach handshake and identity | F3/F4, R1 | `ProxyBridge`/`ClientBootstrap` | PARTIAL | Positive `p0` verified; generations/negative paths not parity | 2 |
| Guest storage paths/redirection | UNKNOWN | `RootLayout`/IO policy | **UNKNOWN/PARTIAL** | Prototype paths not recovered; don't assume Cortex paths are equivalent | 3/4 |
| Package install/uninstall/upgrade | UNKNOWN | `AppInstaller`/`PackageRepository` | PARTIAL | Rollback/cleanup/multi-user incomplete | 3 |
| Guest Activity/Context/ClassLoader lifecycle | F3, R1 | instrumentation/GuestContext | PARTIAL | One launch observed; repeat/crash/config changes not verified | 5 |
| Android service/manager semantics | UNKNOWN | `EngineServer` + `PingBinder` | STUB | `PingBinder` is not a manager; real parity deferred | 6 |
| VPN/daemon/network behavior | UNKNOWN | `ProxyVpnService`/`DaemonService` | STUB/UNKNOWN | Product/behavior investigation required | 8 |
| Error/return semantics | UNKNOWN | `RESULT_*` + typed errors | PARTIAL | Existing codes retained; prototype error mapping not recovered | 1/8 |
| Permission/component surface (184 declarations) | F3 | Cortex minimal | PRODUCT-DECISION | Declarations are not runtime behavior; decide whether parity includes permission surface | 6/9 |

## E. Parity gaps register (must close or be product-decided)

| Gap ID | Gap | Status | Owner | Closing evidence |
|---|---|---|---|---|
| PG-01 | `InternalWebBrowser` missing | MISSING | Slot/Runtime + Host | implementation + test or explicit exclusion |
| PG-02 | `FileProvider` surface missing | MISSING | Storage/Host | implementation + URI test or exclusion |
| PG-03 | 13 native method semantics | UNKNOWN | Native IO | call-site recovery/runtime trace |
| PG-04 | MethodChannel name/payloads | UNKNOWN | Host/Dart | decoded setup + runtime trace |
| PG-05 | Slot allocation/generation | UNKNOWN | Slot/Runtime | runtime trace / recovered logic |
| PG-06 | Guest storage mapping/install | UNKNOWN | Storage | runtime capture |
| PG-07 | Service manager semantics | UNKNOWN | Control/API | protocol recovery |
| PG-08 | Daemon/VPN behavior | UNKNOWN | Platform | runtime/service trace |
| PG-09 | RWX/.mytext mechanism purpose | UNKNOWN | Native IO | dynamic analysis or product decision |
| PG-10 | Third-party Firebase/GMS surface | THIRD-PARTY | Architect | product decision |

## F. Rules for this mapping

1. A row may move to `MAPPED` only with a test ID and evidence at an exact commit.
2. `STUB` never counts as parity support.
3. `UNKNOWN` must not be implemented by guessing; it gets an investigation task or product decision.
4. `ALLOWED-CHANGE` rows still require behavioral evidence for the preserved capability.
5. Every phase gate verifies that no row was silently removed.
