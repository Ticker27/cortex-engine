# VORTEXION — Test Strategy and Quality Gates

## 1. Test Pyramid

1. **Static checks:** formatting, lint, compiler warnings, API/header checks
2. **Unit tests:** pure Dart/Kotlin/C++ logic
3. **Contract tests:** C ABI, AIDL DTO semantics, event schema, error mapping
4. **Integration tests:** JNI ↔ Native Core, Host ↔ Engine Binder, VFS ↔ filesystem
5. **Android instrumentation:** service lifecycle, process death, permission, app lifecycle
6. **End-to-end:** Host launches Engine, creates managed session, handles events, stops session
7. **Stress/reliability:** repeated start/stop, concurrent requests, callback teardown, storage interruption
8. **Performance:** startup latency, IPC latency, memory footprint, VFS throughput, event backlog

## 2. Test Environment Record
ทุกผล test ต้องระบุ:
- commit SHA / PR ID
- OS/host OS and toolchain versions
- Flutter, Dart, Kotlin, Gradle, AGP, NDK, CMake versions
- Android API level, emulator/device, ABI
- exact command and exit status
- test count/pass/fail/skipped
- logs/artifacts path (ไม่มี secret)

## 3. Per-Layer Expectations

### Flutter/Dart
- use-case state transitions
- platform API serialization/deserialization
- event ordering and reconnect
- disposed widget/isolate must not receive late events

### Kotlin/Android
- service bind/unbind and repeated bind
- Binder death and reconnect
- permission/caller validation
- Activity recreation/background/foreground lifecycle
- service process restart

### JNI/C++
- ABI version and invalid input
- handle lifetime/double free/stale handle
- JNI local/global reference correctness
- exception translation
- native thread attach/detach
- ASan/UBSan where supported by the chosen NDK/device configuration

### VFS
- path traversal and normalization
- quota and no-space error
- atomic write and interrupted write recovery
- metadata/filesystem mismatch reconciliation
- concurrent read/write/delete behavior

### Guest Runtime
- invalid manifest/schema
- duplicate ID/version policy
- capability denial
- start/pause/resume/stop/destroy
- guest crash/failure propagation

## 4. Phase Gates
- Phase 00: requirement/decision consistency review
- Phase 01: clean checkout build succeeds reproducibly
- Phase 02: Flutter app launches and typed Host API test passes
- Phase 03: Host binds Engine in separate process; callback and Binder death test pass
- Phase 04: JNI loads `libvcore.so` in Engine process; C ABI smoke/contract tests pass
- Phase 05: all valid/invalid lifecycle transitions and shutdown races pass
- Phase 06: VFS security, durability, quota, migration tests pass
- Phase 07: managed workload end-to-end flow passes
- Phase 08: approved process/compatibility cases pass on declared matrix
- Phase 09: threat, recovery, stress and performance thresholds meet approved budgets
- Phase 10: release/migration/rollback checklist complete

## 5. Test Quality Rules
- Test expected behavior, not internal implementation detail unless testing a contract
- Never weaken/remove an assertion simply to make a PR green
- Every bug fix adds a regression test where feasible
- Negative-path tests are mandatory for IPC/native boundaries
- No test may depend on network unless explicitly classified as an external integration test
- Flaky tests must be tracked and fixed; do not hide them with broad retries

## 6. Performance Baselines
Do not invent numeric thresholds before target devices and product constraints are agreed. Phase 00 records target device class and initial budget proposal; Phase 09 measures baseline and obtains approval for numerical thresholds. Report median and p95 where meaningful, along with sample size and device conditions.


---
