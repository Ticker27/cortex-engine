# PROTOTYPE EXPECTATION CROSSWALK

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 Task 6  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Reference:** `SE_2.2.6.apk` `f8476086…96d561` (prototype), decoded manifest `manifest-full.xml` (SHA recorded below)

---

## 1. Crosswalk table

| Failure | CP | PT | Prototype evidence | Prototype-confirmed behavior | Cortex code path | Device result | Classification |
|---|---|---|---|---|---|---|---|
| D-01a background launch blocked | CP-LAUNCH-001 | PT-06 | F3: `ProxyActivity$P0` `exported=true`, `process=":p0"`; family includes 4× `ProxyPendingActivity` | Only that components exist and are exported. **PendingIntent usage UNKNOWN.** | `GuestLauncher.launch` → `startActivity` (`GuestLauncher.kt:152–154`) | `BAL_BLOCK`, `result code=102`, `isPendingIntent=false` | **Environment/framework limitation** (Android BAL) |
| D-01b false success | CP-LAUNCH-001 | PT-06 | No launch-result contract recovered | **Unknown** | `LaunchResult(true)` unconditional; no Activity verification | `launch ok=true` while activity `app=null` | **Cortex defect (reporting truthfulness)** |
| D-01c no BAL-eligible path | CP-LAUNCH-001 / missing CP | PT-06/PT-11 | `ProxyPendingActivity$P0..P3` declared | Existence only; mechanism UNKNOWN | Cortex has no PendingIntent-based launch | — | **Parity gap, expected behavior unknown** |
| D-02 ping null | CP-CTRL-001 | PT-03 | F3: `SystemCallProvider` exported; OQ-08 contract UNKNOWN | Provider exists; **method table unknown** | `SystemCallProvider.call` handles only `METHOD_RESOLVE` (`SystemCallProvider.kt:30–33`); ping exists only in `ProxyBridge` (`:70–79`) | `Result: null`; no server log | **Expected behavior unknown** (our own `METHOD_PING` has no evidence) |
| D-03 unknown method null | CP-CTRL-001 | PT-03 | AOSP default; prototype dispatch unrecovered | **Unknown** | `super.call` → null | `Result: null`, no typed error | **Expected behavior unknown**; internal inconsistency confirmed |
| D-04 managers are PingBinder stubs | CP-SERVICE-001 | PT-11 | 8 manager-like services in prototype? **Not evidenced** | Unknown | `EngineServer.start` registers `PingBinder(name)` (`:26–29`) | 8 names resolve, `result_code=0` | **Cortex stub — must not be reported as manager parity** |
| D-05 slot allocator unwired | CP-SLOT-001 | PT-07 | Slot families exist | Slot count/families yes; allocation semantics UNKNOWN | `SlotAllocatorImpl` has no production caller | launch uses caller-supplied slot | **Parity gap, expected behavior unknown** |

## 2. Classification totals

| Class | Count | IDs |
|---|---:|---|
| Prototype-confirmed behavior | 1 | component/exported facts (supporting evidence, not a failure) |
| Cortex-observed behavior | 5 | D-01a, D-01b, D-02, D-03, D-04 |
| Confirmed regression vs prototype | **0** | none provable — prototype behavior not recovered |
| Confirmed Cortex defect (self-consistency / truthfulness) | 1 | D-01b |
| Expected behavior unknown | 4 | D-01c, D-02, D-03, D-05 |
| Environment limitation | 1 | D-01a |
| Stub reported accurately (not a defect) | 1 | D-04 |

**Important:** zero items are labelled "confirmed regression" because no prototype launch/error contract was recovered. Claiming regression would require inventing prototype behavior.

## 3. Manifest facts vs Cortex (verified)

| Component | Prototype | Cortex |
|---|---|---|
| Slot activity | `exported=true`, `process=":p0"` | `exported=false`, `process=":p0"` |
| SystemCallProvider | `exported=true` | `exported=false` |
| ProxyContentProvider$P0 | `exported=true` | `exported=false` |
| PendingIntent activity family | `ProxyPendingActivity$P0..P3` | **absent** |
| `ProxyActivity$Pn_L` variant | present | present (`ProxyActivity$P0_L` etc.) |
| Slot count | 4 | 4 |

These are **parity differences**, not automatically defects: exporting components has security cost, and the Architect must decide which is required for parity.

## 4. Evidence identifiers used

| ID | Source |
|---|---|
| F3 | decoded manifest (`manifest-full.xml`, generated this session from the same APK) |
| OQ-01 | prototype MethodChannel unknown |
| OQ-06 | slot allocation/generation unknown |
| OQ-08 | `SystemCallProvider` contract unknown |
| E-01/E-02/E-07 | slot families / providers / component surface |

## 5. Explicit non-claims

- No claim that the prototype supports background launch.
- No claim that the prototype returns typed errors.
- No claim that `PingBinder` is parity.
- No claim that exported=true is required by Cortex; it is recorded as a difference.
