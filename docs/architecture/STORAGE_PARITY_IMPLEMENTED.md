# STORAGE PARITY — IMPLEMENTED AND DEVICE-VERIFIED (byte-level)

**Date:** 2026-12-11 02:20–02:55 +07:00  
**Branch:** `feat/prototype-call-parity` (unmerged)  
**Commits:** `a7f1843` (storage shape) → `eaf50bf` (nested-comment fix) → `87ad6a9` (legacy text migration)  
**Build:** CI `48629598944` @ `87ad6a9…` — success  
**APK:** `87ad6a94ff466c5698fba1ea3b6830a7e4d3243ac10004aacebc150c20dfd332` (installed, hash verified)  
**Reference:** `com.snake` 2.2.6, same device, data dir dumped read-only earlier today

---

## 1. What was implemented

| Area | Change | File |
|---|---|---|
| Binary conf codec | int32 LE records + length-prefixed UTF-16LE strings, atomic temp+rename | **new** `storage/PrototypeConf.kt` |
| `root/system` shape | `uid.conf` `user.conf` `shared-user.conf` written as the reference's binary records; legacy text auto-migrated | **new** `storage/SystemConf.kt` |
| Per-package record | `root/data/app/<pkg>/package.conf` in the reference framing, **authoritative**; `packages.json` no longer read or written | **new** `apps/PackageConf.kt`, `apps/PackageRepository.kt` |
| Package discovery | installed set = scan of `data/app/*/package.conf`, like the reference | `PackageRepository.load` |
| `/proc` virtualization | `root/proc/<pid>/cmdline` = guest package, written on attach | `ClientBootstrap.publishProcIdentity` |
| Log location | moved out of `root/` to `files/logs` (reference keeps its data tree free of logs) | `EngineLog.install` |
| UID map | moved to `files/engine/uid.map` so `root/system` holds only the three conf files | `UidConfig.mapFile` |

---

## 2. Byte-level verification — reference vs Cortex

Pulled both sets of files from the device as base64 and compared in the sandbox:

```text
cortex uid       8B  0100000000000000
proto  uid       8B  0100000000000000                      → BYTE-IDENTICAL

cortex user     28B  01000000010000000000000000000000ffffffff0000000000000000
proto  user     28B  01000000010000000000000000000000ffffffff0000000000000000
                                                           → BYTE-IDENTICAL

cortex shared    4B  00000000
proto  shared    4B  00000000                              → BYTE-IDENTICAL
```

Raw evidence: `storage-verify/b64.txt` (both sets), decoded in `t1-conf.txt`.

## 3. `package.conf` — same framing, verified content

Reference header: `1f 00 00 00` + UTF-16LE (31 chars)  
Cortex header: `17 00 00 00` + UTF-16LE (23 chars) → identical framing (int32 **character** count, then UTF-16LE).

Decoded Cortex record (588 B, `root/data/app/com.cortex.guest/package.conf`):

```text
cortex.engine.package/1
com.cortex.guest
Cortex Guest
1.0
1                  (versionCode)
10001              (appId)
0                  (userId)
/data/user/0/com.cortex/root/data/app/com.cortex.guest/base.apk
/data/user/0/com.cortex/root/data/user/0/com.cortex.guest
/data/user/0/com.cortex/root/data/app/com.cortex.guest/lib
1                  (activities.count)
com.cortex.guest.GuestActivity
```

The reference stores a full serialized `PackageInfo` in the same framing; Cortex stores the same *classes* of data (identity, version, appId, all three paths, activity list) with a smaller explicit field set. **Framing matches; content is a subset — recorded, not hidden.**

## 4. `/proc` virtualization — verified

```text
$ find root/proc -name cmdline
/data/user/0/com.cortex/root/proc/10523/cmdline
$ tr -d '\0' < that file
com.cortex.guest
```

Reference equivalent: `root/proc/0/cmdline` → `com.miniclip.eightballpool`. Same mechanism, same purpose.

## 5. Regression check on device

```text
I/Cortex.ProxyBridge: init_process com.cortex.guest -> slot 0
I/Cortex.Launcher:    init_process slot 0 -> client binder BinderProxy
I/Cortex.Instr:       guest activity instantiated
D/Cortex.Instr:       create com.cortex.guest.GuestActivity
guest files/hello.txt = "cortex 10523"
crash buffer entries for com.cortex = 0
```

Logs now appear at `files/logs/engine-com.cortex.log`, **not** under `root/system/`.

## 6. Known leftovers (pre-existing, not created by this build)

| Item | Note |
|---|---|
| `root/system/packages.json` (434 B, mtime 01:55) | stale index from the previous build; new code never reads or writes it. Left in place (no deletions). |
| `root/system/logs/` | stale dir from the previous build; new sink is `files/logs`. Left in place. |

A future cleanup PR could remove both, but that is a data-deletion decision, not made here.

## 7. Still not at parity (honest list)

| Gap | Status |
|---|---|
| `package.conf` holds a **subset** of `PackageInfo` (no providers/services/receivers/permission list) | **UNKNOWN scope** — needs a decision on how much of the guest component model to persist |
| `root/proc/<pid>/cmdline` fake entry only (no fake `/proc/<pid>/stat`, `maps`, `exe`) | partial |
| Reference `package.conf` size 193 KB vs 588 B | consequence of the subset above |
| Daemon Flutter channels, `ProxyPendingActivity` launch path, native `.mytext` mechanism | unchanged from the previous report |

## 8. Verification matrix

| Item | Method | Result |
|---|---|---|
| `uid.conf` bytes | base64 diff vs reference | **PASS** |
| `user.conf` bytes | base64 diff vs reference | **PASS** |
| `shared-user.conf` bytes | base64 diff vs reference | **PASS** |
| `package.conf` framing | header comparison (`int32` + UTF-16LE) | **PASS** |
| `package.conf` content | decoded field list | **PASS (subset documented)** |
| `/proc` identity | file content `com.cortex.guest` | **PASS** |
| Log relocation | path check | **PASS** |
| Guest runtime | launch + file IO + zero crashes | **PASS** |
| Full `PackageInfo` parity | not implemented | **NOT VERIFIED** |

Raw evidence: `/var/minis/workspace/storage-verify/` (`t1-conf.txt`, `t2-packageconf.txt`, `t3-launch.txt`, `b64.txt`, `pc.b64`).
