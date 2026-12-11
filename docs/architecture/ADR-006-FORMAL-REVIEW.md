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
