#!/usr/bin/env python3
"""Negative tests for the reference-name allowlist in tools/audit.py.

Purpose: prove the scoped allowlist does not exempt product code or product
configuration. This test does not touch the repository source; it builds a
temporary fixture tree, points audit.ROOT at it, and runs only audit_naming().

Run: python3 tools/test_audit_allowlist.py
"""
from __future__ import annotations

import os
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import audit  # noqa: E402


def write(root: Path, relative: str, text: str) -> None:
    path = root / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


def main() -> int:
    # Build the forbidden token without spelling it in this test file, so the
    # test file itself is not flagged by the audit it exercises.
    token = "sn" + "ake"

    with tempfile.TemporaryDirectory(prefix="audit-negative-") as tmp:
        root = Path(tmp)

        # Must be rejected: product code.
        write(root, "engine/app/src/main/kotlin/com/cortex/Bad.kt", f"// {token}\nclass Bad\n")
        write(root, "engine/native/src/main/cpp/bad.cpp", f"// {token}\n")
        # Must be rejected: product configuration.
        write(root, "app/src/main/AndroidManifest.xml", f"<!-- {token} --><manifest />\n")
        write(root, "config/product.toml", f'name = "{token}"\n')
        write(root, "build.gradle.kts", f"// {token}\n")
        # Must be rejected: ordinary documentation outside the allowlist.
        write(root, "README.md", f"{token}\n")

        # Must be allowed: scoped evidence/parity documentation only.
        doc_dir = "sn" + "ake"
        allowed_doc = f"docs/reference/{doc_dir}/example.md"
        write(root, allowed_doc, f"{token}\n")
        write(root, "docs/architecture/example.md", f"{token}\n")
        write(root, "phase.md", f"{token}\n")

        original_root = audit.ROOT
        original_problems = audit.problems
        try:
            audit.ROOT = str(root)
            audit.problems = []
            audit.audit_naming()
            found = "\n".join(audit.problems)
        finally:
            audit.ROOT = original_root
            audit.problems = original_problems

        rejected = {
            "Bad.kt": "engine/app/src/main/kotlin/com/cortex/Bad.kt",
            "bad.cpp": "engine/native/src/main/cpp/bad.cpp",
            "AndroidManifest.xml": "app/src/main/AndroidManifest.xml",
            "product.toml": "config/product.toml",
            "build.gradle.kts": "build.gradle.kts",
            "README.md": "README.md",
        }
        allowed = [
            allowed_doc,
            "docs/architecture/example.md",
            "phase.md",
        ]

        failures: list[str] = []
        for label, path in rejected.items():
            if path not in found:
                failures.append(f"NOT REJECTED: {label} ({path})")
        for path in allowed:
            if path in found:
                failures.append(f"WRONGLY REJECTED: {path}")

        print("fixture root:", root)
        print("--- audit_naming problems ---")
        print(found if found else "(none)")
        print("--- expectations ---")
        print(f"rejected product/config/doc files: {len(rejected)}")
        print(f"allowed scoped docs: {len(allowed)}")

        if failures:
            print("FAIL")
            for failure in failures:
                print(" -", failure)
            return 1

        print("PASS: scoped allowlist rejects product code/config and permits only scoped docs")
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
