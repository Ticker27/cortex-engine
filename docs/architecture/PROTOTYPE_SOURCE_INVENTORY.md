# Prototype Source Inventory & Mapping Coverage

**Status:** Inventory created; coverage is **NOT COMPLETE**  
**Rule:** a mapping row count is not proof of coverage. Every item below must have a disposition (MAPPED / PARTIAL / STUB / MISSING / UNKNOWN / ALLOWED-CHANGE / THIRD-PARTY) before Phase 0 can pass.  
**Evidence:** F1–F8, `LINKAGE.md`, `VERIFICATION.txt`, H-01 addendum.

## 1. Source inventory

| Category | Count / identity | Evidence |
|---|---|---|
| APK | 1 file, 31,456,198 B, SHA-256 `f8476086…96d561` | F1, H-01 |
| ZIP members | 997 | F1 |
| Native libraries | 3 (`libapp.so`, `libengine.so`, `libflutter.so`) | F1/F4/F5/F6 |
| DEX | 1 (`classes.dex`, 3,881,048 B) | F1/F2 |
| Android components | **51** | F3 |
| Custom JNI declarations | **13** (11 `Native`, 2 `flagger`) | F2 |
| FlutterJNI native declarations | **41** | F2/F6 |
| RegisterNatives sites | **3** (n=1,2,10) | F4/F4d |
| MethodCall closures | **3** (`_pfc`, `_cec`, `_eec`) | F8 |
| `.init_array` entries | **44** | F4/F7 |
| RWX mmap sites | **2** in JNI_OnLoad; 10 Ghidra-decompiled mmap calls | F4c/F7 |
| `.mytext` sections | **1** (244 B) | F4b |
| Permission declarations | **184** heading count; 183 listed / 173 unique (parser variance) | F3 |
| Analysis bundle files | **17** | bundle manifest |
| Linkage graph | **93 nodes / 136 links** (111 proven, 9 strong, 15 probable, 1 candidate) | LINKAGE |
| Verification checks | **45/45 PASS** | VERIFICATION |

## 2. 51 components by family

| Family | Members | Count |
|---|---|---|
| Host entry/application | `com.Entry`, `com.snake.App` | 2 |
| System bootstrap | `SystemCallProvider` | 1 |
| Proxy activities | `ProxyActivity`, `$P0..P3`, `$P0_L..P3_L` | 9 |
| Transparent activities | `TransparentProxyActivity$P0..P3` | 4 |
| Pending activities | `ProxyPendingActivity$P0..P3` | 4 |
| Proxy services | `ProxyService$P0..P3` | 4 |
| Proxy jobs | `ProxyJobService$P0..P3` | 4 |
| Proxy providers | `ProxyContentProvider$P0..P3` | 4 |
| Daemon | `DaemonService`, `DaemonService$DaemonInnerService` | 2 |
| VPN | `ProxyVpnService` | 1 |
| Broadcast | `ProxyBroadcastReceiver` | 1 |
| Browser | `InternalWebBrowser` | 1 |
| File providers | `com.snake.helper.FileProvider`, `androidx.core.content.FileProvider` | 2 |
| Firebase | `FirebaseInstanceIdReceiver`, `FirebaseMessagingService`, `ComponentDiscoveryService`, `FirebaseInitProvider` | 4 |
| GMS/measurement | `AppMeasurementReceiver`, `AppMeasurementService`, `AppMeasurementJobService`, `GoogleApiActivity` | 4 |
| GMS transport | `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver` | 3 |
| AndroidX startup/profile | `InitializationProvider`, `ProfileInstallReceiver` | 2 |
| **Total** | | **51** |

## 3. Coverage matrix

| Category | Source items | Mapping/inventory coverage | Complete? |
|---|---|---|---|
| Android components | 51 | 19 family rows; all names listed; individual disposition not a separate row | **PARTIAL** |
| Custom JNI | 13 | 1 mapping row + `NATIVE_PARITY_INVESTIGATION.md` 13 rows, all UNKNOWN | **PARTIAL (semantics UNKNOWN)** |
| FlutterJNI | 41 | 1 family row; no per-method disposition | **NOT COMPLETE** |
| MethodChannel closures | 3 | 1 mapping row; channel UNKNOWN | **NOT COMPLETE** |
| RegisterNatives sites | 3 | 1 mapping row + native doc | **PARTIAL** |
| `.init_array` | 44 | 1 group row; no per-entry disposition | **NOT COMPLETE** |
| Permissions | 184 | `PERMISSION_MATRIX.md` 22 capability-relevant rows | **NOT COMPLETE** |
| Firebase/GMS | 11 | `FIREBASE_GMS_CLASSIFICATION.md` families; all Unverified/Optional | **PARTIAL** |
| Native libs/dex/zip identity | 3+1+997 | F1 hashes match APK | **COMPLETE (identity only)** |
| Analysis bundle files | 17 | inner manifest hashes | **COMPLETE (identity only)** |

## 4. Explicit correction

The earlier "42 mapping rows" figure is the number of **mapping rows created**, not proof that all prototype call points are covered. Many rows are PARTIAL/STUB/UNKNOWN, and some categories (FlutterJNI 41, init_array 44, permissions 184) do not yet have per-item dispositions. Phase 0 remains **PARTIAL**; full coverage requires expanding the mapping/inventory per item.

## 5. Phase gate for coverage

Test linkage: `PARITY_TEST_REGISTER.md` (PT-01…PT-18; gap→test map).

Before any phase claims parity:

1. Every source item has one disposition and a pointer to a test or investigation.
2. No `MISSING` item lacks an Architect decision.
3. No `UNKNOWN` is silently implemented.
4. The mapping diff since the last phase is reviewed; counts must be reconciled against this inventory.
5. A phase cannot pass on row count alone.
