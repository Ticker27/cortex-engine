# Parity Test Register

**Purpose:** link Source Inventory → Prototype Mapping → Evidence → Test.  
**Status:** PLANNED / STATIC ONLY — no build, install, or device runtime test performed.  
**Rule:** a mapping row cannot be MAPPED without a test result here; a phase gate reviews this register.

## 1. Test IDs

| Test ID | Scope | Evidence link | Test type | Status |
|---|---|---|---|---|
| PT-01 | Contract V2 protected surface (methods/keys/results/parcel order) | `CONTRACT_V2_TEST_EVIDENCE.md` | static Python | **PASS (static)** |
| PT-02 | Bundle round-trip + version mismatch + unknown method | `EVIDENCE_REGISTER.md` E-02; `CONTRACT_V2_COMPATIBILITY.md` | JVM/instrumentation | PLANNED |
| PT-03 | Status response from `:engine` (`process=com.cortex:engine`) | CP-CTRL-001; CP-HOST-003 | device/integration | PLANNED |
| PT-04 | List packages matches server index | CP-PKG-001; `packages.json` | integration/device | PLANNED |
| PT-05 | Logs page from server process | CP-STORAGE-001; EngineLog | integration/device | PLANNED |
| PT-06 | Attach positive/negative, duplicate, slot mismatch | CP-PROV-002; CP-GUEST-001; R1 report | device | PLANNED |
| PT-07 | Slot reserve/attach/ready/stop/reuse/generation | E-01; PG-05 | device/integration | PLANNED |
| PT-08 | Storage install/migration/removal crash recovery | E-07; PG-06 | unit/device | PLANNED |
| PT-09 | Native hooks per symbol, errno, deny/translate | E-03; PG-03 | native/device | PLANNED |
| PT-10 | Guest Activity/Context/ClassLoader lifecycle | R1 evidence; E-07 | device | PLANNED |
| PT-11 | Component adapters: InternalWebBrowser, FileProvider, Transparent/Pending, Service/Job/Broadcast | F3; PG-01/02/07 | device/integration | PLANNED |
| PT-12 | MethodChannel name/payload parity | F8; PG-04 | static + runtime trace | PLANNED |
| PT-13 | All 13 JNI methods declaration→registration→fnPtr→behavior | F2/F4; PG-03 | native analysis + probe | PLANNED |
| PT-14 | `.mytext`, RWX, dynamic branches, 44 init_array | F4b/F4c/F7; PG-09 | dynamic analysis/parity test | PLANNED |
| PT-15 | Firebase/GMS classification: optional/unverified behavior | F3; `FIREBASE_GMS_CLASSIFICATION.md` | product/verification | PLANNED |
| PT-16 | Permission matrix: manifest/request/check/API usage | F3; `PERMISSION_MATRIX.md` | static + device | PLANNED |
| PT-17 | Daemon/VPN/network lifecycle | F3; OQ-09 | device | PLANNED |
| PT-18 | Full parity end-to-end matrix | all PG/PT | device + release | PLANNED |
| PT-19 | Audit allowlist: product code/config rejection + scoped docs allowed | `AUDIT_ALLOWLIST_REVIEW.md`; `audit-negative-test.txt` | Python fixture test | **PASS (static)** |

## 2. Gap → test map

| Gap | Test |
|---|---|
| PG-01 InternalWebBrowser | PT-11 |
| PG-02 FileProvider | PT-11 |
| PG-03 13 native semantics | PT-13 |
| PG-04 MethodChannel | PT-12 |
| PG-05 slot generation | PT-07 |
| PG-06 storage mapping | PT-08 |
| PG-07 managers | PT-11 |
| PG-08 daemon/VPN | PT-17 |
| PG-09 dynamic mechanisms | PT-14 |
| PG-10 Firebase/GMS | PT-15/PT-16 |

## 3. Mapping → phase → test

| Mapping group | Phase | Test |
|---|---|---|
| Host/IPC rows | 1A/1B | PT-02, PT-03, PT-04, PT-05 |
| Slot/guest rows | 2/5 | PT-06, PT-07, PT-10 |
| Storage rows | 3 | PT-08 |
| Native rows | 4/9 | PT-09, PT-13, PT-14 |
| Component rows | 6 | PT-11 |
| Flutter/Dart rows | 7 | PT-12 |
| Firebase/GMS + permissions | 6/8 | PT-15, PT-16 |
| Daemon/VPN | 8 | PT-17 |
| Full parity | 10 | PT-18 |

## 4. Rules

1. Update this register whenever a mapping row changes status.
2. A test result must name commit/APK hash, command, exit code, and raw evidence.
3. `PLANNED` is not PASS.
4. PT-01 is static only; it does not prove runtime compatibility.
