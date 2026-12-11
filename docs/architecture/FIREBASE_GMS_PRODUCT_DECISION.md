# Firebase / GMS — Product Decision Proposal

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Evidence date:** 2026-12-10  
**Status:** PROPOSAL — REQUIRES ARCHITECT PRODUCT DECISION  
**Rule:** no SDK, credential, API configuration, or endpoint may be added without evidence and approval. No prototype behavior may be removed merely because manifest evidence is thin.

## 1. Established evidence

| Item | Evidence | Status |
|---|---|---|
| Firebase/GMS/androidx components declared | F3 manifest, 11 components across 4 families | MANIFEST DECLARED |
| Runtime call path from engine/native layer | none recovered | UNVERIFIED |
| Permission literals for Firebase/GMS | not found in DEX beyond `POST_NOTIFICATIONS`, `INTERNET` | UNVERIFIED |
| Credentials/config (project id, API key, sender id) | absent from supplied evidence | UNKNOWN |

## 2. Classification (unchanged)

- **REQUIRED: NONE VERIFIED**
- **OPTIONAL: PENDING PRODUCT DECISION**
- **UNVERIFIED: RUNTIME CALL PATH NOT CONFIRMED**

## 3. Decision options

| Option | Description | Consequences | Parity effect |
|---|---|---|---|
| **A. Host-integration only (proposed)** | Cortex keeps the capability slot but does not bundle Firebase/GMS SDK in Phase 1A; host may integrate later with its own config | no credentials in repo; no runtime dependency; smaller APK | Prototype components remain in mapping as `THIRD-PARTY / DEFERRED`, not removed |
| **B. Full parity include** | Implement Firebase/GMS components and behavior | requires product config, credentials, backend, tests; larger scope | closer component parity; high maintenance cost |
| **C. Exclude with recorded decision** | Remove from Cortex scope | smallest surface | prototype behavior intentionally not reproduced; requires explicit Architect record |

## 4. Proposed decision (for approval)

**Adopt Option A for Phase 1A and until a product requirement exists:**

1. No Firebase/GMS SDK, credential, or endpoint is added to the Core Baseline.
2. All 11 components remain in `PROTOTYPE_TO_CORTEX_CALL_MAPPING.md` with status `THIRD-PARTY / UNVERIFIED`, never removed.
3. Any future inclusion requires: verified prototype behavior + product decision + approved configuration channel + tests.
4. If the Architect later chooses C, the decision is recorded here with date and scope.

## 5. What this proposal does not claim

- It does not claim Firebase/GMS is unused by the prototype.
- It does not claim the components are engine call points.
- It does not approve any SDK addition.
