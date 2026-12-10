# Deliverables A–I — Correction Addendum (GitHub Record)

**Report window:** 2026-12-10 22:06–22:25 +07:00  
**Reference baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Repository:** `Ticker27/cortex-engine`  
**Purpose:** Preserve the corrections to review observations §2.1, §2.2 and §2.3 in the repository and distinguish the reported local working-tree state from the state verifiable on GitHub.

> This addendum records evidence and repository state. It is not an Architect approval, implementation authorization, or claim of full prototype parity.

## 1. Authorization and scope

At the end of the report window, authorization remained:

- ADR-006: PROPOSED — NOT APPROVED.
- H-01: OPEN — NO CANONICAL SELECTION.
- Contract V2: SUBMITTED — NOT APPROVED; static 22/22 only, runtime NOT VERIFIED.
- Firebase/GMS: PRODUCT DECISION PENDING.
- Permission runtime evidence: INCOMPLETE.
- Native JNI: 13 declarations verified; 12/13 function pointers UNKNOWN.
- Source inventory: COVERAGE NOT COMPLETE.
- Phase 1A: BLOCKED.
- `ai/control/phase-1`: NOT CREATED.
- Runtime source: NO CHANGES REPORTED for the correction window.

The correction window was document/evidence work only. This addendum does not authorize Phase 1A, runtime-source changes, Firebase/GMS integration, permission-scope reduction, or removal of any prototype call point.

## 2. Review observation §2.1 — WAKE_LOCK evidence corrected

The earlier draft incorrectly placed `WAKE_LOCK` in both the found-literal list and the zero-hit list. The corrected byte-scan result supplied in the report is:

| Permission literal | `classes.dex` | `libapp.so` | `libflutter.so` |
|---|---:|---:|---:|
| `INTERNET` | 1 | 0 | 0 |
| `POST_NOTIFICATIONS` | 1 | 0 | 0 |
| `READ_PHONE_STATE` | 1 | 0 | 0 |
| `WAKE_LOCK` | 1 | 0 | 0 |

**Correction:** `WAKE_LOCK` has one occurrence in `classes.dex` and zero occurrences in each of the two native libraries. It is not a zero-hit permission.

The report identifies the following permission/API-name strings as having zero hits in `classes.dex`, `libapp.so` and `libflutter.so`: `CAMERA`, `RECORD_AUDIO`, `LOCATION`, `CONTACTS`, `SMS`, `CALL_PHONE`, `CALENDAR`, `CALL_LOG`, `QUERY_ALL_PACKAGES`, `READ_LOGS`, `INSTALL_PACKAGES`, `DELETE_PACKAGES`, `CLEAR_APP_USER_DATA`, `MANAGE_EXTERNAL_STORAGE`, `PACKAGE_USAGE_STATS`, `BIND_APPWIDGET`, `FOREGROUND_SERVICE`, `SYSTEM_ALERT_WINDOW`, and `REQUEST_INSTALL_PACKAGES`. `WAKE_LOCK` is intentionally excluded from this zero-hit list.

The reported API-string counts are:

| API string | Count |
|---|---:|
| `checkSelfPermission` | 1 |
| `requestPermissions` | 1 |
| `checkPermission` | 2 |
| `onRequestPermissionsResult` | 4 |

These string occurrences do not establish a permission-specific runtime call path.

**Evidence constraint:** A literal in DEX is not proof of a runtime permission request, runtime permission check, or protected API usage. All four found literals remain classified as `MANIFEST DECLARED (literal present, not usage proof)`. `POST_NOTIFICATIONS` is additionally reported as granted on the inspected device; that grant is also not proof of a runtime request or API usage.

The permission evidence therefore remains **INCOMPLETE**. Runtime request/check/API-usage status remains UNKNOWN unless supported by a recovered call path and corresponding test evidence.

The report supplied these SHA-256 identifiers for the local corrected artifacts:

- `PERMISSION_RUNTIME_EVIDENCE.md`: `4ef6ada912cd9b4945b09ec1dcdd37a8e58fa4d74b58de46f003a11ea412a89e`
- `PERMISSION_MATRIX.md`: `abe3821de8e387add4283ad461ee624c348d5f5e432f32bce2cb0ca5757c071a`

These are recorded as report-provided artifact hashes; they are not represented here as Git blob SHAs or as proof that those files were already present on the GitHub remote.

## 3. Review observation §2.2 — branch state

The report's repository snapshot recorded:

| Fact | Reported value |
|---|---|
| Existing branches | `fix/phase-1.1-callflow-guard` (current), `main` |
| `ai/control/phase-1` | Not created; `git rev-parse --verify` failed |
| Branch created during the correction window | None |
| Commit created during the correction window | None |

The GitHub inspection for this handoff independently found the two pre-existing branches `main` and `fix/phase-1.1-callflow-guard`; a branch search for `ai/control/phase-1` returned no match.

The existing runtime PR is PR #1:

- PR: https://github.com/Ticker27/cortex-engine/pull/1
- Head: `fix/phase-1.1-callflow-guard`
- Head SHA: `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`
- Base: `main`
- State: OPEN / DRAFT

This documentation addendum is delivered separately on `docs/deliverables-a-i-corrections`. That delivery branch is not `ai/control/phase-1` and does not change its BLOCKED / NOT CREATED status.

## 4. Review observation §2.3 — tooling changes versus runtime changes

The report describes the local working-tree state during the correction window as:

| Class | Local report |
|---|---|
| Runtime source under `engine/`, `host/`, `samples/` | 0 changed files |
| Tracked tooling/audit | `tools/audit.py`, 15 insertions and 1 deletion |
| Untracked test | `tools/test_audit_allowlist.py` |
| Documentation | Untracked files under `docs/**` and `phase*.md` |

The reported recent history for `tools/audit.py` was:

```text
be5516b feat(b5): shell storage tree, native libs, enforced io policy
f7e817d fix(b4): swap mBase instead of calling attachBaseContext twice; in-app log view
b5701dc feat(b4): guest owns its Context — package name, resources, files dirs
```

The report also states that the local checks returned:

- `python3 tools/audit.py`: `audit: clean` (exit 0).
- `python3 tools/test_audit_allowlist.py`: PASS.
- `git diff --stat -- engine host samples`: empty.

These are **results reported from the user's local working tree**. They were not independently executed by this GitHub handoff.

### 4.1 GitHub remote reconciliation

A separate GitHub read found:

- `tools/audit.py` resolves to the same blob SHA, `e1c9de3fbdc06fd76fd537df9c59dce8006d5f0a`, on both `main` and `fix/phase-1.1-callflow-guard`.
- `tools/test_audit_allowlist.py` was not found on either remote branch.
- The three corrected permission/Git-state documents referenced above were not present on either remote branch at the time of inspection.

Therefore the local `tools/audit.py` allowlist diff and the untracked test were **not yet published on the inspected GitHub refs**. This addendum does not recreate or approximate those source files. The tooling change and test must be supplied from their exact reviewed working-tree contents before they can be included in a later CI PR.

This documentation PR changes no file under `engine/`, `host/`, `samples/`, or `tools/`.

## 5. CI reference and verification boundary

Before this documentation PR, GitHub reported a successful Actions run for the existing PR #1 head commit:

- Workflow run: https://github.com/Ticker27/cortex-engine/actions/runs/48511357223
- Run number: 42
- Conclusion: SUCCESS
- Jobs: static consistency audit; engine modules (Kotlin + native); Flutter host APK. The release-APK attachment job was skipped.

That run belongs to PR #1's existing head commit. It is **not** the CI result for this addendum and does not validate the locally reported allowlist test, which is absent from the inspected remote refs.

The CI checks for this documentation PR must be evaluated from this PR's own workflow run. No device-install or device-runtime PASS is claimed by this document.

## 6. Decisions still required from Architect

1. ADR-006 Official Review Package — APPROVE or REQUEST CHANGES.
2. H-01 — provide the historical artifact for verification, or formally approve the lineage correction.
3. Contract V2 Compatibility — APPROVE or REQUEST CHANGES, keeping static evidence separate from runtime verification.
4. Foundation Task Packet v2 — REVIEW and APPROVE.
5. Integration Inventory — REVIEW and confirm that all relevant prototype call mappings remain preserved.

## 7. Final disposition

**DOCUMENTATION CORRECTIONS RECORDED — IMPLEMENTATION AUTHORIZATION STILL BLOCKED.**

This addendum corrects the WAKE_LOCK contradiction, separates the historical branch snapshot from the later documentation-delivery branch, and distinguishes the reported local tooling diff from what is currently present on GitHub.

It does not close H-01, approve ADR-006 or Contract V2, complete permission/native evidence, authorize `ai/control/phase-1`, or establish Full Prototype Behavioral Parity.
