#!/usr/bin/env python3
"""Validate a Cortex Engine managed workload descriptor v1 (Master §12).

Stdlib-only on purpose: CI and local runs need no extra packages.
Usage: python3 tools/validate_guest_descriptor.py guest/manifest/examples/managed-demo.json
"""
import json
import re
import sys

ALLOWED_CAPABILITIES = {
    "storage.read",
    "storage.write",
    "storage.list",
    "storage.delete",
    "events.emit",
}
ID_PATTERN = re.compile(r"^[a-z][a-z0-9_.-]{2,63}$")
VERSION_PATTERN = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+$")
REQUIRED = [
    "schema_version",
    "workload_id",
    "version",
    "entry_point",
    "capabilities",
    "storage_namespace",
]
ALLOWED_KEYS = set(REQUIRED) | {"resource_limits"}


def validate(doc) -> list[str]:
    problems: list[str] = []
    if not isinstance(doc, dict):
        return ["descriptor root must be a JSON object"]
    for key in REQUIRED:
        if key not in doc:
            problems.append(f"missing required field: {key}")
    for key in doc:
        if key not in ALLOWED_KEYS:
            problems.append(f"unknown field: {key}")
    if doc.get("schema_version") != 1:
        problems.append("schema_version must be 1")
    for field in ("workload_id", "storage_namespace"):
        value = doc.get(field)
        if value is not None and not (isinstance(value, str) and ID_PATTERN.match(value)):
            problems.append(f"{field} must match {ID_PATTERN.pattern}")
    version = doc.get("version")
    if version is not None and not (isinstance(version, str) and VERSION_PATTERN.match(version)):
        problems.append("version must be MAJOR.MINOR.PATCH")
    entry = doc.get("entry_point")
    if entry is not None and not (isinstance(entry, str) and entry):
        problems.append("entry_point must be a non-empty string")
    caps = doc.get("capabilities")
    if caps is not None:
        if not isinstance(caps, list):
            problems.append("capabilities must be an array")
        else:
            if len(set(caps)) != len(caps):
                problems.append("capabilities must not contain duplicates")
            for cap in caps:
                if cap not in ALLOWED_CAPABILITIES:
                    problems.append(f"unknown capability: {cap!r}")
    limits = doc.get("resource_limits")
    if limits is not None:
        if not isinstance(limits, dict):
            problems.append("resource_limits must be an object")
        else:
            for key in limits:
                if key not in {"max_storage_bytes", "max_sessions"}:
                    problems.append(f"unknown resource_limits field: {key}")
            for key, value in limits.items():
                if not isinstance(value, int) or isinstance(value, bool) or value < 0:
                    problems.append(f"resource_limits.{key} must be a non-negative integer")
    return problems


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print("usage: validate_guest_descriptor.py <descriptor.json>", file=sys.stderr)
        return 2
    try:
        with open(argv[1], encoding="utf-8") as fh:
            doc = json.load(fh)
    except (OSError, json.JSONDecodeError) as exc:
        print(f"FAIL {argv[1]}: {exc}")
        return 1
    problems = validate(doc)
    if problems:
        for problem in problems:
            print(f"FAIL {argv[1]}: {problem}")
        return 1
    print(f"PASS {argv[1]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
