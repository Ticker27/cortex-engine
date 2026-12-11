# Cortex Engine — Full Prototype Behavioral Parity Requirement

**Issued by:** Architect, 2026-12-10  
**Status:** BINDING project requirement (supersedes any earlier "selective adoption" interpretation)  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Reference:** Snake Engine 2.2.6, `com.snake`, APK SHA-256 `f8476086…96d561`

## 1. Scope

Cortex Engine must reproduce the **verifiable behavior and capabilities** of Snake Engine 2.2.6 at every call point, connection point, and proof-of-prototype mechanism — not merely share similar concepts. Every prototype call point must be mapped to a Cortex owner, contract, test, and phase.

This requirement governs review of:

- `docs/reference/snake/EVIDENCE_REGISTER.md`
- `docs/architecture/CALL_POINT_REGISTER.md`
- `docs/architecture/PROTOTYPE_TO_CORTEX_CALL_MAPPING.md`
- `docs/architecture/ARCHITECTURE_ROADMAP.md`
- `docs/architecture/PHASE1_TASK_PACKET.md`

## 2. Must preserve

1. Call flow and call sequence.
2. JNI / Native / Dart / Flutter communication paths.
3. Android components and IPC entry points.
4. Contract, input, output, and return semantics.
5. Runtime, lifecycle, and state transitions.
6. Storage, network, and error handling.
7. Behavior derived from every verified call point.

## 3. Allowed changes (only these)

- Reduce source-code complexity.
- Improve module boundaries and reduce coupling.
- Change brand, package, and product identity.
- Change endpoints, domains, and administrator contact channels.
- Improve internal implementation without losing preserved behavior.

## 4. Evidence rules

- No guessing. Every row must cite an evidence ID (E-xx / F-x / device log) or be marked **UNKNOWN**.
- **UNKNOWN** behavior is not implemented by invention; it gets an investigation task and a stop condition.
- A class/string/manifest name is not runtime proof.
- A placeholder must be labeled **STUB** and never reported as working support.
- No prototype call point may be dropped because it is difficult or complex.
- Internal mechanism may differ (e.g. no RWX trampolines) only if behavior is preserved and the deviation is recorded; "mechanism parity vs behavior parity" is decided per item by the Architect.

## 5. Definition of success

Cortex exhibits the prototype's behavior and capabilities at every verifiable point, with a simpler, testable architecture and Cortex branding/configuration. A phase cannot pass if:

- a prototype call point is missing from the mapping;
- an UNKNOWN is silently converted into an implementation;
- a STUB is reported as a manager/feature;
- a release-critical path has no device or contract evidence.

## 6. Mandatory artifacts

1. **Prototype-to-Cortex Call Mapping** — every prototype entry point → Cortex module → status → phase → test.
2. **Call-point register** — every Cortex entry point, including missing ones marked `MISSING`.
3. **Roadmap** — covers all prototype families through the final parity phase, not only Phase 1A.
4. **Parity gate per phase** — mapping completeness, no unlabeled stubs, UNKNOWN list reviewed.
5. **Source inventory** — `PROTOTYPE_SOURCE_INVENTORY.md` enumerates the prototype items; mapping row count is not coverage proof.
6. **Test register** — `PARITY_TEST_REGISTER.md` links every gap/phase to a test ID; PLANNED is not PASS.

## 6a. Coverage governance (Architect decision G)

- The 42 mapping rows are **completed rows only**; they do not prove that every prototype call point is covered.
- Coverage is checked against the Source Inventory: 51 components, 13 custom JNI, 41 FlutterJNI, 3 RegisterNatives sites, 3 MethodCall closures, 44 `.init_array`, 184 permission declarations.
- Every phase must review mapping + evidence + test + parity gate.
- No merge to `main` without Architect approval.

## 7. Current known gaps (summary)

- Prototype `InternalWebBrowser` and `FileProvider` have no Cortex counterparts.
- 13 custom native methods have no semantic mapping; 11 + 2 purposes are UNKNOWN.
- Prototype MethodChannel name(s) and payloads are UNKNOWN; Cortex's `cortex/engine` is not proven equivalent.
- Slot allocation/release/generation semantics are UNKNOWN; Cortex allocator is not wired.
- Prototype storage paths and install/uninstall semantics are UNKNOWN.
- `DaemonService`/`ProxyVpnService` behavior is UNKNOWN.
- Firebase/GMS/third-party component surface is present in the prototype but is not an engine call point; product decision needed.
- `PingBinder` is a STUB and cannot be counted as service parity.

These gaps are tracked in `PROTOTYPE_TO_CORTEX_CALL_MAPPING.md` and `docs/reference/snake/OPEN_QUESTIONS.md`.
