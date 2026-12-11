# Snake Reference Evidence — Verification Addendum

**Register:** `docs/reference/snake/EVIDENCE_REGISTER.md`  
**Register SHA-256:** `490241f7c133e91ab13a42de61629ce26d1cf575c77dcb936e8cdd96ea84069c` (verbatim copy of the handoff `01_SNAKE_REFERENCE_EVIDENCE.md`)  
**Verified:** 2026-12-10 18:14–18:42 +07:00  
**Status:** OPEN — H-01 not closed (directive 2026-12-10 21:46)

This addendum records what was independently checked before the register is treated as locked. It does not modify the register.

## 1. Input hashes

| Artifact | SHA-256 | Result |
|---|---|---|
| `SE_2.2.6.apk` (`/var/minis/attachments/uploads/`) | `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561` | **PASS** — matches register §2.1 and the installed APK on the device |
| `blutter-dart-aot-.zip` (received file) | `63abdb815b67e017deab3c2b1b87436b79bdeda574cd6d8e6c746ef9614e833e` | **MISMATCH** — master handoff §4 states `69cd67b6dad207efdfc8fca1f2aa55ed0dba4217ff8be4261cafe09a07f380b4` |
| `00_MASTER_AI_HANDOFF.md` | `d051bb604d3f4d53b72e0b4d2f03cc98c8a7df023471c909d9a31b47a754f516` | recorded |
| `02_CORTEX_SNAKE_ARCHITECTURE_ROADMAP.md` | `57bc039619a197838a730576d66aa91471dec283c1c433da9f8107da5e4d3e91` | recorded |
| `03_AI_TEAM_WORK_PROTOCOL.md` | `bc5cdb3199ea5a9c55147c7919d2f69183f4dc7004ea0c4abe481ac60a6c27df` | recorded |

## 2. Bundle contents (received zip)

- 17 entries, 472,714 uncompressed bytes
- `LINKAGE.md` SHA-256 `bf3e7e405ea5ae8278fb2529c8305050946b4132963e10345a16da3543236757`
- `VERIFICATION.txt` SHA-256 `ad13bac47080be3d414038f561a481d04e2dbabdb1ff6db1013d1d9244bd1623`
- `fragments/fragments.json` SHA-256 `8c6746d966d177bfbb388a3eb08d41ef5420e398fd8d26ab75319352aba4d93c`
- `links.csv` SHA-256 `07e937021cccf402074acbf1210c34cfa7ce361fb02e20f4c9fa3e83b67e415c`
- Internal `VERIFICATION.txt`: **45/45 PASS**
- Internal `LINKAGE.md`: 93 nodes / 136 links (111 proven, 9 strong, 15 probable, 1 candidate)

## 3. APK checks (independent of the zip)

| Check | Result |
|---|---|
| Whole-APK SHA-256 | `f8476086…96d561` — PASS |
| ZIP members / testzip | 997 / no bad member — PASS |
| `libapp.so` | `2d3577fb…a427c8` — matches F1 |
| `libengine.so` | `f5d751e6…e3be` — matches F1 |
| `libflutter.so` | `0baa710d…ee52` — matches F1 |
| `classes.dex` | `e2b1fb58…af11` — matches F1 |
| `AndroidManifest.xml` | `3471243c…40a0` — matches F1 |
| Installed APK on device (`com.snake`) | same `f8476086…96d561` — PASS |

## 4. Open discrepancies

| ID | Discrepancy | Impact | Needed decision |
|---|---|---|---|
| H-01 | **OPEN** — received artifact `63ab…` (93,748 B, 17 entries, 45/45) vs historical `69cd…` (no file). Same-file relationship unproven. | Cannot claim canonical identity; no byte-level comparison possible | Provide historical artifact, or formally accept lineage correction (submitted, not applied) |
| H-02 | `SE_2.2.6(1).apk` referenced by master is absent from attachments | Duplicate-APK claim cannot be re-verified in this session | Confirm it is intentionally absent / provide it |
| H-03 | `phase.1.1new.md` referenced by roadmap §5 is absent from repo/attachments | D1–D12 decisions cited there cannot be checked | Point to the file or treat the citation as historical |
| H-04 | Permission counts differ: register §2.3 says 184; register list yields 183 lines / 173 unique; direct parser yields 174 | Only the count method is affected, not component facts | State the canonical counting method in future evidence updates |

## 5. What remains valid

- The `SE_2.2.6.apk` identity and every APK-member hash are verified.
- The installed device artifact is the same APK.
- The internal bundle verification (45/45) and linkage summary are reproducible from the received files.
- The baseline Cortex state (branch `ea41dc3`, PR #1 open/draft, R1 APK `377945fb…`) is verified.

## 6. Rule for using this register

The register may be cited for all APK-derived facts and for the accepted bundle identity `63abdb81…`. The historical `69cd67b6…` claim remains unavailable and must not be used as the current identity. Do not upgrade any PROBABLE/CANDIDATE finding.
