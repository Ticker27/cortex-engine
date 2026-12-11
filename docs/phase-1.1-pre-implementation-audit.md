# CORTEX ENGINE — PHASE 1.1 PRE-IMPLEMENTATION AUDIT

**Role:** Source Inspection and Verification Agent  
**Repository:** `Ticker27/cortex-engine`  
**Branch:** `main`  
**Audited HEAD:** `76d7d314560da50c79310b5348f964e5da5bee90`  
**Audit mode:** Read-only source and evidence inspection  
**Runtime testing:** Not performed  
**Implementation:** None

## 1. Repository state verification

| Check | Result |
|---|---|
| Current branch | `main` |
| HEAD | `76d7d314560da50c79310b5348f964e5da5bee90` |
| Expected HEAD | `76d7d31` — matches |
| HEAD subject | `docs: B5 verified — shell tree and io redirection on device` |
| Working tree before report creation | Clean |
| Upstream | `origin/main` |
| Ahead/behind upstream | `0 / 0` |
| Remote | `https://github.com/Ticker27/cortex-engine.git` |

No checkout, reset, commit, push, build, or source modification was performed during the audit. This Markdown report is the only file added by the documentation request.

## 2. Files inspected

### Storage and lifecycle

- `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/storage/UidConfig.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/Engine.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/ClientConfig.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/ClientBootstrap.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/apps/AppInstaller.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/apps/PackageRepository.kt`

### IO policy and native hooks

- `engine/api/src/main/kotlin/com/cortex/engine/api/IIoPolicy.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt`
- `engine/core/src/main/kotlin/com/cortex/engine/core/Native.kt`
- `engine/native/src/main/cpp/io_policy.h`
- `engine/native/src/main/cpp/io_policy.cpp`
- `engine/native/src/main/cpp/jni_bridge.cpp`
- `engine/native/src/main/cpp/inline_hook.h`
- `engine/native/src/main/cpp/inline_hook.cpp`
- `engine/native/build.gradle.kts`

### Evidence and verification tooling

- `docs/logs/2026-12-05-b5-device.log`
- `docs/evidence/b5-shell-io.png`
- `docs/logs/README.md`
- `README.md`
- `samples/guest/src/main/kotlin/com/cortex/guest/GuestActivity.kt`
- `tools/audit.py`
- `tools/quickcheck.sh`

## 3. Findings

## Critical

### C-1 — No path normalization or traversal handling before translation

**Status:** CONFIRMED source defect; runtime escape impact not device-verified.

**Evidence**

Kotlin performs raw prefix matching and concatenates the untouched suffix:

- `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt`
  - `IoPolicyImpl.translate`: lines 38–42
  - `IoPolicyImpl.match`: lines 60–66

Native code has equivalent behavior:

- `engine/native/src/main/cpp/io_policy.cpp`
  - `findLongest`: lines 20–38
  - `translate`: lines 83–92

Neither implementation performs dot-segment normalization, canonicalization, or post-translation containment validation. Native hooks pass the resulting string directly to syscalls:

- `engine/native/src/main/cpp/jni_bridge.cpp`
  - `hook_openat`: lines 37–55
  - `hook_open`: lines 65–80
  - `hook_faccessat`: lines 82–92
  - `hook_mkdirat`: lines 96–100
  - `hook_statx`: lines 104–108

**Reproduction example**

Given `from=/data/user/0/com.example` and `to=/data/user/0/com.cortex/root/data/user/0/com.example`, the input:

```text
/data/user/0/com.example/../../outside
```

becomes:

```text
/data/user/0/com.cortex/root/data/user/0/com.example/../../outside
```

The kernel subsequently resolves `..`; containment beneath the intended target is therefore not guaranteed.

**Minimal future correction**

Normalize or reject dot segments before matching, apply component-aware matching, and validate normalized translated-path containment. Define symlink and non-existent-path behavior. Use shared Kotlin/native test vectors.

## High

### H-1 — Deny rules are enforced by only three of six installed hook paths

**Status:** CONFIRMED.

**Evidence**

Explicit deny checks exist in:

- `hook_openat`: `engine/native/src/main/cpp/jni_bridge.cpp:47–50`
- `hook_open`: `engine/native/src/main/cpp/jni_bridge.cpp:74–77`
- `hook_faccessat`: `engine/native/src/main/cpp/jni_bridge.cpp:85–88`

No equivalent `cortex::io::denied` call exists in:

- `hook_mkdirat`: `engine/native/src/main/cpp/jni_bridge.cpp:96–100`
- `hook_statx`: `engine/native/src/main/cpp/jni_bridge.cpp:104–108`

For a deny rule, `cortex::io::translate` returns the original path at `engine/native/src/main/cpp/io_policy.cpp:83–92`, specifically lines 87–88. Thus `mkdirat` and `statx` proceed to the original path rather than returning `EACCES`. `open64` follows `hook_open` through `jni_bridge.cpp:176–179`.

**Reproduction**

Add a deny rule for an existing absolute path, invoke every hooked operation, and record return value and `errno`. The consistent result should be `-1/EACCES`; current source predicts that `mkdirat` and `statx` still reach their syscalls.

**Minimal future correction**

Apply one shared deny decision before translation in every filesystem hook and add a deny-matrix test for every operation.

### H-2 — Relative paths are evaluated without resolving `dirfd` or the working directory

**Status:** CONFIRMED implementation gap; individual bypass scenarios remain runtime-unverified.

**Evidence**

Every `dirfd`-accepting hook evaluates only raw `pathname`:

- `hook_openat`: `engine/native/src/main/cpp/jni_bridge.cpp:37–53`
- `hook_faccessat`: `engine/native/src/main/cpp/jni_bridge.cpp:82–91`
- `hook_mkdirat`: `engine/native/src/main/cpp/jni_bridge.cpp:96–99`
- `hook_statx`: `engine/native/src/main/cpp/jni_bridge.cpp:104–107`

`translateForCurrentUid` receives only `path` and `getuid()` at `jni_bridge.cpp:32–35`. No implementation resolves `dirfd`, `AT_FDCWD`, the process working directory, or empty-path `AT_*` cases. Rule sources must be absolute in `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt:19–21`, so relative pathnames normally cannot match them directly.

**Reproduction**

Open a descriptor for a mapped guest directory, then invoke `openat`, `faccessat`, `mkdirat`, and `statx` with relative child paths, `..` segments, and `AT_FDCWD`. Compare effective kernel targets with policy decisions.

**Minimal future correction**

Resolve the effective path from `dirfd` plus `pathname` before policy evaluation while preserving syscall semantics for `AT_FDCWD`, empty paths, deleted directories, and symlink flags.

### H-3 — Kotlin and native UID-scoped rule semantics are not equivalent

**Status:** CONFIRMED.

**Evidence**

The public API supports a UID per rule:

- `engine/api/src/main/kotlin/com/cortex/engine/api/IIoPolicy.kt:13–20`
- `UID_ANY=-1`: line 35

Native matching honors UID and identifies rules by `(from, uid)`:

- `engine/native/src/main/cpp/io_policy.cpp`
  - `uidMatches`: lines 16–18
  - UID filtering: lines 24–25
  - Rule identity: lines 50–57

Kotlin keys rules only by `from` at `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt:15–17`. `IoPolicyImpl.match` never examines `Rule.uid` at lines 60–66. `removeRule(from, uid)` ignores its `uid` argument at lines 32–35. Adding the same source for different UIDs replaces the Kotlin entry and removes the previous native UID entry at lines 22–29.

Identity models also differ:

- Native hooks use OS `getuid()`: `engine/native/src/main/cpp/jni_bridge.cpp:32–35`
- Virtual app IDs are minted by `UidConfig.assign`: `engine/core/src/main/kotlin/com/cortex/engine/core/storage/UidConfig.kt:44–53`
- `ClientConfig` carries `appId`: `engine/core/src/main/kotlin/com/cortex/engine/core/ClientConfig.kt:12–24`
- All guest path rules omit UID and default to `UID_ANY`: `engine/core/src/main/kotlin/com/cortex/engine/core/ClientBootstrap.kt:63–86`

**Impact**

Kotlin queries can disagree with native decisions, equal-source rules for different UIDs cannot coexist in Kotlin, and removal can select the wrong UID’s rule. The documented per-owner facility is unused by current guest-rule installation.

**Minimal future correction**

Key both stores by `(from, uid)` and honor UID during removal. The Architect must define whether policy identity means Linux UID, virtual `appId`, slot identity, or implicit process-local identity.

### H-4 — Missing native support or complete hook failure does not stop guest attach

**Status:** CONFIRMED fail-open control flow.

**Evidence**

- Native load failure disables support: `engine/core/src/main/kotlin/com/cortex/engine/core/Native.kt:20–27`
- `Native.addIoRule` then becomes a no-op: `Native.kt:33–35`
- `Native.installHooks` returns false when unavailable: `Native.kt:51–52`
- Attach continues after logging the result: `engine/core/src/main/kotlin/com/cortex/engine/core/ClientBootstrap.kt:41–48`
- `Native.init` return value is ignored at `ClientBootstrap.kt:41`

Kotlin can still contain and translate rules while native enforcement is absent, so diagnostic rule count does not establish enforcement.

**Minimal future correction**

Expose explicit enforcement states—native unavailable, rules installed, all required hooks installed, partially enforced, fully enforced—and gate guest execution according to the Architect’s enforcement policy.

### H-5 — Partial hook installation is returned as success; full installation is logged as “partial”

**Status:** CONFIRMED.

**Evidence**

`jni_install_hooks` accumulates results with Boolean bitwise OR at `engine/native/src/main/cpp/jni_bridge.cpp:173–185`, then returns true when at least one hook succeeds at lines 186–187. It logs `"partial"` whenever true, including full success. `ClientBootstrap` reduces this to one Boolean log at `engine/core/src/main/kotlin/com/cortex/engine/core/ClientBootstrap.kt:43–44`. Individual failures are logged by `installOne` at `jni_bridge.cpp:118–129`, but no per-symbol result reaches Kotlin.

**Reproduction**

Force one `installOne` failure while another succeeds; current code returns `JNI_TRUE`, and the caller logs `io hooks installed=true`. On x86_64, `installInline` always refuses installation at `engine/native/src/main/cpp/inline_hook.cpp:159–163`; the ABI is included and documented as inert at `engine/native/build.gradle.kts:18–22`.

**Minimal future correction**

Return per-hook results or an all-required-hooks Boolean, log complete only when every required hook succeeds, and treat partial mandatory coverage according to an explicit policy.

### H-6 — Policy coverage is limited to six libc entry points

**Status:** CONFIRMED coverage gap.

**Evidence**

The complete installation list—`openat`, `open`, `open64`, `faccessat`, `mkdirat`, and `statx`—is at `engine/native/src/main/cpp/jni_bridge.cpp:173–185`.

No implementations or installation calls were found for common operations including:

- `openat64`
- `access`, `faccessat2`
- `stat`, `stat64`, `lstat`, `fstatat`, `fstatat64`, `newfstatat`
- `mkdir`
- `unlink`, `unlinkat`, `rmdir`
- `rename`, `renameat`, `renameat2`
- `readlink`, `readlinkat`
- `symlink`, `symlinkat`, `link`, `linkat`
- `chmod`, `fchmodat`, `chown`, `fchownat`
- `utimensat`, `truncate`

These hooks patch libc entry points. A guest native library issuing a raw `syscall` does not pass through them.

**Impact**

Operations outside the list can bypass translation or deny enforcement. Reachability from supported guest workloads has not been measured.

**Minimal future correction**

Create an operation-coverage matrix recording libc symbol, underlying syscall, path arguments, `dirfd` behavior, deny behavior, and tests. The raw-syscall enforcement boundary requires an Architect decision.

### H-7 — Migration is destructive, runs during every process installation, and has no completion marker

**Status:** CONFIRMED behavior; acceptability and historical data-loss impact require verification.

**Evidence**

`RootLayout.migrate` recursively deletes `<filesDir>/virtual` and `<root>/data/data` at `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt:104–112`. It does not move or back up content. Failed recursive deletion is only logged at lines 109–111. Despite the “One-time cleanup” comment at lines 98–103, no persistent completion marker exists.

Every fresh `Engine.install` invokes migration at `engine/core/src/main/kotlin/com/cortex/engine/core/Engine.kt:65–82`, specifically line 77. `PackageRepository.load` then invokes `RootLayout.prepare` at `engine/core/src/main/kotlin/com/cortex/engine/core/apps/PackageRepository.kt:33–43`.

**Risks**

Legacy guest data is discarded rather than migrated; multiple processes can execute cleanup independently; failed deletion leaves partially migrated state while startup continues. The assertion that current builds never read deleted data has no migration test.

**Minimal future correction**

Separate legacy data migration from obsolete-tree deletion. Add an explicit idempotent migration state, validate completion, and define retention or rollback before recursive deletion.

## Medium

### M-1 — `prepare()` recreates the obsolete `root/data/data/app` path

**Status:** CONFIRMED by source and B5 evidence.

**Evidence**

The actual package directory is `root/data/app/<package>`:

- `RootLayout.appDir`: `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt:49–50`
- Installer use: `engine/core/src/main/kotlin/com/cortex/engine/core/apps/AppInstaller.kt:40–42`

But `RootLayout.prepare` creates `File(data(context), "data/app")` at `RootLayout.kt:115–123`, specifically line 119. Since `data(context)` is already `root/data`, this creates `root/data/data/app`. Migration classifies and deletes that path as legacy at `RootLayout.kt:104–110`.

B5 shows both trees:

- `root/data/data/app`: `docs/logs/2026-12-05-b5-device.log:30–31`
- `root/data/app`: line 34
- Actual guest package under `root/data/app`: line 35

**Minimal future correction**

Create `File(data(context), "app")`, or derive the parent from `appDir`. Keep old `root/data/data` exclusively in migration logic.

### M-2 — Package removal leaves device-encrypted and external application data behind

**Status:** CONFIRMED.

**Evidence**

Installation creates ordinary data, device-encrypted data, and external data:

- `engine/core/src/main/kotlin/com/cortex/engine/core/apps/AppInstaller.kt:50–59`
- `RootLayout.userDe` call: line 57
- `RootLayout.externalData` call: line 58

`PackageRepository.remove` deletes only `RootLayout.appDir` and `RootLayout.userData(..., 0)` at `engine/core/src/main/kotlin/com/cortex/engine/core/apps/PackageRepository.kt:62–74`, specifically lines 68–70. It does not delete paths defined by:

- `RootLayout.userDe`: `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt:81–82`
- `RootLayout.externalData`: `RootLayout.kt:84–88`

**Minimal future correction**

Extend removal to all package-owned storage, including device-encrypted and external trees. Define non-zero-user behavior before enabling multi-user support.

### M-3 — Recursive prefix matching crosses path-component boundaries

**Status:** CONFIRMED in both implementations.

**Evidence**

- Kotlin uses `path.startsWith(from)`: `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt:60–66`, specifically line 64
- Native uses raw prefix `compare`: `engine/native/src/main/cpp/io_policy.cpp:24–35`, specifically lines 27–29

A recursive rule for `/data/user/0/com.example` therefore also matches `/data/user/0/com.example.other/file`, appending `.other/file` to the target. The boundary explanation at `IoPolicyImpl.kt:55–58` covers only non-recursive exact matching.

**Minimal future correction**

For recursive rules, match only `path == from` or `path.startsWith(from + "/")`, with explicit handling for root `/`.

### M-4 — External data can live outside the declared `root/` storage tree

**Status:** CONFIRMED declared-versus-actual path inconsistency.

**Evidence**

`RootLayout.externalRoot` prefers `context.getExternalFilesDir("root")` at `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt:32–34`. `externalData` appends a platform-style path at `RootLayout.kt:84–88`. When external storage is available, data therefore resides under the host external-files directory rather than `<host internal data>/root`.

`ClientBootstrap` installs this mapping at `engine/core/src/main/kotlin/com/cortex/engine/core/ClientBootstrap.kt:66–77`. The broad declaration that everything a guest touches lives under `<host data>/root` appears at `README.md:32–48`. The fallback under `root/external` is used only when `getExternalFilesDir` returns null.

**Minimal future correction**

Document external storage as a separate root, or change the layout if all guest storage must reside beneath internal `root/`. Define behavior if external storage availability changes between launches.

### M-5 — Hook installation is not idempotent despite the Kotlin contract comment

**Status:** CONFIRMED.

**Evidence**

Kotlin says “Idempotent, safe to call per process” at `engine/core/src/main/kotlin/com/cortex/engine/core/Native.kt:51`. Native `installInline` rejects an already patched target at `engine/native/src/main/cpp/inline_hook.cpp:159–173`, specifically lines 170–172. A second `nativeInstallHooks` call therefore reports failures for existing patches; combined with `jni_install_hooks` at `engine/native/src/main/cpp/jni_bridge.cpp:173–187`, it can return false while original hooks remain active.

**Minimal future correction**

Track installation state per symbol and return existing successful installation on repeat calls. Distinguish engine-owned patches from unknown pre-existing patches.

### M-6 — Directory creation failures are ignored

**Status:** CONFIRMED.

**Evidence**

- `RootLayout.procDir`: `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt:44–45`
- `RootLayout.prepare`: `RootLayout.kt:115–123`
- App data creation: `engine/core/src/main/kotlin/com/cortex/engine/core/apps/AppInstaller.kt:50–59`

These call `mkdirs()` without checking its Boolean result or verifying that the result is a directory. Startup or installation can continue with invalid storage and surface later as unrelated file errors.

**Minimal future correction**

Check creation results and path types, then propagate preparation failure before writing package metadata or attaching a guest.

### M-7 — B5 contains a possible write-success/readback inconsistency

**Status:** SUSPECTED; stored artifacts do not prove a specific hook failure.

**Evidence**

`GuestActivity.writeMarker` writes a file and immediately reads `marker.length()` at `samples/guest/src/main/kotlin/com/cortex/guest/GuestActivity.kt:52–58`. The screenshot `docs/evidence/b5-shell-io.png` visibly reports:

```text
filesDir: /data/user/0/com.cortex.guest/files
write test: ok (0B)
pid: 26494
```

The B5 log records the same PID at `docs/logs/2026-12-05-b5-device.log:13`, a 12-byte `hello.txt` at lines 42–46, and the untranslated guest directory as absent at line 48.

If these artifacts represent the same write, successful redirection followed by `0B` is consistent with metadata lookup not reaching the redirected file. The artifacts do not identify which libc call or syscall produced zero, so a specific `statx` failure remains unproven.

**Required verification**

Use one instrumented probe recording guest path, translated path, write result, bytes written, `File.length()`, native `stat`/`fstatat`/`statx` results, host-side size, and per-hook installation status.

## Low

### L-1 — Native and Kotlin rule validation differ

**Status:** CONFIRMED.

Kotlin requires both source and target to be absolute at `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt:19–21`. Native checks only `from` at `engine/native/src/main/cpp/io_policy.cpp:43–47`. A direct call through `engine/core/src/main/kotlin/com/cortex/engine/core/Native.kt:33–35` can submit a relative target rejected by higher-level Kotlin policy.

**Minimal future correction**

Align source/target validation and error propagation at the JNI boundary.

### L-2 — Documentation and stored evidence do not accurately describe current hook state

**Status:** CONFIRMED documentation gap.

`README.md:85–87` says `installHooks()` currently hooks only `openat` and `faccessat`; current source attempts six hooks at `engine/native/src/main/cpp/jni_bridge.cpp:173–185`.

The B5 “hooks installed” section contains only records of shell commands requesting logcat output at `docs/logs/2026-12-05-b5-device.log:49–51`; it contains no resulting `hooked ...` or `installHooks: ...` lines. The generic log documentation still names the old virtual-storage location at `docs/logs/README.md:15`.

**Minimal future correction**

Update documentation from verified source behavior and capture actual per-hook results, build identity, and command output in future evidence bundles.

## 4. Evidence assessment

| Claim | Assessment |
|---|---|
| Actual APK resides under `root/data/app/<pkg>` | CONFIRMED by `RootLayout.appDir`, `AppInstaller`, and B5 log lines 34–35 |
| Obsolete `root/data/data/app` coexists with actual `root/data/app` | CONFIRMED by `RootLayout.prepare` and B5 log lines 29–35 |
| Guest class loader used actual root APK | Observed at B5 log line 14 and screenshot |
| Guest displayed `/data/user/0/com.cortex.guest/files` | Observed at B5 log line 11 and screenshot |
| Guest write reached host-owned storage | Supported by B5 log lines 42–48; not rerun during audit |
| All six native hooks installed successfully | NOT VERIFIED |
| `open`, `openat`, and `open64` each work independently | NOT VERIFIED |
| `faccessat`, `mkdirat`, and `statx` translate correctly on device | NOT VERIFIED |
| Deny rules behave consistently across hooks | Source disproves consistency; device behavior not rerun |
| UID-scoped rules behave identically in Kotlin and C++ | Source disproves equivalence |
| Traversal and sibling-prefix cases are contained | Source disproves containment guarantee |
| Relative paths and `dirfd` are handled correctly | Source shows no resolution; runtime cases untested |
| Migration preserves legacy application data | NOT VERIFIED; implementation deletes rather than migrates |
| B5 proves `statx` behavior | NOT VERIFIED; `0B` versus 12-byte discrepancy needs a targeted probe |

The B5 artifacts lack an embedded source commit or build fingerprint tying each captured operation conclusively to audited HEAD.

## 5. Reproduction plan

These are proposed future verification steps; they were not executed during this audit.

### A. Layout and migration

1. Use a disposable application-data environment.
2. Create representative files under `files/virtual` and `root/data/data/app`.
3. Run `Engine.install`.
4. Inspect before migration, after migration, and after `PackageRepository.load`.
5. Verify legacy-data preservation and whether `root/data/data/app` reappears.
6. Install a guest and confirm APK placement under `root/data/app/<pkg>/base.apk`.

The stored B5 log already reproduces the duplicate-directory observation at lines 29–35.

### B. Path matching

Use shared Kotlin/native vectors:

```text
/data/user/0/pkg
/data/user/0/pkg/
/data/user/0/pkg/file
/data/user/0/pkg.other/file
/data/user/0/pkg/../other
/data/user/0/pkg/../../outside
/data/user/0/pkg//file
/data/user/0/pkg/./file
```

Record `translate` and `isDenied`, then compare normalized effective targets.

### C. Hook and deny matrix

For every installed hook:

1. Install one redirect and one deny rule.
2. Test absolute paths and relative paths with valid `dirfd`.
3. Test `AT_FDCWD` and non-existent targets.
4. Record translation, return value, `errno`, and host-side effects.
5. Include `mkdirat` and `statx` deny cases explicitly.

### D. UID behavior

1. Add the same `from` with UID A and UID B but different targets.
2. Query Kotlin and native translation for each UID.
3. Remove UID A using `removeRule(from, uidA)`.
4. Verify both stores retain exactly UID B’s rule.
5. Test `UID_ANY` combined with an equal-length UID-specific rule.

### E. Installation status

1. Force one symbol-resolution or inline-patch failure.
2. Verify each symbol’s status and guest-attach behavior.
3. Call installation twice to verify idempotence.
4. Repeat with `libcortex.so` unavailable and on arm64/x86_64.

## 6. Existing tests and missing tests

### Existing verification

#### `tools/audit.py`

Static consistency checks include:

- JNI declarations and registration: `tools/audit.py:250–274`
- Native source/header presence: `tools/audit.py:266–274`
- RootLayout string presence and native hook invocation: `tools/audit.py:364–385`
- ABI source checks: `tools/audit.py:339–361`

These establish source presence, not IO correctness.

#### `tools/quickcheck.sh`

The script provides static audit at line 32, Kotlin compilation at lines 34–44, and native syntax checking at lines 46–65. It does not execute policy behavior or Android filesystem tests. It writes into `.cache` at lines 14–25, so it was not run during the read-only audit.

#### Guest smoke probe

`GuestActivity.writeMarker` at `samples/guest/src/main/kotlin/com/cortex/guest/GuestActivity.kt:52–58` checks one write flow and reports `File.length()` without asserting expected byte count.

### Missing tests

No dedicated `src/test`, `src/androidTest`, or native test suite was found for these areas. Missing coverage includes:

1. RootLayout exact-path assertions.
2. Preparation idempotence and directory-creation failures.
3. Migration preservation, failure, and cross-process behavior.
4. Complete uninstall cleanup.
5. Recursive path-component boundaries.
6. Dot segments, repeated separators, and traversal.
7. Symlink behavior.
8. Kotlin/native rule-store parity.
9. Multiple UIDs sharing one source and `UID_ANY` precedence.
10. Removal by the wrong UID.
11. Deny behavior for every hook.
12. Relative paths, `dirfd`, and `AT_FDCWD`.
13. Independent `open`, `openat`, and `open64` behavior.
14. `faccessat` flag semantics.
15. `stat`, `fstatat`, and `statx` readback consistency.
16. Missing filesystem-operation coverage and raw guest syscalls.
17. Per-hook, partial, repeated, and unavailable-native installation states.
18. Native-library-unavailable attach behavior.
19. Evidence capture tied to source commit and APK build identity.

## 7. Files requiring future modification

Subject to Architect approval:

| Area | Candidate files |
|---|---|
| Correct layout and migration | `engine/core/src/main/kotlin/com/cortex/engine/core/storage/RootLayout.kt` |
| Startup/migration sequencing | `engine/core/src/main/kotlin/com/cortex/engine/core/Engine.kt` |
| Complete package cleanup | `engine/core/src/main/kotlin/com/cortex/engine/core/apps/PackageRepository.kt` |
| Storage-preparation error handling | `engine/core/src/main/kotlin/com/cortex/engine/core/apps/AppInstaller.kt` |
| UID-aware Kotlin rule store and normalization | `engine/core/src/main/kotlin/com/cortex/engine/core/IoPolicyImpl.kt` |
| Rule identity/API semantics | `engine/api/src/main/kotlin/com/cortex/engine/api/IIoPolicy.kt` |
| Guest rule installation and enforcement gating | `engine/core/src/main/kotlin/com/cortex/engine/core/ClientBootstrap.kt` |
| Native availability and status propagation | `engine/core/src/main/kotlin/com/cortex/engine/core/Native.kt` |
| UID mapping, if virtual IDs remain relevant | `engine/core/src/main/kotlin/com/cortex/engine/core/ClientConfig.kt`, `engine/core/src/main/kotlin/com/cortex/engine/core/storage/UidConfig.kt` |
| Native matching and normalization | `engine/native/src/main/cpp/io_policy.cpp`, `engine/native/src/main/cpp/io_policy.h` |
| Hook deny behavior, `dirfd`, coverage, and status | `engine/native/src/main/cpp/jni_bridge.cpp` |
| Idempotent inline-hook state | `engine/native/src/main/cpp/inline_hook.cpp`, `engine/native/src/main/cpp/inline_hook.h` |
| Deterministic runtime probes | `samples/guest/src/main/kotlin/com/cortex/guest/GuestActivity.kt` and new test sources |
| Static and native verification | `tools/audit.py`, `tools/quickcheck.sh` |
| Documentation and evidence provenance | `README.md`, `docs/logs/README.md`, future device logs |

## 8. Risks and dependencies

1. **Identity model:** Linux `getuid()`, virtual `appId`, slot ID, and process-local policy represent different concepts.
2. **Path semantics:** normalization must define symlinks, missing components, trailing slashes, and `dirfd`.
3. **Fail-open versus fail-closed:** attach currently permits execution without guaranteed native enforcement.
4. **Required operation set:** the Architect must define mandatory hooks before a slot is considered protected.
5. **Raw syscalls:** libc inline hooks alone do not form a complete syscall-enforcement boundary.
6. **ABI dependency:** inline hooks are arm64-only; x86_64 is built but inert.
7. **Android/bionic variation:** symbol availability and `faccessat`/metadata wrappers require API/ABI-specific verification.
8. **Migration compatibility:** legacy-tree contents and historical consumers need confirmation before retaining destructive cleanup.
9. **External storage:** `getExternalFilesDir` availability can change and places data outside internal root.
10. **Dual rule stores:** Kotlin/native updates are separate; native absence or rejection can diverge stores.
11. **Cross-process migration:** every process calls migration without visible shared migration state.
12. **Evidence provenance:** B5 lacks complete per-hook output and an embedded commit/build identity.

Audit submitted. No implementation performed. Awaiting Architect approval before source changes.

- **CONFIRMED:** C-1 source behavior; H-1 through H-7; M-1 through M-6; L-1 and L-2.
- **SUSPECTED:** C-1 runtime escape impact, individual relative-path bypass scenarios, and M-7 metadata/readback inconsistency.
- **NOT VERIFIED:** Current on-device behavior of all six hooks, running-slot UID isolation, traversal tests, `dirfd` cases, migration data preservation, complete hook installation, and raw-syscall reachability.
- **REQUIRES ARCHITECT DECISION:** UID identity model, canonicalization/symlink policy, mandatory operation coverage, raw-syscall enforcement boundary, fail-open/fail-closed attach behavior, legacy-data migration policy, and external-storage layout.
