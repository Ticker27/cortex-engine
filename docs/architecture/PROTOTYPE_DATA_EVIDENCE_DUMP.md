# PROTOTYPE DATA / LOG EVIDENCE DUMP (read-only)

**Date:** 2026-12-11 02:08–02:30 +07:00  
**Target:** `com.snake` 2.2.6 (`/data/user/0/com.snake`), uid `u0_a358`, device Redmi 25062RN2DA / Android 16 / SDK 36  
**Mode:** read-only via Shizuku (uid 0). Nothing written, deleted, or moved inside the app data. No app data cleared.

---

## 1. Package state

| Field | Value |
|---|---|
| codePath | `/data/app/~~s1MZt51W0hvtK3vGY8OtpQ==/com.snake-3BkmpwBhHe4jWL0n9Fv2QA==` |
| versionName | 2.2.6 (versionCode 0) |
| firstInstallTime | 2026-12-11 01:05:35 |
| lastUpdateTime | 2026-12-11 01:05:35 |
| dataDir | `/data/user/0/com.snake` (uid `u0_a358`) |

> The package was **reinstalled fresh at 01:05:35 by an external actor** (uid changed again); this dump reflects that clean state. The engine then re-created its storage from zero.

---

## 2. Directory inventory

| Path | Size / content | mtime |
|---|---|---|
| `app_flutter/` | **empty** | 01:05 |
| `cache/`, `cache/oat_primary/arm64` | dex/oat cache | 01:05 |
| `code_cache/flutter_engine/<hash>/skia/<hash>/` | **19 files**, 1.5–2.4 KB each | 02:08 |
| `databases/` | `com.google.android.datatransport.events` (57,344 B), `google_app_measurement_local.db` (16,384 B) + journals | 02:08 |
| `files/` | `phenotype`, `phenotype_storage_info`, `PersistedInstallation…json`, 7 hash-named blobs, `profileInstalled`, `generatefid.lock` | 02:08 |
| `no_backup/` | `com.google.android.gms.appid-no-backup` (0 B) | 01:05 |
| `shared_prefs/` | 5 files (Firebase heartbeat, GMS appid, GMS measurement, FCM, `com.snake.xml`) | 02:08 |
| `root/` | **engine storage** (see §3) | 01:57 |

### `shared_prefs/com.snake.xml` (107 B, sha256 `228f2647…b10f446`)

```xml
<map><string name="cip_pub"></string></map>
```

Only an empty plugin preference — no engine state in SharedPreferences.

**There are no log files anywhere under the app data.** The prototype writes no file-based log; everything goes to logcat. (Cortex, by contrast, writes `root/system/logs/engine-*.log`.)

---

## 3. Engine storage — `/data/user/0/com.snake/root`

```text
root/
├── system/
│   ├── uid.conf             8 B   sha256 7c9fa136…20f4b8
│   ├── user.conf           28 B   sha256 adc839ab…7b081a1
│   └── shared-user.conf     4 B   sha256 df3f6198…b81119
├── cache/
├── proc/0/cmdline           → "com.miniclip.eightballpool\n"
└── data/
    ├── app/com.miniclip.eightballpool/{lib/, package.conf (193,000 B)}
    ├── user_de/0/com.miniclip.eightballpool/shared_prefs/
    └── user/0/com.miniclip.eightballpool/…
```

### 3.1 Registry files are **binary little-endian int32**, not text

```text
uid.conf         01 00 00 00  00 00 00 00
user.conf        01 00 00 00  01 00 00 00  00 00 00 00  00 00 00 00
                 ff ff ff ff  00 00 00 00  00 00 00 00
shared-user.conf 00 00 00 00
```

Interpretation (structure only, no guessing beyond bytes):

- `uid.conf` = count (1) + one 0 field; 8 bytes total.
- `user.conf` = 7 × int32: `1, 1, 0, 0, -1, 0, 0` — count, first user id, flags, and sentinel `-1`.
- `shared-user.conf` = count 0.

**Contrast with Cortex:** Cortex stores `uid.conf` / `user.conf` as **text** key/value and `packages.json` as JSON. The prototype uses packed binary records. This is a **storage-contract difference** that the parity work has not reproduced.

### 3.2 `package.conf` — 193,000 B serialized `PackageInfo`

- sha256 `c908b055baba9b033adf7f7d345fe0f4c98688bc39f3a2a859375427bd59bcb3`
- first bytes: `1f 00 00 00` + UTF-16LE `androidx.appcompat…`
  → length-prefixed (int32) UTF-16LE string, i.e. a **custom Java-data-stream-like serializer**, not protobuf/JSON.
- Contents (decoded from the blob): full `PackageInfo` for the guest — activities, providers, services, receivers, permissions, signature, and absolute paths.

Observed entries (sample, verified strings in the blob):

| Category | Examples present |
|---|---|
| Activities | `EightBallPoolActivity`, `com.facebook.LoginActivity`, `AdUnit*Activity` (Unity), `ProxyBillingActivity[V2]`, Ironsource `ControllerActivity`/`InterstitialActivity`, InMobi, AppLovin (`MaxDebugger*`), `RevocationBoundService` context |
| Providers | `FacebookInitProvider`, `VungleProvider`, `PicassoProvider`, `IronsourceLifecycleProvider`, `BigoAdsProvider`, `MBComponentLifecycleProvider`, `CredentialProviderMetadataHolder` |
| Services | `BillingService`, `MCFCMIntentService`, `FirebaseMessagingService`, `ComponentDiscoveryService`, `AnalyticsService`, `SessionLifecycleService`, WorkManager services, Room invalidation service |
| Permissions | `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `POST_NOTIFICATIONS`, `AD_ID`, `ACCESS_ADSERVICES_*`, `BILLING`, `C2DM RECEIVE`, `CHECK_LICENSE`, `GET_INSTALL_REFERRER`, `INTERNET`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| Paths | real guest APK `/data/app/~~sgWuZ…==/com.miniclip.eightballpool-…/base.apk`, lib dir `…/lib/arm64`, guest data `…/root/data/user/0/com.miniclip.eightballpool`, `…/root/data/user_de/0/…` |
| Version | `56.34.0`, `targetSdkVersion=36`, `arm64-v8a` |

**Lineage detail:** the same blob also contains paths for **`com.snakx`** (`/data/app/~~uG4OoHTF…==/com.snakx-…`, `/data/user/0/com.snakx/root/…`). That is the **previous package identity of this same engine**, captured in a serialized record. Useful for lineage, not for parity.

`root/data/app/com.miniclip.eightballpool/lib/` is empty — the engine did not extract the guest's native libs into the virtual root for this install.

### 3.3 `/proc` virtualization

`root/proc/0/cmdline` → `com.miniclip.eightballpool` — the engine exposes a per-slot fake `/proc` entry so guest code reading `/proc/<pid>/cmdline` sees the guest package. This is a call point Cortex has **no** counterpart for.

### 3.4 Guest data tree (proof the guest actually ran)

```text
root/data/user/0/com.miniclip.eightballpool/
├── app_textures/
├── app_webview/{Default, last-exit-info, pref_store, variations_seed_new, variations_stamp, webview_data.lock}
├── cache/{Crash Reports, WebView, data, oat_primary}
├── code_cache/
├── databases/com.google.android.datatransport.events[-journal]
└── <obfuscated dirs>/<hashed files>   (Unity/analytics caches)
```

A real app (`com.miniclip.eightballpool` 56.34.0) was launched inside this engine and produced WebView, texture, OAT and analytics state.

---

## 4. Flutter UI evidence (runtime)

### 4.1 Rendering stack is live

```text
D/nativeloader: Load …/base.apk!/lib/arm64-v8a/libflutter.so … ok
D/SKIA: [Skia] Flag vulkan_enhance_pipeline_cache enabled
I/libEGL: shader cache num entries: 44
D/ViewRootImplStubImpl: surfaceView size:1080x2340, SurfaceView[com.snake/com.Entry]
D/BufferQueueProducer: SurfaceView[com.snake/com.Entry]#1(BLAST …)
```

- Main activity is **`com.snake/com.Entry`** (matches the manifest's `com.Entry`).
- A 1080×2340 `SurfaceView` with BLAST buffers = Flutter's rendering surface, receiving touch events.
- On-disk proof: **19 Skia shader-cache blobs** under
  `code_cache/flutter_engine/a18df97ca57a249df5d8d68cd0820600223ce262/skia/93461bed7394e3c554125b0c50b00fb81eea42c6/`.
  The directory hash is the Flutter engine build id (`libflutter.so` fingerprint), not the app.

### 4.2 The prototype UI is currently **broken** — Dart exception

```text
E/com.snake: FrameInsert open fail: No such file or directory
I/libEGL: shader cache num entries: 44
E/flutter: [ERROR:flutter/runtime/dart_vm_initializer.cc(41)]
           Unhandled Exception: Null check operator used on a null value
E/flutter: pid: 22252, tid: 22301, name 1.ui
E/flutter: build_id: '63956a450772e13c10d2440539822110'
E/flutter:     #00 … _kDartIsolateSnapshotInstructions+0x2f087
E/flutter:     #01 … +0x2187b3
E/flutter:     #02 … +0x8713
E/flutter:     #03 … +0x39a753
E/flutter:     <asynchronous suspension>
```

The UI renders (surface + gestures + Skia) but the Dart isolate throws on a null check and the flow stops. The engine process (`com.snake:engine`, pid 25522) produced **no logcat lines** at all in the sampled window.

**Interpretation (bounded):** the UI path runs, but its engine handshake does not complete in this state — consistent with the earlier finding that the engine-level provider/binder chain is the fragile part. No further inference is claimed.

---

## 5. Evidence files

| File | Content | sha256 |
|---|---|---|
| `proto-evidence-2026-12-11/t1-tree.txt` | package + top-level dirs | — |
| `t2-files.txt` | full file/dir listing | — |
| `t3-detail.txt` | app_flutter, skia, root, files, prefs | — |
| `t4-config.txt` | uid/user/shared-user conf, package.conf text, com.snake.xml | — |
| `t5-registry.txt` | sizes, guest tree, proc cmdline, skia count | — |
| `t6-binary.txt` | od hexdumps of registry + package.conf magic | — |
| `t7-logcat.txt` | process list + SurfaceView/BLAST/touch | — |
| `t8-flutter.txt` | libflutter load, Skia flags, Dart exception | — |
| `t9-hash-flutter.txt` | sha256 of key files + error context | — |

Raw device paths are quoted above so every claim can be re-read with:
`android-shizuku-cli exec sh -c 'cat <path>'`.

---

## 6. Findings vs Cortex (what parity still lacks)

| # | Prototype fact (verified) | Cortex today | Impact |
|---|---|---|---|
| P-1 | `root/system/*.conf` are packed **binary** records | text/JSON | format parity missing |
| P-2 | `package.conf` = length-prefixed UTF-16 serializer holding full `PackageInfo` | `packages.json` with a small model | guest component/permission data not preserved |
| P-3 | `/proc/<n>/cmdline` virtualization | none | `/proc` reads by guest reveal host |
| P-4 | No file logs; logcat only | `root/system/logs/engine-*.log` | divergence (Cortex adds files) |
| P-5 | 19 Skia cache blobs prove Flutter UI rendering | Cortex UI also Flutter — same mechanism, different channel names | not a defect |
| P-6 | Prototype UI throws null-check in `1.ui` | Cortex UI functional | prototype is **less** healthy here — do not copy the bug |
| P-7 | Legacy `com.snakx` paths inside package.conf | — | lineage record only |

## 7. Not done / limits

- No writes, no deletions, no `pm clear`, no uninstall — read-only only.
- Did not read Firebase/GMS credential blobs (not needed; avoids personal data).
- Did not extract or dump the guest APK itself.
- Dart stack has no symbol names (release AOT); frames are offsets only.
- logcat is a ring buffer: earlier sessions are gone.

---

**Bottom line:** the prototype's data directory proves a **working guest runtime** (real `com.miniclip.eightballpool` app data, WebView, OAT, textures) and a **working-but-currently-crashing Flutter UI** (SurfaceView + Skia cache + Dart null-check). Its engine storage contract is **binary** (`uid.conf`/`user.conf`/`package.conf`), includes `/proc` virtualization and a full serialized `PackageInfo` — none of which Cortex reproduces yet.
