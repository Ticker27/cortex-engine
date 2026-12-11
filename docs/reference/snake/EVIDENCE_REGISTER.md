# 01 — SNAKE ENGINE 2.2.6 REFERENCE EVIDENCE REGISTER

**Reference:** `SE_2.2.6.apk` / package `com.snake` / version `2.2.6`  
**APK SHA-256:** `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561`  
**Primary analysis bundle:** `blutter-dart-aot-.zip` (contains `LINKAGE.md`, `VERIFICATION.txt`, fragments F1–F8, Ghidra and Blutter outputs)  
**Prepared:** 2026-12-10

---

## 1. Evidence rules

Every statement in this register belongs to one of these classes:

- **[FACT / PROVEN]** directly supported by APK bytes, DEX/ELF structures, manifest data, or a repeatable check recorded by the analysis bundle.
- **[STRONG]** multiple independent observations support the attribution, but the full runtime behavior is not recovered.
- **[PROBABLE]** an interpretation fits the binary evidence but other explanations remain possible.
- **[CANDIDATE]** a lead for later research only; do not implement from this alone.
- **[UNKNOWN]** the current static artifacts do not answer the question.

A class name, string, imported symbol, manifest component, or neighboring object-pool entry is not automatically proof of runtime behavior. A call edge is accepted only when the evidence supports a call/registration/ownership relationship. The linkage bundle explicitly retracts a previous false link from `helperError` to the custom Native class because the string is actually a Flutter framework enum member.

## 2. Artifact identity and package inventory

### 2.1 APK identity

| Property | Observed value | Evidence source |
|---|---|---|
| Package | `com.snake` | Manifest + Dart snapshot string + Blutter object pool. |
| Version name | `2.2.6` | Binary `AndroidManifest.xml`. |
| Version code | Not recovered in the current F3 summary. | F3. |
| Application class | `com.snake.App` | Manifest. |
| Launcher activity | `com.Entry` | Manifest. |
| minSdk / targetSdk | `28 / 35` | Manifest. |
| APK size | `31,456,198` bytes | Materialized Library artifact metadata. |
| ZIP members | `997`; `testzip()` found no bad member | F1. |
| Primary native ABI in the extracted APK | `arm64-v8a` | F1 inventory; three `.so` entries under that ABI. |
| APK SHA-256 | `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561` | Recomputed from `SE_2.2.6.apk`; matches the duplicate `SE_2.2.6(1).apk`. |

The analysis bundle refers to its APK input internally as `SNAKE.apk`; its F1 SHA-256 matches the `SE_2.2.6.apk` materialized from the Library.

### 2.2 APK payload

| Member | Size | SHA-256 | Interpretation |
|---|---:|---|---|
| `classes.dex` | 3,881,048 | `e2b1fb586a9a85b4f094340458ea350eb1faafd602b8a4a287d4b3b97297af11` | Android/Java/Kotlin component and JNI declarations. |
| `lib/arm64-v8a/libapp.so` | 5,637,024 | `2d3577fbaaacc7cb63e5b04a5a21572eeee1e0d55b223941d6a5496a91a427c8` | Dart AOT snapshot/application logic. |
| `lib/arm64-v8a/libengine.so` | 8,544,568 | `f5d751e6bde8f0595eda9836338e845b029a41d2362743a2a4619ba99f41e3be` | Custom native library. |
| `lib/arm64-v8a/libflutter.so` | 10,714,752 | `0baa710d6b7f7de2f8bcc05aa2950bab2989f3a4c95bc7f7bcc23ce84626ee52` | Flutter engine library. |
| `AndroidManifest.xml` | — | `3471243c394371496cfdab37eb7a2ccd33389612b221a39c51148267ef9440a0` | Component declarations and package metadata. |

F1 confirms all three loose `.so` copies in the analysis repository are byte-identical to the APK members. The linkage report therefore treats its DEX, `libapp.so`, `libengine.so`, and `libflutter.so` observations as belonging to one build.

### 2.3 Manifest component surface

F3 records **184 permission declarations** and **51 Android components**. Declarations include network, wake-lock, foreground-service, camera, location, storage, phone, contacts, SMS, account, overlay/management, package query/install/delete, and vendor-specific permissions.

**Important:** a manifest declaration is not proof that Android granted the permission, that the app actually used it, or that a privileged permission is available to a normal third-party application. Do not infer effective privilege from the permission list alone.

The 51 components include these groups:

| Component family | Observed members / pattern | What can be stated |
|---|---|---|
| Host entry | `com.Entry`, `com.snake.App` | Flutter Android host entry and Application class. |
| System bootstrap | `com.snake.helper.SystemCallProvider` | A provider endpoint exists; its complete protocol is not recovered here. |
| Proxy activities | `ProxyActivity`, plus `ProxyActivity$P0..P3` and `$P0_L..P3_L` | Slot-indexed activity entry points exist. |
| Other activity proxies | `TransparentProxyActivity$P0..P3`, `ProxyPendingActivity$P0..P3` | Additional slot-indexed Activity component families exist. |
| Proxy services | `ProxyService$P0..P3` | Slot-indexed Service components exist. |
| Proxy providers | `ProxyContentProvider$P0..P3` | Slot-indexed Provider components exist. |
| Proxy jobs | `ProxyJobService$P0..P3` | Slot-indexed JobService components exist. |
| Background / network | `DaemonService`, `DaemonService$DaemonInnerService`, `ProxyVpnService` | These component declarations exist; detailed behavior is not proven by the manifest alone. |
| Broadcast | `ProxyBroadcastReceiver` | A proxy receiver exists; the routing contract is not recovered. |
| Utility UI / files | `InternalWebBrowser`, `FileProvider`, other providers | Supporting components are present. |

**[UNKNOWN]** The F3 summary lists component names but does not preserve all component attributes (for example, every `android:process`, `exported`, permission, intent filter, or launch mode). Obtain a complete decoded manifest before designing exact process and security behavior.

---

## 3. Observed high-level runtime structure

The following is a conservative synthesis. A solid arrow means an observed load/registration/component relationship; a dotted arrow means a plausible boundary whose detailed contract is not recovered.

```text
Android OS
   |
   +--> com.Entry / com.snake.App
   |       |
   |       +--> System.loadLibrary("engine") --> libengine.so
   |       |
   |       +--> Flutter host -----------------> libflutter.so
   |                                              ^
   |                                              |
   |                                       libapp.so (Dart AOT)
   |
   +--> manifest-declared proxy component families (P0..P3)
             |
             +--> ProxyActivity / Transparent / Pending Activity
             +--> ProxyService
             +--> ProxyContentProvider
             +--> ProxyJobService

classes.dex: custom Native / flagger declarations
             |
             +---- RegisterNatives through JNIEnv table ----> libengine.so

Dart AOT MethodCall closures (_pfc / _cec / _eec)
             . . . platform-channel boundary . . .
Android host / Java component layer

libengine.so . . . native runtime / protection / hook behavior . . . Android process
```

The APK evidence supports the presence of these layers. It does **not** prove that each Dart handler directly calls a specific custom JNI method, nor does it reveal the exact channel name or complete command payloads.

## 4. Java / DEX layer and JNI declarations

### 4.1 DEX inventory

F2 reports:

- 5,448 classes
- 34,990 method IDs
- 20,037 strings
- 54 native declarations total: 13 custom declarations and 41 `FlutterJNI` declarations.

The custom declarations are concentrated in two classes:

**`Lcom/snake/helper/Native;` — 11 declarations**

| Native name | Descriptor |
|---|---|
| `ac` | `(Ljava/lang/Object;Ljava/lang/Object;)V` |
| `aior` | `(Ljava/lang/String;Ljava/lang/String;)V` |
| `awl` | `(Ljava/lang/String;)V` |
| `chl` | `([B)Z` |
| `djp` | `(I)[B` |
| `eio` | `()V` |
| `i` | `(I)V` |
| `ic` | `(Landroid/content/Context;)V` |
| `ilil` | `(I)Ljava/lang/String;` |
| `pjowqpxe` | `(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V` |
| `update` | `(Ljava/lang/Object;Ljava/lang/reflect/Method;)V` |

**`Lcom/snake/helper/flagger;` — 2 declarations**

| Native name | Descriptor |
|---|---|
| `na` | `()V` |
| `nb` | `()V` |

The names are obfuscated. Their semantic purpose must not be inferred from the method names alone.

### 4.2 Dynamic JNI registration — strongest native linkage finding

F2/F4 show no `Java_*` JNI exports in `libengine.so`; 48 meaningful DEX identifiers were searched as exact byte strings in the library and none were found. Therefore custom native methods cannot be resolved through ordinary name-based `Java_*` exports and must use dynamic registration.

F4 finds three calls through `JNIEnv` function-table slot **215 (`+0x6b8`)**:

| Site | `nMethods` | Class attribution | Confidence / reason |
|---:|---:|---|---|
| `0xb0140` | 1 | `Native` | Probable: no local `FindClass`; assigned by remaining declaration count. Eight-byte decode-loop bound matches `pjowqpxe`. |
| `0xb40a8` | 2 | `flagger` | Probable: no local `FindClass`; assigned by declaration count. Decode-loop bounds match `na`, `nb`, and `()V`. |
| `0xf3a08` | 10 | `Native` | Strong: local `FindClass`; a 23-byte decode loop matches the length of `com/snake/helper/Native`. |
| **Total** | **13** | 11 + 2 declarations | Count matches the 13 custom DEX declarations exactly. |

One function pointer is recovered at `0x81eeb0` inside the executable non-standard section `.mytext` (`0x81eeac..0x81efa0`). A short stub calls `FromReflectedMethod` and forwards a reflected `Method` parameter. Its shape matches the only declaration taking `java.lang.reflect.Method`, `Native.update(Object, Method)`. This is a **probable signature match**, not a complete recovery of the method's behavior.

### 4.3 Dynamic registration and obfuscation notes

- The `JNINativeMethod` arrays are assembled at runtime (stack or `.bss`) rather than stored as plaintext symbol tables.
- `JNI_OnLoad` is exported, but the analysis finds no `JNIEnv` registration-slot calls inside `JNI_OnLoad` itself.
- F4/F4c observe raw `mmap` calls requesting `PROT_READ|WRITE|EXEC` anonymous memory and synthesized AArch64 branch opcodes; the report interprets this as runtime-generated trampoline/stub behavior.
- The static report does not recover all generated code or all method pointers.

**Architecture lesson:** the reference uses an explicit Java-to-native boundary, but its dynamic/obfuscated implementation is a reverse-engineering complication, not a design requirement. Cortex should prefer a small, explicit, versioned JNI surface with auditable registration tables and safe memory permissions. Do not reproduce RWX allocation or conceal method names simply because the prototype contains them.

### 4.4 Uncalled native declarations

F2 records zero direct DEX invoke sites for `flagger.na()` and `flagger.nb()`. Possible explanations include dead code, reflection, or invocation from another layer. All remain hypotheses.

---

## 5. Native `libengine.so`

### 5.1 ELF identity

| Property | Value |
|---|---|
| SONAME | `libengine.so` |
| Build ID | `1012c2caf5541be356d42b83494cc9bfe6bb1837` |
| Imports | 136 undefined dynamic symbols |
| Exports | 17 defined dynamic symbols |
| JNI export | `JNI_OnLoad` at `0xf3fa0` |
| `Java_*` exports | 0 |
| Non-standard executable section | `.mytext`, address `0x81eeac`, size `0xf4` (244 bytes) |

Notable imports include `__system_property_get`, `dl_iterate_phdr`, `dladdr`, `dlsym`, `getaddrinfo`, `getauxval`, `ioctl`, `mmap`, `mprotect`, `prctl`, `process_vm_readv`, and `pthread_create`.

These imports show available capabilities (system property reads, ELF enumeration, address lookup, dynamic symbol lookup, process control, memory mapping, cross-process reads, and thread creation). An import is **not** proof that a feature is used in a particular path or for a particular purpose.

### 5.2 Runtime initialization and constructors

F4 reports 44 `.init_array` entries. Their on-disk slot values are supplied by `R_AARCH64_RELATIVE` relocations; all 44 targets land in `.text`. Thirty-seven share an identical 16-byte prologue across a large code range.

Ghidra independently agrees with the 44 target addresses after a measured `0x100000` image-base adjustment, but it did not decompile the constructors: 37 timed out and 7 had no function. The constructor behavior is therefore substantially unresolved.

### 5.3 Self-inspection evidence

Blutter's Dart object pool contains `/proc/self/maps` and a regex that parses mapping rows in nearby pool entries. This is evidence that a Dart routine likely reads process mappings. However:

- the corresponding closure is not disassembled in the supplied Blutter assembly excerpt;
- object-pool adjacency is not a call graph;
- no cross-library reference proves that it is paired with the native imports.

The native imports `dl_iterate_phdr`, `prctl`, and `process_vm_readv` have a similar self-inspection / process-inspection theme, but a direct Dart-to-native relationship is **probable at most**, not proven.

---

## 6. Flutter / Dart AOT layer

### 6.1 Version pairing

F5/F6 and the Blutter build log agree on:

- Dart version: **3.5.4**
- Snapshot version: `80a49c7111088100a233b2ae788e1f48`
- Target: Android arm64
- Features: `product no-code_comments dwarf_stack_traces_mode dedup_instructions no-tsan no-msan arm64 android compressed-pointers`

The snapshot version occurs in both the Dart VM/isolate snapshot records in `libapp.so` and in `libflutter.so`. All 11 `PlatformConfigurationNativeApi::*` identifiers referenced by `libapp.so` are also found in `libflutter.so`. This is independent evidence that the Dart snapshot and Flutter engine belong together.

### 6.2 Blutter output scale

F8 reports:

- 18,786 object-pool entries
- 3,623 distinct string values
- 19,568 object descriptions
- 672 disassembled Dart files
- Frida JS output of 210,024 bytes

The names remain heavily obfuscated (`_pfc`, `_cec`, etc.); the assembly and object pool are more useful than strings alone.

### 6.3 Platform-channel evidence

The Blutter output identifies three closures with a `MethodCall` parameter:

| Closure | Blutter file / line | Type |
|---|---|---|
| `_pfc` | `output/blutter/asm/Ieg.dart:379` | `Future<dynamic> _pfc(dynamic, MethodCall)` |
| `_cec` | `output/blutter/asm/Ieg.dart:468` | `Future<bool> _cec(dynamic, MethodCall)` |
| `_eec` | `output/blutter/asm/Ieg.dart:471` | `Future<dynamic> _eec(dynamic, MethodCall)` |

They are spread across two Dart library IDs. This establishes that MethodCall-handler closures exist. It does **not** reveal the channel name, method-name vocabulary, argument schema, response contract, or a proven call into `com.snake.helper.Native`.

**Do not copy or invent a channel contract based on these three closure names.** Recover the strings and call sites before claiming compatibility.

### 6.4 Exact strings and endpoint classification

The two exact application endpoint strings classified by the extractor as `c2_endpoint` are:

- `https://rest.snakeseller.com/api/request/`
- `https://www.snakeengine.com/topup/`

The URLs are exact Dart object-pool strings. Their complete request/response semantics and runtime call sites are not recovered in this summary; treat them as observed endpoints, not as a complete backend API specification.

Other pool evidence includes social links (Discord, Telegram, WhatsApp, Facebook), `flagsapi.com`, and an Imgur support sentence. The analysis classifies Imgur as user-facing support text, not an exfiltration endpoint.

Store strings for APKPure and Google Play are stored with regex-escaped question marks; the report concludes they are patterns used for matching, not direct links to open.

### 6.5 Version-lock / access-token strings

- Two app-specific version compatibility strings are identified: a game-version-not-supported message and an unofficial-version message.
- Ten additional “not supported” matches are Flutter framework strings, not app version checks.
- Strings such as `clientAuth`, `apiToken`, `clientVersion`, `signature`, `ENCRYPTED_SIZE`, and `encryptedData` were not confirmed as object-pool HTTP headers. The `clientAuth`/`apiToken`/`clientVersion`/`signature` header hypothesis is rejected by the evidence bundle.
- `access token`, `Access Token`, `authorization`, and `deviceId` occur as strings; their presence alone does not reveal a storage or authentication protocol.

---

## 7. Cross-fragment evidence quality

The linkage bundle reports:

- **93 nodes / 136 links**
- **111 proven**, **9 strong**, **15 probable**, **1 candidate** links
- **45/45 verification checks passed**
- Ghidra corroboration: 26/26 section table agreements, matching dynamic symbol counts, 44/44 `.init_array` target matches after measured rebasing
- Blutter corroboration: actual MethodCall closures and a snapshot build log matching the binary snapshot version

This is a strong, cross-file evidence chain. It does not mean the prototype's full runtime is recovered: the tool report explicitly records unresolved native constructors, dynamic code, and unlinked method/channel behavior.

### 7.1 False positives removed by the analysis

The handoff teams must preserve these corrections:

1. `helperError` is a Flutter InputDecorator enum member, not a reference to `com.snake.helper.Native`.
2. `clientAuth`, `apiToken`, `clientVersion`, `signature` are not proven HTTP headers; the header scan found zero pool hits.
3. Flutter documentation URLs inside Flutter error messages are not application API endpoints.
4. Imgur URLs are inside user-facing support text, not demonstrated telemetry or exfiltration.
5. APKPure / Google Play strings are escaped patterns, not confirmed links the application opens.
6. `/proc/self/maps` and the nearby regex are evidence of a likely reader, but pool adjacency is not a call graph.

---

## 8. Reference-derived architecture requirements for Cortex

These are **design implications**, not claims that every prototype implementation detail is known.

| Ref ID | Evidence | Cortex design implication |
|---|---|---|
| E-01 | Four families of slot-indexed proxy components exist for Activities, Services, Providers, and Jobs. | Represent each guest slot as a managed runtime boundary; use one lifecycle contract for every component adapter. |
| E-02 | A distinct `SystemCallProvider` and per-slot `ProxyContentProvider` families are declared. | Bootstrap and service-resolution endpoints must be explicit, versioned, and tested before guest Activity launch. Exact prototype protocol remains unknown. |
| E-03 | 13 custom JNI declarations dynamically registered by `libengine.so`. | Keep JNI small and typed; version the native surface; test registration/ABI compatibility independently of Guest Activity launch. |
| E-04 | Flutter host (`libapp` + `libflutter`) and three MethodCall closures. | Keep Host/Dart as presentation and command adapter; put runtime authority behind a stable API/IPC contract. Channel identity is not recovered from the prototype. |
| E-05 | Custom native library has process/memory/ELF inspection capabilities. | Treat Native Runtime as a separate subsystem with security review and device tests; do not infer or clone anti-tamper behavior. |
| E-06 | Snapshot and engine version pairing is verifiable. | Pin and verify native/runtime build compatibility in CI; do not combine arbitrary `libapp.so` and `libflutter.so` builds. |
| E-07 | The prototype declares a large proxy component surface. | Implement components incrementally; do not claim full Android compatibility because a component class exists in the manifest. |
| E-08 | Full semantics remain unresolved for several JNI methods and native constructors. | Keep uncertain features behind explicit interfaces and defer implementation until evidence or a product requirement exists. |

---

## 9. What remains unknown — do not guess

1. The exact Dart MethodChannel name(s), method names, payload schemas, and mapping to Java/Kotlin calls.
2. Semantic purpose of all 11 `Native` methods and both `flagger` methods.
3. Complete native implementation behind the 44 `.init_array` entries.
4. Exact logic of all runtime-generated / RWX stubs and the remaining dynamic JNI function pointers.
5. Full process assignment and per-component manifest attributes for all 51 components.
6. Exact slot allocation, owner identity, generation, release, crash-recovery, and reuse semantics.
7. Exact guest data/app paths, redirection rules, package install/uninstall process, and multi-user policy in the reference.
8. Whether `SystemCallProvider` exposes binder resolution, service management, or another contract; its name is only a clue.
9. Whether `DaemonService` / `ProxyVpnService` implement persistence, routing, process keep-alive, or other functions.
10. Whether the Dart `/proc/self/maps` reader and the native inspection imports cooperate, and for what purpose.
11. Whether the reference's endpoints are login, telemetry, command, update, licensing, or another type of backend beyond their literal URL strings.
12. Whether `flagger` methods are dead code, reflective, Dart-triggered, or invoked from a dynamic native path.

**Recommended reverse-engineering follow-up:** collect a complete decoded manifest (all attributes), map all MethodChannel setup sites and string constants, recover the `Native` Java/Kotlin call-site contexts, inspect the `SystemCallProvider` and proxy component call graphs, and use controlled runtime tracing only where static evidence cannot close the path.

---

## 10. Evidence index and reproducibility files

Inside `blutter-dart-aot-.zip`:

| File | Purpose |
|---|---|
| `fragments/F1_apk_inventory.txt` | APK provenance, payload hashes, ZIP integrity. |
| `fragments/F2_dex_natives.txt` | DEX inventory, native declarations, Java load sites, caller list. |
| `fragments/F3_manifest.txt` | Decoded manifest, permissions, components, metadata. |
| `fragments/F4_libengine_jni.txt` | ELF identity, JNI registration sites, imports, `.init_array`, dynamic code evidence. |
| `fragments/F4b_libengine_mytext.asm` | Recovered `.mytext` stub assembly. |
| `fragments/F4c_libengine_JNI_OnLoad.asm` | Disassembly around the exported JNI_OnLoad. |
| `fragments/F4d_libengine_regnatives_windows.asm` | Instruction windows around three RegisterNatives sites. |
| `fragments/F5_libapp_dart.txt` | Dart snapshot identity, app strings, API references. |
| `fragments/F6_libflutter_version.txt` | Flutter engine identity and snapshot pairing. |
| `fragments/F7_ghidra_libengine.txt` | Independent Ghidra corroboration and its failure limits. |
| `fragments/F8_blutter_libapp.txt` | Blutter object-pool and Dart MethodCall findings. |
| `LINKAGE.md` | Combined cross-fragment graph and interpretation. |
| `VERIFICATION.txt` | 45 automated consistency checks. |
| `links.csv` / `links.json` | Machine-readable evidence graph. |

### Reproduction requirement for future agents

Before re-running a tool or updating a conclusion:

1. Verify the APK SHA-256 above.
2. Verify each `.so` extracted from the APK against F1 hashes.
3. Record tool version, command line, output hash, and input hash.
4. Preserve confidence labels and negative findings.
5. Never overwrite a prior evidence bundle; version the new run and compare graph changes.
