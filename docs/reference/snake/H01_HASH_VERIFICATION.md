# H-01 — Artifact Lineage Investigation (OPEN)

**Status:** **OPEN — NO CANONICAL SELECTION** (Architect directive 2026-12-10 21:46 restates OPEN; supersedes the earlier closure note)  
**Rule:** a short hash is not an identity. Both artifacts are kept separate. No canonical selection from a shortened hash.

## 1. Status conflict record

| Directive | H-01 state | Applied? |
|---|---|---|
| Architect 2026-12-10 20:45 | CLOSED — accepted `63ab…` | superseded |
| **Architect 2026-12-10 21:46** | **OPEN — no canonical selection** | **CURRENT** |

The earlier closure documentation is retained in this file's history but is **not** the current status. No canonical claim is asserted.

## 2. Received artifact (verified as a file, not as canonical)

| Field | Value |
|---|---|
| File name | `blutter-dart-aot-.zip` |
| Size | 93,748 bytes |
| Full SHA-256 | `63abdb815b67e017deab3c2b1b87436b79bdeda574cd6d8e6c746ef9614e833e` |
| Entries | 17 |
| Uncompressed | 472,714 bytes |
| Entry manifest | `BUNDLE_INNER_MANIFEST.txt` |
| Manifest SHA-256 | `4f43cd8886cd2e2635b805b31dce2822eda7947381b3ac847026aa6b45047af2` |
| Content digest | `8c47e0d9b6b6c536579300f4a34e5be72da964bdc6e015966911f691bf09f7f9` |
| Internal verification | 45/45 PASS; `unzip -t` clean |

## 3. Historical hash claim (unverified)

| Field | Value |
|---|---|
| SHA-256 | `69cd67b6dad207efdfc8fca1f2aa55ed0dba4217ff8be4261cafe09a07f380b4` |
| File with this hash | **NOT FOUND** |
| Search scope | workspace `/var/minis`; device `/storage/emulated/0` (incl. Downloads), `/data/local/tmp`; GitHub code search; web search |
| File size | not stated in handoff |
| Relationship to received artifact | **UNPROVEN** |

## 4. Required evidence to close H-01

1. Full SHA-256 of the artifact being adopted.
2. File size.
3. Entry manifest (every entry hash).
4. Content digest.
5. Artifact lineage (how the file reached this workspace).
6. Verification result (45/45 + integrity).
7. Discrepancy record (historical vs received).

Items 1, 2, 3, 4, 6 are recorded above for the **received** artifact. Items 5 and 7 cannot be closed for the historical artifact because the file does not exist here.

## 5. Discrepancy record

```text
historical claim : 69cd67b6…80b4   (no file, no size, unverified)
received file    : 63abdb81…e833e   (93,748 B, 17 entries, 45/45 PASS)
same file?       : UNPROVEN — no byte-level comparison possible
```

No statement may claim the historical canonical artifact was recovered.

## 6. Pending decision

Evidence Lineage Correction (`H01_EVIDENCE_LINEAGE_CORRECTION_PROPOSAL.md`) is **submitted but not applied**; it remains a proposal under review, not an accepted correction.
