#!/usr/bin/env python3
"""Static consistency audit for the Cortex Engine tree (Phase 00/01 gate).

Checks the things compile steps catch late or never: contract version and
error-code alignment across C header / Kotlin / Dart, applicationId and
process declarations, AIDL <-> service method coverage, JNI registration
coverage, channel names, CMake source lists, the example guest descriptor,
and the absence of forbidden bypass patterns in shipped code.

Run from the repo root:  python3 tools/audit.py
"""
from __future__ import annotations

import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
problems: list[str] = []


def rel(path: str) -> str:
    return os.path.relpath(path, ROOT)


def read(*parts: str) -> str:
    with open(os.path.join(ROOT, *parts), encoding="utf-8") as fh:
        return fh.read()


def check(condition: bool, message: str) -> None:
    if not condition:
        problems.append(message)


REQUIRED_FILES = [
    "README.md",
    ".github/workflows/build.yml",
    "docs/00_MASTER_ARCHITECTURE.md",
    "docs/DECISIONS.md",
    "docs/PR_WORKFLOW.md",
    "docs/TEST_STRATEGY.md",
    "docs/AGENT_HANDOFF.md",
    "docs/contracts/README.md",
    "native/include/vortex/vortex_types.h",
    "native/include/vortex/vortex_api.h",
    "native/include/vortex/vortex_events.h",
    "native/src/core/vortex_core.cpp",
    "native/jni/vortex_jni.cpp",
    "native/tests/unit/test_vortex_core.cpp",
    "native/CMakeLists.txt",
    "apps/host/pubspec.yaml",
    "apps/host/lib/main.dart",
    "apps/host/lib/features/engine/engine_client.dart",
    "apps/host/lib/features/engine/engine_screen.dart",
    "apps/host/android/app/build.gradle.kts",
    "apps/host/android/app/src/main/AndroidManifest.xml",
    "apps/host/android/app/src/main/kotlin/com/cortex/MainActivity.kt",
    "apps/host/android/app/src/main/kotlin/com/cortex/engine/VortexEngineService.kt",
    "apps/host/android/app/src/main/kotlin/com/cortex/engine/EngineClient.kt",
    "apps/host/android/app/src/main/kotlin/com/cortex/engine/NativeEngine.kt",
    "apps/host/android/app/src/main/kotlin/com/cortex/engine/EventQueue.kt",
    "apps/host/android/app/src/test/java/com/cortex/engine/EventQueueTest.kt",
    "apps/host/android/app/src/main/kotlin/com/cortex/engine/SessionFileStore.kt",
    "apps/host/android/app/src/test/java/com/cortex/engine/SessionFileStoreTest.kt",
    "apps/host/android/app/src/main/aidl/com/cortex/engine/IVortexEngineService.aidl",
    "apps/host/android/app/src/main/aidl/com/cortex/engine/IVortexEventCallback.aidl",
    "guest/manifest/vortex-workload.schema.json",
    "guest/manifest/examples/managed-demo.json",
    "storage/schema/vfs-metadata.schema.json",
    "tools/validate_guest_descriptor.py",
    "tools/test/run_native_tests.sh",
    "tools/build/build_host_apk.sh",
]

EXPECTED_APP_ID = "com.cortex"
EXPECTED_CHANNELS = {"com.cortex/engine", "com.cortex/events"}


def audit_required() -> None:
    for path in REQUIRED_FILES:
        check(os.path.isfile(os.path.join(ROOT, path)), f"missing file: {path}")


def audit_versions_and_errors() -> None:
    header = read("native", "include", "vortex", "vortex_types.h")
    api = re.search(r"#define VORTEX_API_VERSION (\d+)u", header)
    proto = re.search(r"#define VORTEX_PROTOCOL_VERSION (\d+)u", header)
    check(api is not None and api.group(1) == "1", "C ABI version must be 1")
    check(proto is not None and proto.group(1) == "1", "protocol version must be 1")

    errors_header = {
        m.group(1)
        for m in re.finditer(r"VORTEX_ERROR_(\w+) =", header)
    }
    if "VORTEX_OK =" in header:
        errors_header.add("OK")
    check(len(errors_header) == 9, f"expected 9 C ABI error codes, found {len(errors_header)}")

    kotlin_protocol = read(
        "apps/host/android/app/src/main/kotlin/com/cortex/engine/VortexProtocol.kt"
    )
    check("const val PROTOCOL_VERSION = 1" in kotlin_protocol, "Kotlin PROTOCOL_VERSION != 1")
    check("const val API_VERSION = 1" in kotlin_protocol, "Kotlin API_VERSION != 1")
    check("const val CAPABILITIES = 0b111" in kotlin_protocol, "Kotlin CAPABILITIES != 0b111")
    errors_kotlin = set(re.findall(r'-> "(\w+)"', kotlin_protocol)) - {"UNKNOWN($code)"}
    errors_kotlin = {e for e in errors_kotlin if e.isupper()}
    check(errors_kotlin == errors_header,
          f"Kotlin error names {sorted(errors_kotlin)} != C header {sorted(errors_header)}")

    dart_client = read("apps/host/lib/features/engine/engine_client.dart")
    check("const int kVortexProtocolVersion = 1;" in dart_client,
          "Dart protocol version != 1")
    check("0x1 | 0x2 | 0x4" in dart_client, "Dart capability bits drifted from contract")
    errors_dart = {
        m.group(2)
        for m in re.finditer(r"(\d+): '(\w+)',", dart_client)
        if m.group(2).isupper()
    }
    check(errors_dart == errors_header,
          f"Dart error names {sorted(errors_dart)} != C header {sorted(errors_header)}")


def audit_android() -> None:
    gradle = read("apps/host/android/app/build.gradle.kts")
    check(f'applicationId = "{EXPECTED_APP_ID}"' in gradle, "applicationId drifted")
    check(f'namespace = "{EXPECTED_APP_ID}"' in gradle, "namespace drifted")
    check("minSdk = 28" in gradle, "minSdk must stay 28 (ADR-008 proposed)")
    check("targetSdk = 35" in gradle, "targetSdk must stay 35 (ADR-008 proposed)")
    check("compileSdk = 35" in gradle, "compileSdk must stay 35")
    check("../../../../native/CMakeLists.txt" in gradle, "externalNativeBuild must point at repo native/")
    check("aidl = true" in gradle, "AIDL build feature must be enabled")

    manifest = read("apps/host/android/app/src/main/AndroidManifest.xml")
    check('android:process=":engine"' in manifest, "Engine Service must run in :engine process")
    check(".engine.VortexEngineService" in manifest, "Engine Service missing from manifest")
    check(".MainActivity" in manifest, "MainActivity missing from manifest")

    pubspec = read("apps/host/pubspec.yaml")
    check("name: cortex_engine" in pubspec, "pubspec name drifted")


def audit_aidl_jni_channels() -> None:
    aidl = read(
        "apps/host/android/app/src/main/aidl/com/cortex/engine/IVortexEngineService.aidl"
    )
    service = read(
        "apps/host/android/app/src/main/kotlin/com/cortex/engine/VortexEngineService.kt"
    )
    methods = re.findall(r"^\s+\w+(?:<\w+>)?\s+(\w+)\s*\(", aidl, re.M)
    check(len(methods) >= 14, f"AIDL should declare >=14 methods, found {len(methods)}")
    for method in methods:
        check(f"fun {method}(" in service, f"AIDL method {method} not implemented in VortexEngineService")

    jni = read("native/jni/vortex_jni.cpp")
    kotlin_native = read(
        "apps/host/android/app/src/main/kotlin/com/cortex/engine/NativeEngine.kt"
    )
    registered = re.findall(r'\{"(\w+)",\s*"', jni)
    check(len(registered) >= 10, f"JNI RegisterNatives table too small: {len(registered)}")
    for name in registered:
        check(f"external fun {name}(" in kotlin_native, f"JNI method {name} missing in NativeEngine.kt")
    declared = re.findall(r"external fun (\w+)\(", kotlin_native)
    for name in declared:
        check(name in registered, f"NativeEngine.{name} not registered in JNI_OnLoad")

    main_activity = read(
        "apps/host/android/app/src/main/kotlin/com/cortex/MainActivity.kt"
    )
    dart_client = read("apps/host/lib/features/engine/engine_client.dart")
    for channel in EXPECTED_CHANNELS:
        check(channel in main_activity, f"Kotlin missing channel {channel}")
        check(channel in dart_client, f"Dart missing channel {channel}")


def audit_native_and_guest() -> None:
    cmake = read("native", "CMakeLists.txt")
    check("src/core/vortex_core.cpp" in cmake, "CMake must build vortex_core.cpp")
    check("jni/vortex_jni.cpp" in cmake, "CMake must add JNI sources on Android")

    proc = subprocess.run(
        [sys.executable, "tools/validate_guest_descriptor.py",
         "guest/manifest/examples/managed-demo.json"],
        cwd=ROOT, capture_output=True, text=True, check=False,
    )
    check(proc.returncode == 0, f"example guest descriptor invalid: {proc.stdout.strip()} {proc.stderr.strip()}")


FORBIDDEN = [
    "setHiddenApiExemption",
    "VMRuntime",
    "DexClassLoader",
]


def audit_forbidden_patterns() -> None:
    code_roots = [
        os.path.join(ROOT, "apps"),
        os.path.join(ROOT, "native"),
        os.path.join(ROOT, "guest"),
    ]
    suffixes = (".kt", ".cpp", ".h", ".dart", ".aidl")
    for base in code_roots:
        for dirpath, dirs, files in os.walk(base):
            dirs[:] = [d for d in dirs if d not in {"build", ".dart_tool"}]
            for name in files:
                if not name.endswith(suffixes):
                    continue
                path = os.path.join(dirpath, name)
                with open(path, encoding="utf-8", errors="ignore") as fh:
                    text = fh.read()
                for token in FORBIDDEN:
                    check(token not in text, f"forbidden pattern {token!r} in {rel(path)}")


def audit_workflow() -> None:
    workflow = read(".github", "workflows", "build.yml")
    for token in ("upload-artifact", "cortex-engine-apk", "refs/tags/v", "tools/audit.py",
                  "run_native_tests.sh", "assembleDebug", "lib/arm64-v8a/libvcore.so"):
        check(token in workflow, f"workflow missing {token!r}")


def main() -> int:
    for fn in (audit_required, audit_versions_and_errors, audit_android,
               audit_aidl_jni_channels, audit_native_and_guest,
               audit_forbidden_patterns, audit_workflow):
        try:
            fn()
        except OSError as exc:
            problems.append(f"{fn.__name__}: {exc}")
    if problems:
        print(f"AUDIT FAIL ({len(problems)} problems):")
        for problem in problems:
            print(f"  - {problem}")
        return 1
    print("AUDIT PASS")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
