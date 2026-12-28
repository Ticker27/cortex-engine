#!/usr/bin/env python3
"""Static consistency audit for the engine tree.

Checks the things Gradle will not catch until runtime: manifest class names
(including nested classes), module paths, slot count, authority prefixes, JNI
registration tables, CMake source lists, and the Flutter channel contract.

Run from the repo root:  python3 tools/audit.py
"""
from __future__ import annotations

import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ANDROID = "{http://schemas.android.com/apk/res/android}"
problems: list[str] = []


def rel(path: str) -> str:
    return os.path.relpath(path, ROOT)


def kotlin_files(root: str | None = None):
    base = root or os.path.join(ROOT, "engine")
    for dirpath, _, files in os.walk(base):
        if os.sep + "build" + os.sep in dirpath or ".git" in dirpath:
            continue
        for f in files:
            if f.endswith(".kt"):
                yield os.path.join(dirpath, f)


def read(path: str) -> str:
    return open(path, encoding="utf-8").read()


def find_kt(package: str, simple_name: str) -> str | None:
    for path in kotlin_files():
        text = read(path)
        if re.search(rf"^package\s+{re.escape(package)}\s*$", text, re.M) and re.search(
            rf"(class|object|interface)\s+{re.escape(simple_name)}\b", text
        ):
            return path
    return None


# ------------------------------------------------------------------ imports ---
def all_kotlin_files():
    for dirpath, _, files in os.walk(ROOT):
        if os.sep + "build" + os.sep in dirpath or ".git" in dirpath:
            continue
        for f in files:
            if f.endswith(".kt"):
                yield os.path.join(dirpath, f)


def kotlin_package_index() -> dict[str, set[str]]:
    """package -> declared top-level type names, from the engine tree."""
    index: dict[str, set[str]] = {}
    for path in kotlin_files(os.path.join(ROOT, "engine")):
        text = read(path)
        pkg = re.search(r"^package\s+([\w.]+)", text, re.M)
        if not pkg:
            continue
        declared = set(re.findall(
            r"^(?:abstract\s+|open\s+|data\s+|sealed\s+|enum\s+|final\s+)*"
            r"(?:class|object|interface)\s+(\w+)",
            text, re.M))
        index.setdefault(pkg.group(1), set()).update(declared)
    return index


def audit_kotlin_imports() -> None:
    """
    Resolve every `com.cortex.engine.*` import against the engine sources.

    Host sources are scanned too: a stale import that only breaks the app module
    must fail here, not in the release build.
    """
    index = kotlin_package_index()
    for path in all_kotlin_files():
        text = read(path)
        for imp in re.findall(r"^import\s+(com\.cortex\.engine\.[\w.]+)\s*$", text, re.M):
            pkg, _, simple = imp.rpartition(".")
            if simple == "*":
                if pkg not in index:
                    problems.append(f"{rel(path)}: unknown package {pkg}")
                continue
            if simple not in index.get(pkg, set()):
                problems.append(f"{rel(path)}: unresolved import {imp}")


# ---------------------------------------------------------------- manifest ---
def manifest_path() -> str:
    return os.path.join(ROOT, "engine/stub/src/main/AndroidManifest.xml")


def audit_manifest() -> None:
    path = manifest_path()
    if not os.path.exists(path):
        problems.append("engine/stub manifest is missing")
        return

    text = read(path)
    app = ET.parse(path).getroot().find("application")
    if app is None:
        problems.append("manifest has no <application>")
        return

    processes: set[str] = set()
    for tag in ("activity", "service", "provider", "receiver"):
        for node in app.findall(tag):
            name = node.get(ANDROID + "name")
            if not name:
                problems.append(f"<{tag}> without android:name")
                continue
            if name.startswith("."):
                problems.append(f"<{tag} {name}> must use a fully qualified name")
                continue

            pkg, _, simple = name.rpartition(".")
            outer, _, inner = simple.partition("$")
            source = find_kt(pkg, outer)
            if source is None:
                problems.append(f"manifest component without source: {name}")
            elif inner and not re.search(rf"class\s+{re.escape(inner)}\b", read(source)):
                problems.append(f"{name}: nested class not declared in {rel(source)}")

            process = node.get(ANDROID + "process")
            if process:
                processes.add(process)

    slot_processes = {p for p in processes if re.fullmatch(r":p\d+", p)}
    declared_slots = len(slot_processes)

    engine = read(os.path.join(ROOT, "engine/core/src/main/kotlin/com/cortex/engine/core/Engine.kt"))
    match = re.search(r"SLOT_COUNT\s*=\s*(\d+)", engine)
    if match is None:
        problems.append("Engine.SLOT_COUNT not found")
    elif int(match.group(1)) != declared_slots:
        problems.append(
            f"slot mismatch: Engine.SLOT_COUNT={match.group(1)} but manifest declares {declared_slots}"
        )

    for i in range(declared_slots):
        for cls in (
            f"ProxyActivity$P{i}",
            f"ProxyActivity$P{i}_L",
            f"TransparentProxyActivity$P{i}",
            f"ProxyPendingActivity$P{i}",
            f"ProxyService$P{i}",
            f"ProxyJobService$P{i}",
            f"ProxyContentProvider$P{i}",
        ):
            if cls not in text:
                problems.append(f"manifest is missing {cls}")

    contract = read(
        os.path.join(ROOT, "engine/api/src/main/kotlin/com/cortex/engine/api/EngineContract.kt")
    )
    suffix = re.search(r'PROXY_AUTHORITY_SUFFIX[^"]*"([^"]+)"', contract)
    if suffix is None:
        problems.append("EngineContract.PROXY_AUTHORITY_SUFFIX not found")
    else:
        for i in range(declared_slots):
            expected = '${applicationId}' + suffix.group(1) + str(i)
            if f'android:authorities="{expected}"' not in text:
                problems.append(f"manifest authority for slot {i} must be {expected}")
    if "${applicationId}" not in text:
        problems.append("stub manifest authorities must be namespaced with ${applicationId}")

    stub_dir = os.path.join(ROOT, "engine/stub/src/main/kotlin/com/cortex/engine/stub")
    for name in sorted(os.listdir(stub_dir)):
        if not name.endswith(".kt"):
            continue
        for cls in re.findall(r"^(?:abstract\s+)?class\s+(\w+)", read(os.path.join(stub_dir, name)), re.M):
            if f"com.cortex.engine.stub.{cls}" not in text:
                problems.append(f"stub class never declared in manifest: {cls} ({name})")


# ------------------------------------------------------------------ gradle ---
def catalog_plugin_aliases() -> set[str]:
    path = os.path.join(ROOT, "gradle/libs.versions.toml")
    if not os.path.exists(path):
        return set()
    text = read(path)
    plugins_section = text.split("[plugins]", 1)[-1]
    return set(re.findall(r"^([\w-]+)\s*=\s*\{\s*id\s*=", plugins_section, re.M))


def audit_gradle() -> None:
    for settings_file in ("settings.gradle.kts", "host/android/settings.gradle.kts"):
        path = os.path.join(ROOT, settings_file)
        if not os.path.exists(path):
            problems.append(f"{settings_file} missing")
            continue
        text = read(path)
        base = os.path.dirname(path)

        for match in re.finditer(r'projectDir\s*=\s*file\("([^"]+)"\)', text):
            target = os.path.normpath(os.path.join(base, match.group(1)))
            if not os.path.isdir(target):
                problems.append(f"{settings_file}: projectDir does not exist: {match.group(1)}")

        for match in re.finditer(r'from\(files\("([^"]+)"\)\)', text):
            target = os.path.normpath(os.path.join(base, match.group(1)))
            if not os.path.exists(target):
                problems.append(f"{settings_file}: version catalog missing: {match.group(1)}")

    for module in ("engine/api", "engine/core", "engine/native", "engine/stub", "host/android/app"):
        if not os.path.exists(os.path.join(ROOT, module, "build.gradle.kts")):
            problems.append(f"{module}/build.gradle.kts missing")

    native_build = read(os.path.join(ROOT, "engine/native/build.gradle.kts"))
    if 'namespace = "com.cortex.engine.native"' in native_build:
        problems.append("native namespace uses the java keyword 'native'")

    aliases = catalog_plugin_aliases()
    for module in ("engine/api", "engine/core", "engine/native", "engine/stub"):
        text = read(os.path.join(ROOT, module, "build.gradle.kts"))
        for group, name in re.findall(r"libs\.plugins\.(\w+)\.(\w+)", text):
            if f"{group}-{name}" not in aliases:
                problems.append(f"{module}: unknown plugin alias libs.plugins.{group}.{name}")


# ------------------------------------------------------------------ purity ---
def audit_api_purity() -> None:
    api_root = os.path.join(ROOT, "engine/api")
    for path in kotlin_files(api_root):
        if re.search(r"^import\s+android[.\w]*", read(path), re.M):
            problems.append(f"api module imports the Android SDK: {rel(path)}")
    if "com.android" in read(os.path.join(api_root, "build.gradle.kts")):
        problems.append("api module must stay a plain JVM library")


# -------------------------------------------------------------------- JNI ----
def audit_jni() -> None:
    kotlin = os.path.join(ROOT, "engine/core/src/main/kotlin/com/cortex/engine/core/Native.kt")
    cpp = os.path.join(ROOT, "engine/native/src/main/cpp/jni_bridge.cpp")
    if not (os.path.exists(kotlin) and os.path.exists(cpp)):
        problems.append("JNI bridge files missing")
        return

    expected = set(re.findall(r"external fun (\w+)\(", read(kotlin)))
    registered = set(
        re.findall(r'(?:\{|\bCORTEX_JNI\()"(\w+)",\s*"', read(cpp))
    )

    missing = expected - registered
    extra = registered - expected
    if missing:
        problems.append(f"JNI: Kotlin declares, C++ never registers: {sorted(missing)}")
    if extra:
        problems.append(f"JNI: C++ registers, Kotlin never declares: {sorted(extra)}")

    class_ref = re.search(r'kNativeClass\s*=\s*"([^"]+)"', read(cpp))
    package = re.search(r"^package\s+([\w.]+)", read(kotlin), re.M)
    if class_ref and package:
        expected_path = package.group(1).replace(".", "/") + "/Native"
        if class_ref.group(1) != expected_path:
            problems.append(f"JNI class mismatch: {class_ref.group(1)} != {expected_path}")

    cpp_dir = os.path.dirname(cmake := os.path.join(ROOT, "engine/native/src/main/cpp/CMakeLists.txt"))
    text = read(cmake)
    for src in re.findall(r"^\s+(\w+\.cpp)\s*$", text, re.M):
        if not os.path.exists(os.path.join(cpp_dir, src)):
            problems.append(f"CMake lists a missing source: {src}")
    for source in ("jni_bridge.cpp", "io_policy.cpp", "inline_hook.cpp"):
        for header in re.findall(r'#include\s+"([^"]+)"', read(os.path.join(cpp_dir, source))):
            if not os.path.exists(os.path.join(cpp_dir, header)):
                problems.append(f"{source}: include missing: {header}")


# --------------------------------------------------------------------- app ---
def audit_app() -> None:
    manifest = read(os.path.join(ROOT, "host/android/app/src/main/AndroidManifest.xml"))
    app_name = re.search(r'android:name="\.(\w+)"', manifest)
    host_dir = os.path.join(ROOT, "host/android/app/src/main/kotlin/com/cortex")
    for cls in ("HostApp", "MainActivity"):
        if not os.path.exists(os.path.join(host_dir, f"{cls}.kt")):
            problems.append(f"host class missing: {cls}.kt")
    if app_name and app_name.group(1) != "HostApp":
        problems.append("host manifest must point android:name at .HostApp")

    if "Engine.install" not in read(os.path.join(host_dir, "HostApp.kt")):
        problems.append("HostApp does not install the engine")

    pubspec = os.path.join(ROOT, "host/pubspec.yaml")
    if not os.path.exists(pubspec):
        problems.append("host/pubspec.yaml missing")
    elif "flutter:" not in read(pubspec):
        problems.append("pubspec.yaml has no flutter dependency")


def audit_hook_path() -> None:
    core = os.path.join(ROOT, "engine/core/src/main/kotlin/com/cortex/engine/core")
    manifest = read(manifest_path())

    if "ProbeGuestActivity" in manifest:
        problems.append("ProbeGuestActivity must stay out of the manifest: it is only reachable via the hook")

    bootstrap = read(os.path.join(core, "ClientBootstrap.kt"))
    if "ActivityThreadPatcher.install()" not in bootstrap:
        problems.append("ClientBootstrap never installs the ActivityThread patch")

    patcher = read(os.path.join(core, "activity/ActivityThreadPatcher.kt"))
    if '"mInstrumentation"' not in patcher:
        problems.append("ActivityThreadPatcher must target mInstrumentation")

    launcher = read(os.path.join(core, "activity/GuestLauncher.kt"))
    if "ProxyActivity\\$P" not in launcher:
        problems.append("GuestLauncher does not build the ProxyActivity$P<N> class name")
    else:
        for i in range(4):
            if f"ProxyActivity$P{i}" not in manifest:
                problems.append(f"GuestLauncher targets slot {i} but the manifest has no stub")

    instrumentation = read(os.path.join(core, "activity/EngineInstrumentation.kt"))
    if "override fun newActivity" not in instrumentation:
        problems.append("EngineInstrumentation must override newActivity")
    if "GuestContext.wrap" not in instrumentation:
        problems.append("callActivityOnCreate must install the guest Context before onCreate")

    guest_context = os.path.join(core, "activity/GuestContext.kt")
    if not os.path.exists(guest_context):
        problems.append("GuestContext.kt missing; the guest would keep host resources")
    else:
        text = read(guest_context)
        if '"mBase"' not in text:
            problems.append("GuestContext must swap mBase; attachBaseContext throws once the framework set it")
        for needle in ("getPackageName", "getResources", "addAssetPath"):
            if needle not in text:
                problems.append(f"GuestContext does not override {needle}")


def audit_abi() -> None:
    app = read(os.path.join(ROOT, "host/android/app/build.gradle.kts"))
    native = read(os.path.join(ROOT, "engine/native/build.gradle.kts"))

    for label, text in (("host app", app), ("engine native", native)):
        if "armeabi" in text:
            problems.append(f"{label} still references the 32-bit arm ABI")
        if "arm64-v8a" not in text:
            problems.append(f"{label} does not filter to arm64-v8a")
        # x86_64 is allowed (emulator); bare 32-bit x86 is not.
        if re.search(r'"x86"|\bx86\s*,', text):
            problems.append(f"{label} references the 32-bit x86 ABI")

    workflow = read(os.path.join(ROOT, ".github/workflows/build.yml"))
    if "target-platform=android-arm64" not in workflow:
        problems.append("CI does not pin the flutter target platform")
    for gate in ("apksigner", "minSdkVersion:'28'", "targetSdkVersion:'35'"):
        if gate not in workflow:
            problems.append(f"CI does not verify the packaged apk ({gate})")

    hook = read(os.path.join(ROOT, "engine/native/src/main/cpp/inline_hook.cpp"))
    if "__aarch64__" not in hook:
        problems.append("inline hook has no non-arm64 guard; it would patch foreign code")


def audit_b3() -> None:
    core = os.path.join(ROOT, "engine/core/src/main/kotlin/com/cortex/engine/core")
    for name in (
        "apps/PackageRepository.kt",
        "apps/AppInstaller.kt",
        "apps/GuestClassLoaders.kt",
        "apps/InstalledApp.kt",
        "storage/RootLayout.kt",
        "storage/UserConfig.kt",
        "storage/UidConfig.kt",
    ):
        if not os.path.exists(os.path.join(core, name)):
            problems.append(f"B3 component missing: {name}")

    layout = read(os.path.join(core, "storage/RootLayout.kt"))
    for needle in ("data/app", "data/user", "uid.conf", "user.conf", "shared-user.conf"):
        if needle not in layout:
            problems.append(f"RootLayout is missing the {needle} part of the shell tree")

    bootstrap = read(os.path.join(core, "ClientBootstrap.kt"))
    if "Native.installHooks()" not in bootstrap:
        problems.append("client attach never installs the syscall hooks")

    installer = read(os.path.join(core, "apps/AppInstaller.kt"))
    if "installInstalledPackage" not in installer:
        problems.append("AppInstaller must import apps from the device, not from assets")
    if "installBundled" in installer:
        problems.append("AppInstaller must not ship a bundled apk (the reference engine reads installed apps)")
    if "setReadOnly" not in installer:
        problems.append("AppInstaller must freeze the guest apk; ART rejects a writable dex")

    loaders = read(os.path.join(core, "apps/GuestClassLoaders.kt"))
    if "setReadOnly" not in loaders:
        problems.append("GuestClassLoaders must ensure the apk is read-only before loading")
    workflow = read(os.path.join(ROOT, ".github/workflows/build.yml"))
    if "guest-demo.apk" in workflow:
        problems.append("CI still stages an apk into the host assets")
    if "assembleRelease" not in workflow:
        problems.append("CI still builds debug; release AOT is expected")

    app_gradle = read(os.path.join(ROOT, "host/android/app/build.gradle.kts"))
    if "signingConfigs.getByName(\"test\")" not in app_gradle:
        problems.append("release build must use the committed test keystore")
    if not os.path.exists(os.path.join(ROOT, "host/android/app/test-keystore.jks")):
        problems.append("test-keystore.jks is missing; CI builds would not update-install")

    engine_kt = read(os.path.join(core, "Engine.kt"))
    if "PackageRepository.load" not in engine_kt:
        problems.append("server role never loads the package index")

    launcher = read(os.path.join(core, "activity/GuestLauncher.kt"))
    for extra in (
        "EXTRA_GUEST_CLASS",
        "EXTRA_GUEST_APK",
        "EXTRA_GUEST_DATA",
        "EXTRA_GUEST_LIB",
    ):
        if extra not in launcher:
            problems.append(f"GuestLauncher never sets {extra}")

    for settings_file in ("settings.gradle.kts", "host/android/settings.gradle.kts"):
        if ":samples:guest" not in read(os.path.join(ROOT, settings_file)):
            problems.append(f"{settings_file} does not include :samples:guest")


def audit_test_hook() -> None:
    receiver = os.path.join(ROOT, "host/android/app/src/main/kotlin/com/cortex/TestReceiver.kt")
    manifest = read(os.path.join(ROOT, "host/android/app/src/main/AndroidManifest.xml"))
    if not os.path.exists(receiver):
        problems.append("TestReceiver.kt missing; the device test path has no CLI entry")
        return
    text = read(receiver)
    if "getCallingUid" not in text:
        problems.append("TestReceiver should log the caller uid for diagnostics")
    if ".TestReceiver" not in manifest:
        problems.append("TestReceiver is not declared in the host manifest")
    if 'android:name=".TestReceiver"' in manifest and 'android:exported="false"' not in manifest.split('.TestReceiver')[1][:200]:
        problems.append("TestReceiver must not be exported")


def audit_flutter_channel() -> None:
    dart = read(os.path.join(ROOT, "host/lib/main.dart"))
    activity = read(
        os.path.join(ROOT, "host/android/app/src/main/kotlin/com/cortex/MainActivity.kt")
    )

    channel = re.search(r"MethodChannel\('([^']+)'\)", dart)
    if not channel or channel.group(1) not in activity:
        problems.append("Dart and Kotlin use different method channels")

    invoked = set(re.findall(r"invokeMethod<[^>]*>\('(\w+)'", dart))
    for method in sorted(invoked):
        if f'"{method}"' not in activity:
            problems.append(f"Dart calls '{method}' but MainActivity does not handle it")

    for key in re.findall(r"map\['(\w+)'\]", dart):
        if f'"{key}"' not in activity:
            problems.append(f"Dart reads '{key}' but MainActivity never sends it")


def audit_slot_manager() -> None:
    """Guard the binder payload order and the service-binding wait contract."""
    path = os.path.join(
        ROOT, "engine/core/src/main/kotlin/com/cortex/engine/core/client/SlotManager.kt"
    )
    text = read(path)
    server_payload = (
        "reply?.writeInt(result.slot.id)\n"
        "            reply?.writeString(result.slot.packageName)\n"
        "            reply?.writeLong(result.slot.generation)"
    )
    if server_payload not in text:
        problems.append("SlotManager acquire reply must be id, package, generation")
    if "SlotState(reply.readInt(), reply.readString(), reply.readLong())" not in text:
        problems.append("SlotManager client must read id, package, generation")
    safe_wait = (
        "waitLatch?.await(timeoutMs, TimeUnit.MILLISECONDS)\n"
        "        return synchronized(lock) { binder }"
    )
    if safe_wait not in text:
        problems.append("SlotManagerClient must wait for binding outside the lock")


def audit_dart_ffi() -> None:
    """Keep the Dart bindings aligned with the exported C ABI."""
    dart_path = os.path.join(ROOT, "host/lib/vcore_ffi.dart")
    header_path = os.path.join(ROOT, "engine/native/src/main/cpp/vcore_abi.h")
    pubspec_path = os.path.join(ROOT, "host/pubspec.yaml")
    for path in (dart_path, header_path, pubspec_path):
        if not os.path.exists(path):
            problems.append(f"Dart FFI file missing: {rel(path)}")
            return

    dart = read(dart_path)
    header = read(header_path)
    pubspec = read(pubspec_path)
    if "package:ffi/ffi.dart" not in dart:
        problems.append("Dart FFI does not import package:ffi for native allocation")
    if not re.search(r"^\s+ffi:\s*", pubspec, re.M):
        problems.append("host/pubspec.yaml is missing the ffi dependency")
    if "_libraryName = 'libengine.so'" not in dart:
        problems.append("Dart FFI must open the packaged Android library libengine.so")

    exported = set(re.findall(r"\b(vcore_[A-Za-z0-9_]+)\s*\(", header))
    bound = set(re.findall(r"['\"](vcore_[A-Za-z0-9_]+)['\"]", dart))
    for name in sorted(exported - bound):
        problems.append(f"Dart FFI does not bind exported symbol {name}")
    for name in sorted(bound - exported):
        problems.append(f"Dart FFI binds symbol absent from vcore_abi.h: {name}")


# ------------------------------------------------------------------- wire ----
def audit_wire_contract() -> None:
    contract = read(
        os.path.join(ROOT, "engine/api/src/main/kotlin/com/cortex/engine/api/EngineContract.kt")
    )
    for const in ("METHOD_ATTACH", "METHOD_RESOLVE", "METHOD_PING", "KEY_CLIENT_CONFIG", "KEY_SERVICE_NAME"):
        if const not in contract:
            problems.append(f"EngineContract is missing {const}")

    bridge = read(os.path.join(ROOT, "engine/core/src/main/kotlin/com/cortex/engine/core/ProxyBridge.kt"))
    for const in ("METHOD_ATTACH", "METHOD_PING"):
        if const not in bridge:
            problems.append(f"ProxyBridge does not handle {const}")

    provider = read(
        os.path.join(ROOT, "engine/stub/src/main/kotlin/com/cortex/engine/stub/SystemCallProvider.kt")
    )
    if "METHOD_RESOLVE" not in provider:
        problems.append("SystemCallProvider does not handle the resolve method")


def audit_naming() -> None:
    """
    The reference build and this engine must not share a name. Anything that
    reintroduces it is a copy/paste slip, not a feature.

    `docs/re_artifacts/` is exempt: it holds the reverse-engineering reports
    of the reference build itself, which legitimately name the subject under
    analysis. The rule targets engine/host code, not the analysis documents.
    """
    forbidden = "sn" + "ake"
    exempt = "docs/re_artifacts"
    for path in all_kotlin_files():
        if forbidden in read(path).lower():
            problems.append(f"{rel(path)} mentions the reference project name")
    for dirpath, _, files in os.walk(ROOT):
        if ".git" in dirpath or "/build/" in dirpath or ".cache" in dirpath:
            continue
        if exempt in dirpath.replace(os.sep, "/"):
            continue
        for name in files:
            if name.endswith((".png", ".jar", ".jks")):
                continue
            if pathlib_suffix(name) in {".kt", ".kts", ".xml", ".py", ".sh", ".yml", ".md", ".dart", ".pro", ".toml", ".cpp", ".h"}:
                full = os.path.join(dirpath, name)
                text = read(full).lower()
                if forbidden in text:
                    problems.append(f"{rel(full)} mentions the reference project name")


def pathlib_suffix(name: str) -> str:
    return os.path.splitext(name)[1]


def main() -> int:
    audit_naming()
    audit_manifest()
    audit_gradle()
    audit_kotlin_imports()
    audit_api_purity()
    audit_jni()
    audit_app()
    audit_hook_path()
    audit_abi()
    audit_b3()
    audit_test_hook()
    audit_flutter_channel()
    audit_dart_ffi()
    audit_wire_contract()
    audit_slot_manager()

    if problems:
        print(f"{len(problems)} problem(s):")
        for p in problems:
            print(" -", p)
        return 1

    print("audit: clean")
    return 0


if __name__ == "__main__":
    sys.exit(main())
