# Snake Reference — Complete Deep Analysis

**Purpose:** Single comprehensive reference for VORTEXION architecture.  
**Status:** Static extraction baseline from supplied artifacts.  
**Evidence set:** `AndroidManifest.xml`, `classes.dex`, `libapp.so`, `libengine.so`, workspace screenshot.  
**Rule:** Read-only evidence. Do not copy, link, load, package, transplant, or modify Snake binaries.

---

## 1. Application Identity

| Field | Value |
|-------|-------|
| Package | `com.snake` |
| Application label | `Snake Engine` |
| Version name | `2.2.6` |
| minSdkVersion | 28 |
| targetSdkVersion | 35 |
| Application class | `com.snake.App` |
| Main Activity | `com.Entry` |
| extractNativeLibs | `false` |
| vmSafeMode | `true` |

---

## 2. Architecture Overview

```
┌─────────────────────────────────────────────────────────────┐
│  Android App (com.snake.App)                                │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  Flutter Engine (libflutter.so)                       │  │
│  │  ┌─────────────────────────────────────────────────┐  │  │
│  │  │  Dart AOT App (libapp.so)                       │  │  │
│  │  │  - UI + Control logic                           │  │  │
│  │  │  - Dart snapshot symbols                        │  │  │
│  │  └─────────────────────────────────────────────────┘  │  │
│  └───────────────────────────────────────────────────────┘  │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  Java Native Bridge (com.snake.helper.Native)          │  │
│  │  - 13 custom native methods                           │  │
│  │  - reflection utilities (MethodUtils)                  │  │
│  └───────────────────────────────────────────────────────┘  │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  Native Engine (libengine.so)                         │  │
│  │  - JNI_OnLoad (sole exported global function)         │  │
│  │  - NDK r25b, Android 28 target                        │  │
│  │  - Imports: file, memory, signal, pthread, property,  │  │
│  │    network (getaddrinfo), process (process_vm_readv)  │  │
│  └───────────────────────────────────────────────────────┘  │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  Android Component Proxy Layer                         │  │
│  │  - ProxyActivity (P0-P3 + _L variants)                │  │
│  │  - ProxyService (P0-P3)                               │  │
│  │  - ProxyJobService (P0-P3)                             │  │
│  │  - ProxyContentProvider (P0-P3)                       │  │
│  │  - ProxyPendingActivity (P0-P3)                       │  │
│  │  - TransparentProxyActivity (P0-P3)                    │  │
│  │  - ProxyBroadcastReceiver                             │  │
│  │  - DaemonService (+ DaemonInnerService)                │  │
│  │  - SystemCallProvider                                 │  │
│  │  - ProxyVpnService                                    │  │
│  │  - InternalWebBrowser                                 │  │
│  │  - FileProvider                                       │  │
│  └───────────────────────────────────────────────────────┘  │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  Process Slots: :p0, :p1, :p2, :p3                   │  │
│  │  (4 named Android processes for component isolation)   │  │
│  └───────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
```

---

## 3. Manifest: Android Component Surface

### 3.1 Component counts (includes framework/library components)

| Component type | Count |
|---------------|-------|
| Activities | 20 |
| Services | 17 |
| Providers | 9 |
| Receivers | 5 |

### 3.2 Application lifecycle

- `com.snake.App` extends `android.app.Application`
  - `attachBaseContext(Context)` — separate from onCreate
  - `onCreate()` — application startup
- `com.Entry` declared as Activity (superclass obfuscated in DEX)
  - `onCreate`, `onResume`, `onStop`, `onActivityResult`, `onRequestPermissionsResult`

**Lesson:** Keep Application startup and Activity lifecycle/callback dispatch as separate Android adapter responsibilities.

### 3.3 P0-P3 Component Slots

Each process slot has exactly 4+1+1+1 components:

| Component | Per slot | Class pattern |
|-----------|----------|---------------|
| Activity | 4 | `ProxyActivity$P<n>`, `ProxyActivity$P<n>_L`, `TransparentProxyActivity$P<n>`, `ProxyPendingActivity$P<n>` |
| Service | 1 | `ProxyService$P<n>` |
| JobService | 1 | `ProxyJobService$P<n>` |
| ContentProvider | 1 | `ProxyContentProvider$P<n>` |

**Total per slot:** 7 components × 4 slots = 28 proxy components

The `_L` Activity variants have a distinct orientation declaration (landscape).

**Important:** Manifest proves 4 named Android process slots. Runtime semantics (allocation, reuse, dispatch, capacity, lifecycle policy) are NOT established.

### 3.4 Other custom components

| Component | Class | Notes |
|-----------|-------|-------|
| BroadcastReceiver | `ProxyBroadcastReceiver` | `onReceive` method |
| Service | `DaemonService` + `DaemonInnerService` | `onBind`, `onStartCommand`, `onDestroy`, `onTaskRemoved` |
| ContentProvider | `SystemCallProvider` | `call`, `query`, `insert`, `update`, `delete` |
| Service | `ProxyVpnService` | Extends `VpnService`; requires `BIND_VPN_SERVICE` |
| Activity | `InternalWebBrowser` | WebViewClient/WebChromeClient helpers |
| ContentProvider | `FileProvider` | File sharing |

`SystemCallProvider` and some non-slot components use manifest process attribute `@0x7f100041` (resolved value unknown without resources.arsc).

---

## 4. DEX: Java/Native Boundary

### 4.1 Custom classes (51 total)

**Key families:**
- `com.snake.App` — Application
- `com.snake.helper.Native` — native bridge (13 methods: `ac`, `aior`, `awl`, `chl`, `djp`, `eio`, `i`, `ic`, `ilil`, `pjowqpxe`, `update`)
- `com.snake.helper.flagger` — native bridge (2 methods: `na`, `nb`)
- `com.snake.helper.MethodUtils` — reflection/type-descriptor helpers
- `com.snake.helper.ProxyActivity` (+ P0-P3, _L variants)
- `com.snake.helper.TransparentProxyActivity` (+ P0-P3)
- `com.snake.helper.ProxyPendingActivity` (+ P0-P3)
- `com.snake.helper.ProxyService` (+ P0-P3)
- `com.snake.helper.ProxyJobService` (+ P0-P3)
- `com.snake.helper.ProxyContentProvider` (+ P0-P3)
- `com.snake.helper.ProxyBroadcastReceiver`
- `com.snake.helper.DaemonService` (+ DaemonInnerService)
- `com.snake.helper.SystemCallProvider`
- `com.snake.helper.ProxyVpnService`
- `com.snake.helper.InternalWebBrowser` (+ a, b inner classes)
- `com.snake.helper.FileProvider` (+ a, b inner classes)

### 4.2 Native method boundary

- 13 custom native methods in `Native` + `flagger`
- Names are obfuscated — purpose cannot be guessed from names alone
- `MethodUtils` contains reflection helpers (`getDeclaringClass`, `getDesc`, `getMethodName`, `getPrimitiveLetter`, `getType`)
- FlutterJNI native declarations are separate (Flutter embedding, not Snake's bridge)

### 4.3 Reflection usage

`MethodUtils` provides type-descriptor helpers. This is evidence of reflection utilities, but does not prove the entire bridge depends on reflection.

---

## 5. Native Library Profiles

### 5.1 libapp.so (Dart AOT)

| Field | Value |
|-------|-------|
| Format | ELF64, little-endian, AArch64 |
| Stripped | Yes |
| Dynamic symbols | 6 (5 named + null) |
| Named exports | `_kDartVmSnapshotInstructions`, `_kDartIsolateSnapshotInstructions`, `_kDartVmSnapshotData`, `_kDartIsolateSnapshotData`, `_kDartSnapshotBuildId` |
| DT_NEEDED | None |
| Sections | `.rodata`, `.text` (executable) |

**Interpretation:** Dart AOT/snapshot-style application library. Not a conventional C API. Exact Dart business functions not recoverable from visible symbols.

### 5.2 libengine.so (Native Engine)

| Field | Value |
|-------|-------|
| Format | ELF64, little-endian, AArch64 |
| NDK | r25b (clang 14.0.6) |
| Target | Android 28 |
| SONAME | `libengine.so` |
| DT_NEEDED | `libm.so`, `libdl.so`, `libc.so` |
| Dynamic symbols | 154 entries |
| Defined globals | `JNI_OnLoad` (sole global function) |
| Weak symbols | C++ standard library objects |

**Imported APIs (evidence of capabilities):**

| Category | APIs |
|----------|------|
| File I/O | `__open_2`, `lseek`, `close`, `fopen`, `fread`, `fwrite`, `fclose`, `stat`, `mkdir`, `ftruncate`, `read`, `write`, `pread`, `fseeko`, `ftello`, `fflush` |
| Memory | `malloc`, `free`, `realloc`, `mmap`, `munmap`, `mprotect`, `memset`, `memcpy`, `memmove`, `memcmp`, `memchr` |
| Process/Thread | `pthread_create`, `pthread_mutex_lock/unlock`, `pthread_cond_wait/broadcast`, `pthread_setspecific/getspecific`, `pthread_detach`, `pthread_setname_np`, `getpid`, `syscall`, `prctl`, `getauxval` |
| Signal | `sigaction`, `sigemptyset`, `sigaddset`, `sigaltstack`, `signal`, `raise` |
| Network | `getaddrinfo`, `freeaddrinfo` |
| System properties | `__system_property_get` |
| Dynamic loading | `dlsym`, `dladdr`, `dl_iterate_phdr` |
| Process memory | `process_vm_readv` |
| IPC | `pipe`, `fcntl`, `ioctl` |
| Time | `clock_gettime`, `sleep`, `usleep` |
| String | `strlen`, `strcmp`, `strncmp`, `strstr`, `strrchr`, `strncpy`, `strcpy`, `atoi`, `sscanf`, `vsnprintf`, `snprintf` |
| Locale | `newlocale`, `uselocale`, `freelocale`, `isxdigit_l`, `isdigit_l`, etc. |
| Filesystem (C++) | `std::filesystem` (filesystem_error) |

**Interpretation:** The library exposes a JNI load entry point and is linked against Android system/native APIs. The presence of imported functions indicates capabilities but does not prove which code path uses them.

### 5.3 JNI correlation

- DEX declares custom native methods in `com.snake.helper.Native`/`flagger`
- `libengine.so` exports `JNI_OnLoad`
- **Correlation candidate** — but exact class/method registration mapping is NOT proven
- No complete JNI_OnLoad control-flow analysis available

---

## 6. Guest App Hosting Mechanism

### 6.1 Component Proxying (not VM-based)

Snake does NOT use traditional VMs. Instead, it uses **Android Component Proxying**:

```
Guest APK installed
  ↓
Snake parses guest manifest
  ↓
Maps guest components to proxy slots (P0-P3)
  ↓
ProxyActivity/ProxyService/etc. handle lifecycle
  ↓
Guest code runs in isolated process slot
```

### 6.2 Process isolation

- 4 named processes: `:p0`, `:p1`, `:p2`, `:p3`
- Each process has its own Activity, Service, JobService, ContentProvider
- Process-level isolation via Android's multi-process model
- `process_vm_readv` import suggests cross-process memory access

### 6.3 Background execution

- `DaemonService` + `DaemonInnerService` — background daemon pattern
- `onStartCommand`, `onTaskRemoved` — lifecycle management
- Inner service likely for keep-alive / foreground service

### 6.4 Network interception

- `ProxyVpnService` extends `VpnService`
- Requires `BIND_VPN_SERVICE` permission
- Enables network traffic interception/redirection for guest apps

### 6.5 IPC/Protocol

- `SystemCallProvider` (ContentProvider) — `call`, `query`, `insert`, `update`, `delete`
- Likely used for host-guest communication protocol
- ContentProvider as separately addressable component surface

### 6.6 File sharing

- `FileProvider` — ContentProvider for file sharing between host and guest

---

## 7. Evidence-Based Architecture Model

```
Android Manifest
  │
  ├── Application: com.snake.App
  │     ├── attachBaseContext()  [separate from onCreate]
  │     └── onCreate()           [app startup]
  │
  ├── Main Activity: com.Entry
  │     ├── onCreate, onResume, onStop
  │     ├── onActivityResult
  │     └── onRequestPermissionsResult
  │
  ├── Flutter/Dart artifacts
  │     ├── libapp.so (Dart AOT snapshot)
  │     ├── FlutterJNI declarations (classes.dex)
  │     └── libflutter.so (screenshot only, not supplied)
  │
  ├── Custom Android/native surface
  │     ├── com.snake.helper.Native (13 native methods)
  │     ├── com.snake.helper.flagger (2 native methods)
  │     │       └── JNI mapping NOT proven → libengine.so (JNI_OnLoad)
  │     ├── com.snake.helper.MethodUtils (reflection helpers)
  │     │
  │     ├── Component slot processes :p0/:p1/:p2/:p3
  │     │     ├── ProxyActivity (×4 per slot + _L variants)
  │     │     ├── ProxyService
  │     │     ├── ProxyJobService
  │     │     └── ProxyContentProvider
  │     │
  │     └── Other components
  │           ├── ProxyBroadcastReceiver
  │           ├── DaemonService (+ inner)
  │           ├── SystemCallProvider
  │           ├── ProxyVpnService
  │           ├── InternalWebBrowser
  │           └── FileProvider
  │
  └── Native library
        └── libengine.so
              ├── JNI_OnLoad (sole export)
              ├── File/memory/signal/pthread/network/process APIs
              └── C++ filesystem support
```

---

## 8. VORTEXION Design Lessons (ADOPT)

| Snake Evidence | Lesson for VORTEXION | Status |
|---------------|---------------------|--------|
| `com.snake.App` and `com.Entry` distinct | Separate Application init from Activity lifecycle | ✅ Phase 02 (MainActivity) |
| `libapp.so` Dart snapshot separate | Treat Dart AOT as separate from native C API | ✅ Phase 01 (Dart FFI SDK) |
| Custom `Native` + `JNI_OnLoad` | Keep JNI adapter as boundary over C ABI | ✅ Phase 04 (VortexionJni.cpp) |
| P0-P3 process slots | Model slot registry + per-component adapters explicitly | ⏳ Phase 08 |
| Separate Activity/Service/JobService/Provider/Receiver | Small lifecycle adapters delegating to shared runtime | ⏳ Phase 05-07 |
| DaemonService + inner service | Background execution as own subsystem | ⏳ Phase 05 |
| SystemCallProvider (ContentProvider) | Provider as IPC/protocol surface | ⏳ Phase 03 (AIDL instead) |
| ProxyVpnService | Network interception subsystem | ⏳ Phase 09 |
| MethodUtils reflection | Reflection for adapter utilities where justified | ⚠️ Use typed contracts instead |

## 9. What Must NOT Be Assumed/Copied (REJECT/UNKNOWN)

1. **P0-P3 ≠ 4 guest instances** — manifest proves 4 process slots only. Runtime semantics unknown.
2. **JNI mapping unproven** — `libengine.so` exports `JNI_OnLoad` but exact registration to `com.snake.helper.Native` not verified.
3. **Native internals unknown** — stripped binary, no source, no disassembly analysis.
4. **VPN/permission/business logic** — app-specific, do not inherit.
5. **FlutterJNI ≠ Snake native bridge** — separate concerns.
6. **@0x7f100041 process attribute** — unresolved without resources.arsc.
7. **Exact Dart-to-native call path** — not established (platform channel vs direct native call).

---

## 10. Unresolved Questions (Need More Evidence)

| Question | Missing Evidence |
|----------|-----------------|
| What does `@0x7f100041` resolve to? | `resources.arsc` |
| What is Flutter native implementation? | `libflutter.so` |
| How does `JNI_OnLoad` register methods? | Disassembly of `JNI_OnLoad`, string/relocation analysis, runtime JNI trace |
| Which `Native` method maps to which native routine? | JNI registration mapping + call-site analysis |
| What are P0-P3 scheduling/allocation semantics? | Proxy class method-body analysis + runtime traces |
| What protocol flows through ContentProvider/Service? | Method-body/call-graph + controlled runtime traces |
| What is the complete Dart→Android→native call path? | Flutter platform-channel analysis + runtime tracing |

---

## 11. Recommended Reference Folder Layout

```
snake/reference/
  artifacts/           # original supplied artifacts (read-only)
  reports/
    SNAKE_REFERENCE_BASELINE.md
    SNAKE_MANIFEST_MAP.md      # optional deeper extraction
    SNAKE_DEX_CLASS_MAP.md    # optional deeper extraction
    SNAKE_NATIVE_PROFILE.md   # optional deeper extraction
  SHA256SUMS              # artifact identity manifest
```

**Rule:** Do not add Snake `.so` files to VORTEXION's CMake link path, Dart FFI loader candidates, Android packaging, or runtime search path.

---

## 12. Baseline Conclusion

Snake's most reusable architectural DNA:

1. **Distinct Android Application/Activity lifecycle surface** — separate Application init from Activity callbacks
2. **Flutter/Dart AOT as separate layer** — Dart application code separate from native C API
3. **Custom Java native-bridge + native library with JNI load entry** — adapter pattern over native core
4. **Android component-slot template across 4 processes** — Activity, Service, JobService, ContentProvider per slot
5. **Separate background and auxiliary component families** — DaemonService, SystemCallProvider, ProxyVpnService

This baseline is suitable as an **evidence-backed reference** for VORTEXION architecture discussions. It does NOT establish Snake's complete internal runtime design, does NOT authorize cloning, and does NOT authorize Phase 02C+ implementation.

**For VORTEXION:** Preserve existing C ABI and Dart FFI layer. Any future JNI adapter should be designed as another adapter over the existing C ABI, not as a second implementation of engine/session logic. (Design recommendation, not implementation change.)