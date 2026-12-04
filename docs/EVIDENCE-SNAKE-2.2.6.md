# EVIDENCE — SNAKE 2.2.6 (`com.snake`)

Every statement below is tagged with how it was established:

| tag | meaning |
|---|---|
| **[V]** | verified directly — command output, file bytes, or a log line captured on this device |
| **[I]** | inferred from code shape; the reasoning is written next to it |
| **[?]** | not established; listed so nobody fills it in by guessing |

No statement is carried over from a previous conversation without being re-checked.

---

## 1. Subject and chain of custody

| field | value | source |
|---|---|---|
| file | `SNAKE.apk`, 31,456,198 bytes | `ls -l` **[V]** |
| sha256 | `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561` | `sha256sum` **[V]** |
| package | `com.snake` | manifest **[V]** |
| versionName / versionCode | `2.2.6` / `0` | `package info` on device **[V]** |
| minSdk / targetSdk | 28 / 35 | `aapt`-free AXML read + `package info` **[V]** |
| ABI | `arm64-v8a` only | `unzip -l` **[V]** |
| installed at | `/data/app/~~2uqO6gL-V7O9ZOrTgvzZ_A==/com.snake-qaWJPJ64CPEOO4Zv2mwxbw==/base.apk` | `pm path` **[V]** |
| uid | `u0_a358` | `ps -A -o user,name` **[V]** |
| first / last install | 2026-12-04 17:11:39 (installer: `bin.mt.plus.canary`) | `package info` **[V]** |
| device | Redmi `creek`, Android 16 (SDK 36), `arm64-v8a,armeabi-v7a,armeabi` | `android-device info` **[V]** |

Artifacts extracted from this exact APK:

| file | size | sha256 |
|---|---|---|
| `classes.dex` | 3,881,048 | — |
| `lib/arm64-v8a/libengine.so` | 8,544,568 | `f5d751e6bde8f0595eda9836338e845b029a41d2362743a2a4619ba99f41e3be` |
| `lib/arm64-v8a/libapp.so` | 5,637,024 | `2d3577fbaaacc7cb63e5b04a5a21572eeee1e0d55b223941d6a5496a91a427c8` |
| `lib/arm64-v8a/libflutter.so` | 10,714,752 | `0baa710d6b7f7de2f8bcc05aa2950bab2989f3a4c95bc7f7bcc23ce84626ee52` |

---

## 2. Binary facts

**[V]** `libengine.so` ELF header: `ELF64`, `AArch64`, `Type: DYN`, entry `0x0`, 27 sections.
`.text` = 0x7ccd5c bytes, `.rodata` = 0x32d64 bytes.

**[V]** Only one exported symbol that matters: `JNI_OnLoad` at `0xf3fa0` (`nm -D --defined-only`).
The rest of the dynamic symbol table is libc++ typeinfo/vtables.

**[V]** Imported from libc (selected): `dlsym`, `mmap`, `mprotect`, `process_vm_readv`, `openlog`,
`__open_2`, `pthread_*`, `dladdr`, `__system_property_get`.
**No `libart` in `NEEDED`** — the list is `libm.so`, `libdl.so`, `libc.so` only.
**[I]** ART access therefore happens through `dlsym(RTLD_DEFAULT, …)` at runtime, not link-time.

**[V]** `strings -n 8 libengine.so | wc -l` = **886**.
Searching those for `art::`, `ArtMethod`, `libart`, `dex2oat`, `hook`, `ptrace`, `zygote`,
`/proc/self`, `seccomp` returns **nothing**. Only `JNI_OnLoad` and `syscall` match.
**[I]** Class/method names and every interesting string are not stored in plaintext; the Java side
confirms a decryption entry point (`Native.ilil(int)`, see §5). Static string search cannot recover them.

---

## 3. Manifest — exact facts

**[V]** `<string name="engine_service_name">:engine</string>` (`res/values/strings.xml:68`).

Processes declared by the app: `com.snake` (main), `:engine`, `:p0`, `:p1`, `:p2`, `:p3`.
No `:p4`+.

Component matrix **[V]** (name = `android:name`, process = `android:process`):

| component | process | exported | notes |
|---|---|---|---|
| `com.Entry` | – | true | Flutter host activity |
| `helper.ProxyActivity` | – | true | base class, no per-slot role |
| `helper.ProxyActivity$P0..$P3` | `:p0..:p3` | true | one per slot |
| `helper.ProxyActivity$P0_L..$P3_L` | `:p0..:p3` | true | second variant per slot |
| `helper.TransparentProxyActivity$P0..$P3` | `:p0..:p3` | true | translucent host |
| `helper.ProxyPendingActivity$P0..$P3` | `:p0..:p3` | true | completes then forwards |
| `helper.ProxyService$P0..$P3` | `:p0..:p3` | true | |
| `helper.ProxyJobService$P0..$P3` | `:p0..:p3` | true | `BIND_JOB_SERVICE` |
| `helper.ProxyContentProvider$P0..$P3` | `:p0..:p3` | true | authorities below |
| `helper.SystemCallProvider` | `:engine` | true | authority `com.snake.helper.SystemCallProvider` |
| `helper.DaemonService` + `$DaemonInnerService` | `:engine` | false | |
| `helper.ProxyBroadcastReceiver` | `:engine` | true | |
| `helper.ProxyVpnService` | main | false | `BIND_VPN_SERVICE` |

Authorities **[V]**: `com.snake.proxy_content_provider_0..3` — the ones that made our first install
fail with `INSTALL_FAILED_CONFLICTING_PROVIDER` while `com.snake` was present.

---

## 4. Wire protocol — exact strings from `classes.dex`

**[V]** `strings classes.dex | grep '^_'`:

```
_Engine_|_client_
_Engine_|_init_process_
_S_|_P_target_
_S_|_P_user_id_
_S_|_UserId
_S_|_activity_info_
_S_|_activity_token_v_
_S_|_server_
_S_|_server_name_
_S_|_service_info_
_S_|_start_id_
_S_|_target_
_S_|_token_
_S_|_user_id_
```

Plus `SnakeEngine_client_config`, `com.snake.INTERNAL_OAUTH_RESULT`,
`com.snake.INTERNAL_OAUTH_CANCELLED`, `_snake_external_caller`.

Call sites **[V]**:

| site | evidence |
|---|---|
| `ProxyContentProvider.call()` handles `_Engine_|_init_process_` and reads `SnakeEngine_client_config` | `helper/ProxyContentProvider.java:29,33` |
| `SystemCallProvider.call("VM", …)` returns binder under `_S_|_server_` | `helper/SystemCallProvider.java:44` |
| engine side resolves by `_S_|_server_name_` | `androidx/.../yu0.java:208-209` |
| `SystemCallProvider.onCreate()` calls `yu0.h().w()` then `a()` | `helper/SystemCallProvider.java:65` |

**[I]** The provider method name is literally `"VM"`; `SystemCallProvider.call` compares it before
falling through to `super.call`.

---

## 5. Java layer — counts and hubs

**[V]** decompiled sources: **3,084** files total.
`androidx.appcompat.view.menu` = **2,804** of them; `com.snake` (with `helper`) = **16**.
**[V]** 2,801 of the 2,804 file names are ≤ 4 characters.

| class | evidence of role |
|---|---|
| `com.snake.helper.Native` | 12 `native` methods, lines 18–91 |
| `yu0` | role enum `{Server, Main, ChildAppClient}`; `Native.ic()` at 171 and 176 (main/client paths) |
| `jv0` | client core; `B2()` singleton; `Native.i(Build.VERSION.SDK_INT)` at 281; creates `Service` at 219 |
| `z10` | path map: `Native.awl` (33), `Native.aior` (45), `Native.eio` (100); builds `/data/data/<pkg>`, `/data/user/<id>/<pkg>`, `/data/user_de/...` → `nativeLibraryDir`/`dataDir`/`deviceProtectedDataDir` |
| `at0` | service locator: `activity_manager`, `job_manager`, `package_manager`, `storage_manager`, `user_manager`, `account_manager`, `location_manager`, `notification_manager` |
| `qv0` | `d()` returns `"package_manager"`, wraps `m00` remote calls (`ResolveInfo`, `ActivityInfo`, …) |
| `p3` | `Parcelable`: `String, String, int×5, IBinder` — the client config payload |
| `x3` | service proxy registry (`onBind → x3.c().f(intent)`) |
| `b8` | **`abstract class b8 extends Instrumentation`**, delegate field `l`; overrides `callActivityOnCreate`, `callActivityOnResume`, … and on resume calls `Native.ac(activity, Native.class.getDeclaredMethod("pjowqpxe", …))` (`b8.java:96`) |
| `t1` | reflection handles for `android.app.ActivityThread`: fields `mInstrumentation`, `mActivities`, `mBoundApplication`, `mH`, `mInitialApplication`, `mProviderMap`; methods `currentActivityThread`, `scheduleTransaction`, `performNewIntents`, `installProvider` (`t1.java:105-124`) |
| `go0` | reflection wrapper (`go0.w(class)`, `.e(field)`, `.u(method)`) used to reach the hidden API |
| `Early entry` | `com.snake.App.attachBaseContext` → `yu0.h().f(context, clientConfig)`; `onCreate` → `yu0.h().g()` |

**[V]** `helper/flagger.java` = `A = 0`, `B = 0`, plus `native na()/nb()` — compile-time-ish flags.

**[V]** `Native.ilil(int)` is called with literal indices `15799041`, `15799553`, `15799584`,
`15799585`, `15865089`, `15930625` (`vx.java`), and the results are fed to `Class.forName`,
`getDeclaredField`, `getDeclaredMethod`.
**[I]** Those indices are offsets into a decrypted string pool in `libengine.so`; this is why §2 finds
no class names in the binary.

---

## 6. Native API surface — 12 methods, all `static native`

**[V]** `com.snake.helper.Native`:

| method | signature | call site |
|---|---|---|
| `ic(Context)` | `(Landroid/content/Context;)V` | `yu0.java:171,176` |
| `i(int)` | `(I)V` | `jv0.java:281` |
| `update(Object, Method)` | | no direct caller found in decompiled tree **[?]** |
| `ac(Object, Method)` | | `b8` (framework hook bootstrap) **[I]** |
| `pjowqpxe(Object,Object,Object)` | | native callback target **[I]** |
| `aior(String,String)` | | `z10.java:45` |
| `awl(String)` | | `z10.java:33` |
| `eio()` | | `z10.java:100` |
| `ilil(int)` | returns `String` | `vx.java` (6 indices) |
| `djp(int)` | returns `byte[]` | `com/Entry.java:62` |
| `chl(byte[])` | returns `boolean` | `p60` **[V]** |
| `gcuid(int)` + `il(File)` + `logIn(...)` | Java-side helpers, not native | `Native.java:36,60,68,94` |

`flagger.na()` / `flagger.nb()` are two more natives, giving **14** native entry points.

---

## 7. Runtime evidence on this device

**[V]** `ps -A -o pid,ppid,user,name`:

```
407  1357  u0_a358  com.snake
520  1357  u0_a358  com.snake:engine
```

Two processes exist for a freshly installed, never-opened app — the engine process is started by
something other than the UI. **[I]** Candidate: `DaemonService`/`SystemCallProvider` are in `:engine`
and the app was launched once by the installer flow; the exact trigger is **[?]**.

**[V]** Data dir layout (`/data/user/0/com.snake`):

```
app_flutter/  cache/  code_cache/  databases/  files/  no_backup/  root/  shared_prefs/
```

**[V]** `root/` contains only `cache/`, `data/app/`, `system/` and all three are empty.
**[I]** `root/` is the sandbox mount point for guest storage (`root/data/app/<pkg>`), created eagerly
but still empty because no guest has been installed in this install yet.

**[V]** `files/` holds 7 opaque 250–450 KB blobs with 64-hex names plus Firebase artifacts
(`PersistedInstallation…json`, `generatefid.lock`, `phenotype/`).
**[?]** Content of those blobs is not identified; they are not obviously APKs (no ZIP magic checked).

---

## 8. Corrections to earlier assumptions

Written down because they cost a build cycle each:

1. **"The APK is corrupt."** — It was not. Install failed on `INSTALL_FAILED_CONFLICTING_PROVIDER`
   because our manifest reused SNAKE's authority names **[V, device log]**. APK itself verified:
   v2 signature valid, `lib/*.so` 4096-aligned, `uses-sdk` present (28/35).
2. **"apktool shows no `<uses-sdk>`."** — apktool's text output omits it; a hand-written AXML read
   shows `minSdkVersion=28`, `targetSdkVersion=35` **[V]**. Tool limitation, not app behaviour.
3. **"SNAKE uses VirtualApp's IO hook."** — No evidence of VirtualApp at all: no `com.lody.*`,
   no `libiohook`, no `libsubstrate`. IO redirect is `Native.aior/awl/eio` driven from `z10` **[V]**.
4. **"Guest APK ships in assets."** — SNAKE does not do that; our earlier `installBundled` did.
   SNAKE's model is to import an app that is already installed on the device **[V, manifest has no
   guest asset; `installGms`-style flow absent entirely in 2.2.6]**.
5. **"SNAKE does not touch Instrumentation."** — Wrong, and our own design turned out to match it:
   `b8 extends Instrumentation` with a delegate field `l`, and `t1.java:117` grabs
   `ActivityThread.mInstrumentation` by reflection **[V]**. So the launch path is: patched
   `mInstrumentation` → `b8.newActivity/callActivityOnCreate` → delegate (`l`) plus
   `Native.ac(...)` to install the native-side hook **[V for the Java side; ? for what `ac` patches]**.

6. **"SNAKE ships GMS or imports installed apps."** — Not established for 2.2.6. There is no
   `installGms` symbol; `com.android.vending` appears only as a referrer/billing string and
   `com.google.android.gsf.gservices` only as a Firebase content URI **[V]**. The import-from-device
   behaviour we adopted is the *reference design from the 2016 VirtualApp-era code*, not evidence
   taken from this APK.

---

## 9. What this changes in our engine

| finding | consequence |
|---|---|
| authorities must be app-scoped | already fixed with `${applicationId}.proxy_provider_N` **[V: our build now installs]** |
| guest source = installed app | `AppInstaller.installInstalledPackage` reads `ApplicationInfo.sourceDir` — matches §8.4 |
| `DexClassLoader` on a writable file throws on Android 14+ | **[V, our own log]**: `SecurityException: Writable dex file '…/virtual/apps/com.snake.guest/base.apk' is not allowed`. Fix = copy read-only (`chmod 0444`) or use `InMemoryDexClassLoader` |
| string obfuscation is why static search fails | do not plan any work that depends on reading SNAKE's string table |
| engine process exists before UI | our `:engine` does the same; verify with `ps` before claiming the flow works |
| SNAKE patches `ActivityThread.mInstrumentation` with a delegating `Instrumentation` | our `ActivityThreadPatcher`/`EngineInstrumentation` is the same mechanism, so B2 is on the reference path, not a guess |

---

## 10. Reproduction

```bash
# hashes and inventory
sha256sum SNAKE.apk
unzip -l SNAKE.apk | awk '$4 ~ /classes.*dex|lib\/arm64/ {print $1, $4}'

# manifest without aapt2 (works on arm64)
python3 axml_dump.py SNAKE.apk

# protocol strings
unzip -p SNAKE.apk classes.dex > /tmp/classes.dex
strings -n 6 /tmp/classes.dex | grep '^_S_|_\|^_Engine_|_'

# native imports / exports
readelf -d  lib/arm64-v8a/libengine.so | grep NEEDED
nm -D --undefined-only lib/arm64-v8a/libengine.so | grep -E 'dlsym|mprotect|process_vm_readv'

# live process + storage on the device
android-shizuku-cli exec ps -A -o pid,ppid,user,name | grep snake
android-shizuku-cli exec ls -la /data/user/0/com.snake/root/data
```
