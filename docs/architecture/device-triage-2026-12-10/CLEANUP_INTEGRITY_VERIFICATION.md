# CLEANUP_INTEGRITY_VERIFICATION

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 Task 1  
**Verified:** 2026-12-11 00:15–00:20 +07:00  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`

---

## 1. Tracked `.cache` files — 7/7 match HEAD

| # | Path | Local SHA-256 (12) | HEAD SHA-256 (12) | Result |
|---|---|---|---|---|
| 1 | `.cache/android-35.jar` | `4566663c3876` | `4566663c3876` | **MATCH** |
| 2 | `.cache/android-stub/android/log.h` | `f28fcc57af68` | `f28fcc57af68` | **MATCH** |
| 3 | `.cache/api.jar` | `43c62ce9c122` | `43c62ce9c122` | **MATCH** |
| 4 | `.cache/core.jar` | `8f15eec83557` | `8f15eec83557` | **MATCH** |
| 5 | `.cache/engine.jar` | `1dd8cfda7d85` | `1dd8cfda7d85` | **MATCH** |
| 6 | `.cache/guest.jar` | `33b09a061892` | `33b09a061892` | **MATCH** |
| 7 | `.cache/stub.jar` | `eadfca48b61f` | `eadfca48b61f` | **MATCH** |

Command used: `git ls-files .cache` + per-file `sha256sum` vs `git show HEAD:<path> | sha256sum`.

## 2. Location check — build stub

```text
$ ls -la .cache/android-stub/android/log.h
-rw------- 1 root root 250 Dec 10 12:00 .cache/android-stub/android/log.h
```

Present, 250 bytes, hash matches HEAD. This is the stub header used when building without the NDK log header; it is **not** disposable.

## 3. Git status

```text
$ git status --porcelain | grep '\.cache'
(no output)

$ git status --porcelain | grep -c '^ ?D'
0
```

| Check | Result |
|---|---|
| `.cache` entries in `git status` | **none** |
| Tracked deletions | **0** |
| `.cache` diff | empty |

## 4. Audit re-run

```text
$ python3 tools/audit.py
audit: clean          # exit 0

$ python3 tools/test_audit_allowlist.py
PASS: scoped allowlist rejects product code/config and permits only scoped docs
```

---

## 5. Temporary Quarantine Incident — `.cache` (RESTORED)

**Recorded as an incident, not a routine cleanup.**

| Step | Detail |
|---|---|
| Action taken | `cortex-engine/.cache/` moved to `_quarantine/2026-12-10/cortex-engine/.cache` during ARCH-MINIS-DEVICE-001 cleanup |
| Wrong assumption | "compiled jar cache, regenerable from tooling" |
| Actual classification | **git-tracked directory**, 7 files, includes a build stub header |
| Detection | `git status` immediately showed 7 `D` (deleted) entries |
| Corrective action | `cp -a` restore from quarantine; byte-identical (hashes above) |
| Final state | 0 tracked deletions, `.cache` diff empty, audit clean |
| Disclosure | Recorded in `WORKSPACE_CLEANUP_REPORT.md` §2 and `GIT_STATE_AFTER_EXECUTION.md` §4 |

**Lesson for future cleanup:** classify by `git ls-files <dir>` **before** moving any directory inside the repository.

---

## 6. Active quarantine — 4 items retained

Location: `/var/minis/workspace/_quarantine/2026-12-10/`

| # | Path | Size | SHA-256 | Reason | Status |
|---|---|---:|---|---|---|
| 1 | `nettest.txt` | 9 B | `33ec885b405420ea…6bbb2` | scratch connectivity file | QUARANTINED |
| 2 | `cortex-r1-apk.zip` | 10,802,821 B | `cf591f8979b309b0…45088` | CI artifact zip, reproducible (run 48511435268) | QUARANTINED |
| 3 | `cortex-r1/` | 24,685,636 B | directory | extracted APK copies, reproducible | QUARANTINED |
| 4 | `r1-apk-lib/` | 408,964 B | directory | extracted `libcortex.so` for hashing, reproducible | QUARANTINED |

No additional files were deleted or moved in this directive.

---

## 7. Verdict

| Item | Status |
|---|---|
| `.cache` integrity | **RESTORED / VERIFIED MATCH** |
| Tracked deletions | 0 |
| Quarantine count | 4 |
| Audit | clean |
| Further cleanup this round | none performed |

All 4 quarantined items are reproducible; none is evidence required by a report (the hashes are recorded in the reports themselves).
