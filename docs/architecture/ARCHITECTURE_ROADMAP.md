# Cortex Engine — Architecture & Full-Parity Roadmap

**Status:** Proposal governed by `PARITY_REQUIREMENT.md` (binding)  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Reference:** Snake Engine 2.2.6 — `com.snake` — `f8476086…96d561`  
**Rule:** cover the entire prototype system; Phase 1A remains limited to `CORTEX-P1-CONTROL-001`.

## 1. Goal

Reproduce the prototype's **verifiable behavior and capabilities** at every call point, with simpler, testable Cortex modules and Cortex branding/configuration. Not a selective adoption.

## 2. Planes and ownership

| Plane | Owner | Must not |
|---|---|---|
| Presentation (Flutter/Dart) | Host/Dart | Own runtime state or call Core directly |
| Host Adapter/Facade | Host/API | Bypass `engine:api` |
| Contract | `engine:api` | Depend on Android/Core |
| Control Plane (`:engine`) | Control/API | Be treated as process-local |
| Guest Runtime (`:pN`) | Slot/Runtime | Share mutable state across slots |
| Package/Storage | Storage | Delete/migrate without recoverable design |
| Policy/Native IO | Native IO | Infer syscall permission from headers |
| Android adapters | Stub/Platform | Contain duplicated behavior per P0–P3 class |
| Verification | QA/Minis/CI | Claim PASS without exact build/device evidence |

## 3. Phase plan (full prototype coverage)

### Phase 0 — Evidence and parity lock

**Goal:** lock evidence, mapping, call-point register, ADRs.

- Evidence register integrated (`docs/reference/snake/`).
- Prototype→Cortex mapping created with every family/component.
- Call-point register covers all Cortex entries plus `MISSING` prototype counterparts.
- Open questions and H-01 tracked.

**Gate:** every prototype component/method appears in the mapping; every Cortex call point has an owner; no invented mapping. Phase 0 stays PARTIAL while H-01 open.

### Phase 1A — Control plane and Host Facade (approved as scoped)

**Scope:** `CORTEX-P1-CONTROL-001` only — status/list/logs/service resolution, typed additive V2, HostFacade/EngineClient.
**Not:** install/launch orchestration, slots, migration, native, guest, VPN, managers.

**Gate:** status comes from `:engine`; `MainActivity` no Core imports for scoped ops; `PingBinder` labeled stub; contract tests pass.

### Phase 1B — Full command surface (prototype parity)

**Goal:** complete the Host→Engine control surface required by later phases.

- Typed requests for install/import, launch/stop, package list, logs, service resolution.
- Server-side command executor and request IDs/timeouts.
- Move remaining Host orchestration out of `MainActivity`.
- Decide error contract for every command.

**Gate:** every prototype control action that is verifiable has a typed command or an explicit UNKNOWN/product decision.

### Phase 2 — Slot ownership and Guest lifecycle parity

- Server-owned slot reservation; no caller-chosen slot.
- `GuestIdentity(package, user, slot, generation)`.
- States `FREE→RESERVED→PROCESS_STARTING→ATTACHING→READY→RUNNING→STOPPING→FREE/FAILED`.
- Provider/process/generation validation; idempotent attach; stale rejection.
- Crash/restart/reuse tests; p0–p3.

**Gate:** mapping rows for all slot/process/proxy families are `MAPPED` or explicit `UNKNOWN` with investigation; four slots work; no cross-guest contamination.

### Phase 3 — Package, storage, migration

- Install state machine; crash-safe APK/index publish.
- Package-owned ordinary/DE/external storage; removal boundaries.
- Versioned migration: inventory→copy→verify→publish; legacy retained.
- Cross-process locks.

**Gate:** no startup recursive deletion; simulated crash leaves legacy/active intact; removal scoped; tests per storage family.

### Phase 4 — Native IO policy and syscall safety

- Path semantics: absolute/relative, dirfd, `..`, symlink, component boundary.
- Align Kotlin/C++ rules; per-hook tests (`open`, `openat`, `open64`, `faccessat`, `mkdirat`, `statx`).
- Seccomp/API/OEM matrix; flag-bearing `faccessat`; `statx`; per-symbol counters.
- Readiness states separate: NativeLoaded, RulesRegistered, HooksInstalled, PolicyVerified, RuntimeReady.

**Gate:** no known blocked syscall; kernel results/errno per hook; device evidence exact commit/APK; no false "RuntimeReady".

### Phase 5 — Guest Runtime lifecycle parity

- ClassLoader/APK/lib contract; Activity instantiation; instrumentation lifecycle; Context/Resources isolation; Application lifecycle; configuration changes; process death.
- Repeated launches, crash isolation, stale generation handling.

**Gate:** guest Activity runs repeatedly; Context/resources/files correct; crash isolated; lifecycle matrix passes.

### Phase 6 — Android component and service virtualization parity

- Shared adapter contract for Activity/Service/Provider/Receiver/Job.
- Implement `InternalWebBrowser`, `FileProvider`, `TransparentProxyActivity`, `ProxyPendingActivity`, `ProxyService`, `ProxyJobService`, `ProxyBroadcastReceiver` behavior.
- Replace `PingBinder` one manager at a time; each manager has supported methods and NOT_SUPPORTED.
- Component/process/permission matrix for all 51 prototype components; product decisions for third-party Firebase/GMS surface.

**Gate:** every prototype component row is MAPPED, MISSING-with-decision, or THIRD-PARTY-with-decision; no PingBinder reported as real.

### Phase 7 — Flutter/Dart and MethodChannel parity

- Recover prototype channel name/method vocabulary/payloads (OQ-01).
- Map `_pfc/_cec/_eec` behavior to Cortex commands only with evidence.
- Stable typed Host API; Dart UI uses facade only.
- Preserve prototype input/output/return semantics where verified.

**Gate:** no invented channel contract; every mapped command has a test; UI never reports running from launch acceptance alone.

### Phase 8 — Daemon, VPN, network, external integrations

- Recover `DaemonService`/`ProxyVpnService` behavior (OQ-09).
- Foreground/background policy; per-guest or declared-shared routing.
- Network/error handling parity; external integrations per product decision.

**Gate:** each background/network feature has documented lifecycle and test, or explicit exclusion.

### Phase 9 — Native proof mechanisms and unknown closure

- Close PG-03/PG-09: 13 native methods, `.mytext`, RWX/trampoline purpose, 44 constructors.
- Decide behavioral vs implementation parity for each mechanism.
- No anti-tamper cloning without a product/security decision.

**Gate:** every remaining native UNKNOWN is closed or explicitly deferred by Architect.

### Phase 10 — Full parity verification and release

- End-to-end: install→launch→attach→guest→IO→stop→release→relaunch.
- Four slots, duplicate/mismatch, service death, guest crash, host/engine restart, upgrade/removal.
- API/device matrix; startup/latency/memory/storage.
- Release evidence bundle; rollback plan.

**Gate:** no release-critical `NOT VERIFIED`; every prototype mapping row has a final status; exact commit/APK hash in evidence.

## 4. Phase gate: parity review (all phases)

Before a phase can pass:

1. Diff `PROTOTYPE_TO_CORTEX_CALL_MAPPING.md`; no row removed.
2. Confirm no `STUB` counted as support.
3. Review all `UNKNOWN` rows; each has an investigation task or Architect decision.
4. Confirm traceability: task packet → call point → test → evidence.
5. Confirm H-01/canonical evidence status if bundle identity is cited.

## 5. Immediate sequence

1. ADR-006 approval; H-01 closure (or explicit canonical decision).
2. Phase 1A code on `ai/control/phase-1`.
3. Phase 1A device evidence.
4. Phase 1B command surface.
5. Phase 2 slot parity.
6. Continue phases 3–10.

No phase may skip the parity gate. No prototype call point may be dropped because it is difficult.
