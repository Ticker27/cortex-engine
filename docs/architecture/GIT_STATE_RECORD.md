# Git & Tooling State — Baseline vs This Work Cycle

**Baseline commit:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Verified:** 2026-12-10 22:06–22:15 +07:00  
**Purpose:** separate runtime-source changes from tooling/audit changes and record branch state precisely.  
**File location note:** this record lives under `docs/architecture/` so the scoped reference-name allowlist applies; it contains no product code or configuration.

## 1. Branch state

```text
$ git branch
* fix/phase-1.1-callflow-guard
  main

$ git branch -a
* fix/phase-1.1-callflow-guard
  main
  remotes/origin/HEAD -> origin/main
  remotes/origin/fix/phase-1.1-callflow-guard
  remotes/origin/main

$ git rev-parse --verify ai/control/phase-1
fatal: Needed a single revision
```

| Fact | Value |
|---|---|
| Existing local branches | `fix/phase-1.1-callflow-guard` (current), `main` |
| `ai/control/phase-1` created? | **NO** — `rev-parse --verify` fails |
| Branch created in this work cycle? | **NO** |
| Commits created in this work cycle? | **NO** |

## 2. Tracked diff — origin and classification

```text
$ git diff --stat
 tools/audit.py | 16 +++++++++++++++-
 1 file changed, 15 insertions(+), 1 deletion(-)
```

| File | Class | Origin | Authorized? |
|---|---|---|---|
| `tools/audit.py` | **TOOLING / AUDIT** — not runtime source | Changed **in this work cycle** by the Architect's scoped-allowlist instruction (2026-12-10) | Yes — Architect audit-policy decision |
| `docs/architecture/GIT_STATE_RECORD.md` | documentation | Created in this work cycle | n/a (untracked doc) |

Evidence of origin:

- `git log --oneline -3 -- tools/audit.py` shows the last committed change was `be5516b` (B5 work), i.e. the file was clean at baseline `ea41dc3`.
- The current working-tree diff adds `allowed_doc_prefixes`, `allowed_doc_files`, `reference_name_allowed()`, and the `and not reference_name_allowed(full)` guard. That is the API-allowlist change made in this cycle, not pre-existing.

## 3. Runtime source changes

```text
$ git diff --stat -- engine host samples
(empty)
```

| Class | Count |
|---|---|
| Runtime source changes (`engine/`, `host/`, `samples/`) | **0** |
| Tooling/audit changes (`tools/audit.py`) | 1 |
| New untracked test (`tools/test_audit_allowlist.py`) | 1 |

## 4. Correct statement (replaces "no source changes")

The accurate statement is:

> **No runtime source changes.** One tracked tooling change exists (`tools/audit.py`, authorized scoped allowlist). One new untracked test exists (`tools/test_audit_allowlist.py`). Documentation files are untracked. No branch, commit, push, build, or install occurred.

It is not accurate to say "no source changes at all" while a tracked diff is present.

## 5. Untracked files (docs only, no runtime impact)

```text
docs/architecture/          (16 documents)
docs/reference/snake/       (8 documents)
docs/verification/          (3 documents)
docs/phase-1.1-pre-implementation-audit.md
phase-1.1-R1-native-syscall-safety.md
phase-1.1-device-runtime-verification.md
phase.md
tools/test_audit_allowlist.py
```

## 6. Reproducible check

```text
git rev-parse --verify ai/control/phase-1   # fatal: Needed a single revision
git diff --stat -- engine host samples      # empty
git diff --stat                             # tools/audit.py only
```
