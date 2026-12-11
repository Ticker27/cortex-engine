# ADR-006 — OFFICIAL REVIEW PACKAGE

**Status:** PROPOSED — PENDING FORMAL APPROVAL  
**Submitted:** 2026-12-10  
**Baseline:** ea41dc37d64b184d546a6f7c268e5b27dbc1e697  
**Composition:** Part I = full ADR-006; Part II = official review checklist and sign-off.

---

# PART I — FULL ADR-006

# ADR-006 — Host Facade and Contract V2 Compatibility

**Status:** **PROPOSED — NOT APPROVED** (do not implement; do not change to Accepted)  
**Formal review package:** `docs/architecture/ADR-006-FORMAL-REVIEW.md`  
**Official package (full ADR + checklist):** `docs/architecture/ADR-006-OFFICIAL-REVIEW-PACKAGE.md`  
**Phase:** 1A (`CORTEX-P1-CONTROL-001`)  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`

## Context

The Host currently calls Core objects directly (`CP-HOST-003`), returns untyped maps, and has no bounded provider call or request identity. The Architect approved `:engine` as the authoritative control plane (ADR-001) and fixed Contract V2: additive backward-compatible changes only, no semantic changes to existing contract. Full prototype behavioral parity is the project goal; Phase 1A is a foundation slice, not parity.

## Decision (proposed)

1. **One Host boundary:** Dart → `HostFacade` (host/android) → `EngineClient` → `content://<pkg>.engine.systemcall` → `SystemCallProvider` (`:engine`). Host UI must not import `Engine`, `PackageRepository`, `GuestLauncher`, `AppInstaller`, `Native`, or `EngineLog` for Phase 1A read operations.
2. **Typed payloads without parcel changes:** new plain-Kotlin DTOs in `engine:api` (`EngineStatus`, `PackageSummary`, `LogPage`, `EngineStatus.ServiceState`) serialized as JSON strings under **new** Bundle keys. `engine:api` stays Android-free. `ClientConfig` parcel layout is untouched.
3. **Additive wire methods (V2):** `engine.v1.status`, `engine.v1.list_packages`, `engine.v1.logs`; existing `attach`, `resolve`, `ping` unchanged.
4. **New keys only:** `engine.v1.request_id`, `engine.v1.status_json`, `engine.v1.packages_json`, `engine.v1.logs_json`; existing keys/result codes untouched.
5. **Envelope:** `KEY_RESULT_CODE` (existing `RESULT_*`) + `KEY_REQUEST_ID`; JSON carries its own `schemaVersion`. Additive JSON fields do not bump the wire version.
6. **Deadline:** `EngineClient` runs `ContentResolver.call` on a dedicated executor with a 2 s deadline and returns host-level `DEADLINE_EXCEEDED`. Limitation: Android `ContentResolver.call` has no native timeout; the worker may remain until the provider returns. This limitation must be in `HOST_API.md`.
7. **Error normalization:** null/unknown provider → `PROVIDER_UNAVAILABLE`; malformed JSON → `INTERNAL`; no silent empty success.
8. **PingBinder honesty:** all `PingBinder` registrations remain `state=stub`; never reported as working managers.
9. **Version policy:** `EngineContract.VERSION` remains 2. Any breaking change requires a separate V3 ADR.

## Alternatives considered

| Alternative | Why not chosen for Phase 1A |
|---|---|
| A. Keep direct Host→Core calls and add a thin status wrapper | Cannot prove `:engine` ownership; leaves CP-HOST-003 violation; does not create a reusable contract |
| B. Full server-side command executor including install/launch now | Violates Phase 1A scope and would entangle slot/install/native work before their phases |
| C. New AIDL/Binder service instead of the existing ContentProvider channel | Adds a second IPC mechanism and contract surface before the existing one is typed/tested |
| **D. Typed additive V2 methods over the existing provider + HostFacade** | **Proposed** — minimal, backward-compatible, testable, preserves one call path |

## Consequences

Positive: one-way Host→API→`:engine` flow; typed errors; server-owned status; Phase 2/6 can extend the same envelope.
Negative/risks: `ContentResolver.call` timeout is best-effort; old server returns unknown-method/null; both sides ship in one APK so mixed versions are not a supported deployment; new JSON schema needs version discipline.
Neutral: new docs and tests; `MainActivity` changes are host-internal, not wire-level.

## Impact on Full Behavioral Parity

- Phase 1A does **not** claim parity for any prototype call point.
- It provides the control-plane and Host boundary required by later parity phases (1B–10).
- It does not implement install/launch, slots, migration, native methods, guest lifecycle, Firebase/GMS, permissions, daemons, or VPN.
- The 42-row prototype mapping remains the coverage register; Phase 1A may close only its own rows after evidence.
- Full-parity review must verify this ADR did not remove or stub any prototype call point.

## Contract V2 Compatibility Rules

Allowed: new method names, new keys, new JSON fields, new DTOs, additive helper types.
Forbidden without V3: reorder/remove `ClientConfig` fields; change `RESULT_*` values/meanings; rename/remove existing methods; change existing payload semantics; add required fields to existing responses; reuse keys with new meaning; change `EngineBundles.isCompatible` or version handling.

## Approval

Status remains **PROPOSED**. Architect signature: ____________________  Date: __________  
Only after approval may Phase 1A implementation start, and only after H-01 closure and Contract V2 compatibility approval.


---

# PART II — OFFICIAL REVIEW CHECKLIST

# ADR-006 — Formal Review Submission

**ADR:** `docs/architecture/ADR-006-host-facade-contract.md`  
**ADR SHA-256:** `8260219a528cbbfb7576e75da521cdfae87ee251a8a6e38ca8ccf46e81f7b79a`  
**Status:** **SUBMITTED FOR FORMAL REVIEW — NOT APPROVED**  
**Submitted:** 2026-12-10  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`

## 1. Required content checklist

| Required section | Present in ADR | Note |
|---|---|---|
| Context | Yes | Host direct Core calls; no typed/bounded IPC |
| Decision | Yes | HostFacade/EngineClient, typed additive V2 methods |
| Alternatives | Yes | A direct wrapper; B full server executor; C new AIDL; D chosen provider+facade |
| Consequences | Yes | Positive, risks, limitations |
| Impact on Full Behavioral Parity | Yes | Phase 1A foundation only; no parity claim |
| Contract V2 Compatibility Rules | Yes | Allowed/forbidden lists |
| Approval block | Yes | Still unsigned |

## 2. Decision being requested

Approve the ADR-006 proposal as written:

- One Host boundary via `HostFacade` + `EngineClient`.
- Typed JSON DTOs under new Bundle keys; no `ClientConfig` parcel changes.
- Additive methods `engine.v1.status`, `engine.v1.list_packages`, `engine.v1.logs`.
- Existing `attach`, `resolve`, `ping` unchanged; VERSION stays 2.
- 2 s application-level deadline; documented `ContentResolver.call` limitation.
- Null/unknown → typed `PROVIDER_UNAVAILABLE`, never empty success.
- `PingBinder` remains explicitly `stub`.

## 3. Compatibility and evidence links

- Compatibility review: `docs/architecture/CONTRACT_V2_COMPATIBILITY.md` (submitted; not approved)
- Static test evidence: `docs/architecture/CONTRACT_V2_TEST_EVIDENCE.md` (22/22 static checks PASS; runtime NOT RUN)
- Prototype mapping: `docs/architecture/PROTOTYPE_TO_CORTEX_CALL_MAPPING.md`
- Source inventory: `docs/architecture/PROTOTYPE_SOURCE_INVENTORY.md`
- Parity requirement: `docs/architecture/PARITY_REQUIREMENT.md`

## 4. Open gates

| Gate | Status |
|---|---|
| ADR-006 approval | **PENDING** (this submission) |
| H-01 artifact identity | **OPEN** |
| Contract V2 compatibility approval | **PENDING** (static evidence submitted; runtime not run) |
| Firebase/GMS optional approach | Approved by Architect; no SDK in Phase 1A |
| Permission evidence scope | Approved by Architect; runtime evidence still NOT VERIFIED |

## 5. Reviewer questions

1. Accept JSON-string DTOs under new keys (no Parcelable in `engine:api`)?
2. Accept the 2 s application deadline with the documented no-native-timeout limitation?
3. Confirm Phase 1A is a foundation slice and does not claim full parity?
4. Confirm no branch/implementation starts until all three gates pass.

## 6. Formal approval

Architect: ______________________________  Date: __________  
Decision: [ ] Approved  [ ] Approved with changes  [ ] Rejected

**Until signed, ADR-006 remains PROPOSED.**
