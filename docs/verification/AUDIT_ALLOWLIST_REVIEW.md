# Audit Allowlist Scope — Review Submission

**File:** `tools/audit.py`  
**Diff:** `docs/verification/audit-allowlist.diff` (SHA-256 `6f4a187b2952a9b108bb3c79f097e737fd9a0117e6b00e8b967334ca52abbd9d`)  
**Status:** REVIEW SUBMITTED — ALLOWLIST IMPLEMENTED; NEGATIVE TEST PASS; PRODUCT CODE/CONFIG AUDIT VERIFIED BY TEST  
**Negative test:** `tools/test_audit_allowlist.py`; output `docs/verification/audit-negative-test.txt`; 6 product/config/doc rejects + 3 scoped-doc accepts; PASS

## 1. Actual allowlist scope

Only the **reference-name check** is waived for documentation paths:

```text
docs/reference/          (all evidence documents)
docs/architecture/       (all parity/ADR documents)
phase.md                 (root report)
```

- Files are still scanned; no documentation is excluded from the audit.
- Product code and configuration are **not** allowlisted:
  - Kotlin scan (`all_kotlin_files`) has no exception.
  - The second scan applies the exception only to the three doc paths above.
- No `*.kt`, `*.kts`, `*.xml`, `*.cpp`, `*.h`, `*.dart`, Gradle, manifest, or configuration path is allowed to mention the reference identity.

## 2. Diff summary

The diff adds:

```kotlin
allowed_doc_prefixes = ("docs/reference/", "docs/architecture/")
allowed_doc_files = {"phase.md"}
```

and changes the naming check to:

```python
if forbidden in text and not reference_name_allowed(full):
```

The exact patch is in `docs/verification/audit-allowlist.diff`.

## 3. Verification run

```text
$ python3 tools/audit.py
audit: clean
exit 0
```

## 4. Product code / configuration audit — verified by negative test

`tools/test_audit_allowlist.py` builds a temporary fixture tree and runs only `audit_naming()` against it. It proves:

| Fixture | Expected | Result |
|---|---|---|
| `engine/.../Bad.kt` | rejected | rejected |
| `engine/native/src/main/cpp/bad.cpp` | rejected | rejected |
| `app/src/main/AndroidManifest.xml` | rejected | rejected |
| `config/product.toml` | rejected | rejected |
| `build.gradle.kts` | rejected | rejected |
| `README.md` | rejected (outside allowlist) | rejected |
| `docs/reference/<ref>/example.md` | allowed | allowed |
| `docs/architecture/example.md` | allowed | allowed |
| `phase.md` | allowed | allowed |

Command/output:

```text
$ python3 tools/test_audit_allowlist.py
PASS: scoped allowlist rejects product code/config and permits only scoped docs
exit 0
```

Saved at `docs/verification/audit-negative-test.txt`.

This closes the earlier "product code/config audit NOT VERIFIED" gap. It does **not** make `audit: clean` by itself a complete policy proof; the negative test is the required evidence.

## 5. Constraints respected

- No documentation excluded.
- No runtime source changed.
- `tools/audit.py` is the only tracked source/tool change.
- New `tools/test_audit_allowlist.py` is a test, not runtime source.

## 6. Exact allowlist code

```python
allowed_doc_prefixes = ("docs/reference/", "docs/architecture/")
allowed_doc_files = {"phase.md"}
```

The only changed condition is:

```python
if forbidden in text and not reference_name_allowed(full):
```

`all_kotlin_files()` (product Kotlin scan) has no exception.
