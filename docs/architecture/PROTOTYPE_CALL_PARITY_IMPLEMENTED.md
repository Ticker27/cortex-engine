# PROTOTYPE CALL PARITY — IMPLEMENTED & DEVICE-VERIFIED

**Date:** 2026-12-11 01:20–02:05 +07:00  
**Branch:** `feat/prototype-call-parity` (not merged)  
**Commits:** `9a82058` (wire adopt) → `c518c19` (Cortex key, audit exception dropped) → `93f2b88` (IBinder cast/import)  
**Build:** CI run `48617827880` @ `93f2b88` — **success**  
**APK:** `43ea3e334ac494c96852194b7784226f0cf4c292c9397b3bbe7424cdddfc2e08`  
**Device:** Redmi 25062RN2DA / Android 16 / SDK 36 / arm64-v8a

---

## 1. What changed (source)

| File | Change |
|---|---|
| `engine/api/.../EngineContract.kt` | wire strings replaced with the reference protocol; `KEY_CLIENT_CONFIG = "CortexEngine_client_config"` (reference name with brand only); authority suffixes `.proxy_content_provider_` and `.helper.SystemCallProvider`; legacy aliases kept in-process |
| `engine/core/.../ProxyBridge.kt` | single method `_Engine_|_init_process_`; reply is **one** key `_Engine_|_client_` → binder, no result code; failures return `null` (reference fallthrough) |
| `engine/stub/.../SystemCallProvider.kt` | method `VM`, request `_S_|_server_name_`, reply `_S_|_server_`, `IBinder` cast |
| `engine/core/.../activity/GuestLauncher.kt` | calls `_Engine_|_init_process_`; **consumes** `_Engine_|_client_` binder into `clientBinder`; success = binder present |
| `engine/stub/src/main/AndroidManifest.xml` | authorities → `${applicationId}.proxy_content_provider_N` and `${applicationId}.helper.SystemCallProvider`; providers and `ProxyActivity$Pn` exported to match reference |
| `tools/audit.py` | wire checks now assert the reference literals; the 2026-12-11 protocol exception was removed (no reference name remains in product code) |

No `engine.v1.*` string remains in product code (`rg` → none).

## 2. Wire comparison — reference vs Cortex

| Element | Reference (`com.snake`) | Cortex (`com.cortex`) | Delta |
|---|---|---|---|
| Slot method | `_Engine_|_init_process_` | `_Engine_|_init_process_` | none |
| Slot config key | `SnakeEngine_client_config` → `CortexEngine_client_config` | same shape | **brand only (per instruction)** |
| Slot reply key | `_Engine_|_client_` | `_Engine_|_client_` | none |
| Server method | `VM` | `VM` | none |
| Server request key | `_S_|_server_name_` | `_S_|_server_name_` | none |
| Server reply key | `_S_|_server_` | `_S_|_server_` | none |
| Slot authority | `<pkg>.proxy_content_provider_<n>` | `com.cortex.proxy_content_provider_<n>` | **package only** |
| Server authority | `<pkg>.helper.SystemCallProvider` | `com.cortex.helper.SystemCallProvider` | **package only** |
| Failure signal | `super.call` → null | `super.call` → null | none |

## 3. Device evidence

### 3.1 Authorities registered (only package differs)

```text
[com.cortex.proxy_content_provider_0] … [_1] … [_2] … [_3]
[com.cortex.helper.SystemCallProvider]
```

### 3.2 Server handshake — exact reference shape

```text
$ content call --uri content://com.cortex.helper.SystemCallProvider \
    --method VM --extra "_S_|_server_name_":s:package_manager
Result: Bundle[{_S_|_server_=android.os.BinderProxy@e8af1de}]

$ … --extra "_S_|_server_name_":s:nope
Result: null

server log: VM package_manager -> true / VM nope -> false
```

### 3.3 Slot bootstrap — exact reference shape, binder consumed

```text
I/Cortex.ProxyBridge: init_process com.cortex.guest -> slot 0
I/Cortex.Launcher:   init_process slot 0 -> client binder BinderProxy
I/Cortex.Instr:      guest activity instantiated: com.cortex.guest.GuestActivity
D/Cortex.Instr:      create com.cortex.guest.GuestActivity
```

### 3.4 Guest runtime after the change

| Check | Result |
|---|---|
| Guest `hello.txt` | 12 B at translated path `root/data/user/0/com.cortex.guest/files/` |
| Crash buffer | no SIGSYS, no tombstone |
| Processes | `com.cortex`, `:engine`, `:p0` alive |
| Old authority `com.cortex.engine.systemcall` | gone (`Could not find provider`) — intended |

Raw logs: `/var/minis/workspace/parity-test-2026-12-11/` (`t1-wire.txt`, `t2-init.txt`, `t3-io.txt`)

## 4. What is now at parity

| Call point | Status |
|---|---|
| CP-PROV-001/002 slot bootstrap method + reply | **PASS (device)** |
| CP-CTRL-001 server handshake (`VM`) | **PASS (device)** |
| Client binder handoff (`_Engine_|_client_`) | **PASS (device)** — consumed, not dead code |
| Authority naming | **PASS (device)** |
| Unknown service/method fallthrough | **PASS (device)** |
| CP-GUEST-001 attach chain | **PASS (device)** |
| CP-IO-001 open/write path | **PASS (device)** |
| CP-NATIVE-001 hooks 6/6 | **PASS (device)** |

## 5. Remaining parity gaps (not implemented — do not claim otherwise)

| Gap | Why it remains |
|---|---|
| Daemon Flutter channels `com.cortex.cortex_engine` / `.inner` | engine/stub module has no Flutter embedding dependency; requires build/config change |
| `ProxyPendingActivity` as the launch surface | class exists but launch still uses `ProxyActivity`; the reference's `onCreate` body is unrecovered (U-2) |
| Native slot launch (`Native.a/b(Activity,String,int,long,boolean)`) | native entry points unrecovered (12/13 fnPtr UNKNOWN) |
| `.mytext` / RWX / 44 `.init_array` | reference native mechanism not reproduced |
| `TransparentProxyActivity` behaviour | class exists; reference behaviour unrecovered |

## 6. Risk notes

1. Providers/activities are now **exported=true**, matching the reference. Anyone on the device can call `_Engine_|_init_process_` / `VM`. This is a real attack surface; the reference accepts it. Architect may want `android:permission` protection later (would be a documented deviation).
2. The reply no longer carries a result code; diagnostics moved to logcat. Consumers relying on `RESULT_*` on the wire must be updated.
3. Contract `VERSION` stays 2 but the wire strings are **not** V2-compatible with the previous Cortex build — this is a deliberate break toward the reference, on a separate branch, unmerged.

## 7. Verification status

| Item | Status |
|---|---|
| Audit | `audit: clean` |
| Build (CI) | **PASS** |
| Device wire test | **PASS** (VM + init_process + binder) |
| Guest runtime | **PASS** |
| Merged to main | **NO** |
| Runtime source on main | unchanged |
