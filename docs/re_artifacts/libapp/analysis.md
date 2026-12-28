# วิเคราะห์ `libapp.so` — Flutter/Dart AOT snapshot (Snake Engine v2.2.6)

> ต้นฉบับ (อ่านอย่างเดียว): `/data/user/0/ai.antigem/files/home/.antigem/uploads/1c803bcdf8d6433b/libapp.so`  
> ขนาด 5,637,024 ไบต์; SHA-256 `2d3577fbaaacc7cb63e5b04a5a21572eeee1e0d55b223941d6a5496a91a427c8`  
> ขอบเขต: **static only** — ไม่รันบนอุปกรณ์/emulator, ไม่ได้ตัดสินเจตนา (malicious/benign) และไม่ได้ยืนยันพฤติกรรม runtime  
> หมายเหตุ: วิเคราะห์ `libapp.so` เป็นหลัก; ต่อมาได้ตรวจ **APK เต็ม** (`Snake Engine_2.2.6.apk`) ซึ่งมี `lib/arm64-v8a/libapp.so` **byte-identical** กับไฟล์แนบนี้ และมี `lib/arm64-v8a/libflutter.so` (10,714,752 B, SHA-256 `0baa710d6b7f7de2f8bcc05aa2950bab2989f3a4c95bc7f7bcc23ce84626ee52`) + `resources.arsc` + assets ครบ — หลักฐานเวอร์ชัน Flutter/Dart ที่เพิ่มใน §2.1/§7.2 มาจาก `libflutter.so` และ external metadata (`apk/flutter_version_evidence.json`)

## 1. สรุป

- `libapp.so` เป็น ELF AArch64 ที่ฝัง **Dart AOT snapshot** (`_kDartVmSnapshotData`, `_kDartIsolateSnapshotData`, `_kDartVmSnapshotInstructions`, `_kDartIsolateSnapshotInstructions`) และ Build ID ของ snapshot
- Snapshot hash `80a49c7111088100a233b2ae788e1f48` ใช้ยืนยัน **Dart 3.5.4** ได้จาก Blutter 3.5.4 ที่ build/run สำเร็จ (§3.2) และจาก **Dart VM version string โดยตรงใน `libflutter.so`**: `3.5.4 (stable) (Wed Oct 16 16:18:51 2024 +0000) on "android_arm64"` ที่ file offset `0x1fa533` (`apk/libflutter_strings.txt` บรรทัด 25500) — **Dart 3.5.4 เป็น direct evidence**; ส่วน **Flutter framework 3.24.5 เป็น inference** จาก engine revision `a18df97ca57a249df5d8d68cd0820600223ce262` ที่ offset `0x1ec6e7` ตรงกับ `bin/internal/engine.version` ของ tag `3.24.5` (official release JSON ระบุ Flutter 3.24.5 stable ใช้ Dart SDK 3.5.4) — ดู §2.1
- **Blutter 3.5.4 ทำงานสำเร็จ** หลังแก้ linker error `__android_log_vprint`; ได้ `pp.txt` (object pool), `objs.txt`, `asm/` 672 ไฟล์, `ida_script/` และ `blutter_frida.js` — **ไม่มี `dump.dart`**
- ข้อความใน Dart object pool ยืนยันธุรกิจหลัก: seller login/access token, seller ID, การสร้าง/activate key, device ID/subscription/shared device, top-up/transactions, การอัปโหลดรูปโปรไฟล์ไป `https://rest.snakeseller.com/api/request/?action=upload_profile_image` และลิงก์ภายนอก (top-up, Play Store, APKPure, flagsapi, Discord/Telegram/WhatsApp/Facebook)
- การ scan แบบ heuristic ด้วย Capstone พบ direct object-pool references **4,881 รายการใน 696 ฟังก์ชัน**; คัดเฉพาะ 21 PP offset สำคัญที่ผูกกับฟังก์ชันที่มีชื่อ/ที่อยู่จาก Blutter ได้ **24 แถว** บันทึกใน `dart_business_xrefs.tsv`
- **ข้อจำกัดสำคัญ**: Blutter disassemble body ที่มีขนาดจริงได้เพียง **98 เมธอดใน 39 ไฟล์**; อีก **1,645 เมธอด** เป็น `size: -0x1`; การผูก xref กับชื่อฟังก์ชันใช้ "ฟังก์ชันเริ่มต้นที่ใกล้ที่สุด" จึงอาจผูกผิดช่วง/เมธอดได้ ต้องอ่าน confidence ในรายงานนี้

## 2. ELF และ snapshot metadata

- ELF AArch64, `.note.gnu.build-id` ที่ `0x1c8` ขนาด `0x20`, Build ID `63956a450772e13c10d2440539822110`
- Sections หลัก: `.rodata` `0x200`/`0x1545c0`; `.text` `0x160000`/`0x3fc3e0`; `.bss` `0x560000`/`0x20`; `.dynamic` `0x560020`/`0x60`
- รายละเอียด ELF/symbol/sections อยู่ใน `elf_header.txt`, `sections.txt`, `program_headers.txt`, `dynamic.txt`, `dynsym.txt`, `notes.txt`, `snapshot_meta.json`

| ส่วน snapshot | file offset | ขนาด (ไบต์) | หมายเหตุ |
|---|---:|---:|---|
| `_kDartSnapshotBuildId` | `0x1c8` | 32 | Build ID ของ snapshot |
| `_kDartVmSnapshotData` | `0x200` | 16,032 | VM snapshot data |
| `_kDartIsolateSnapshotData` | `0x40c0` | 1,378,048 | Isolate snapshot data |
| `_kDartVmSnapshotInstructions` | `0x160000` | 92,944 | VM instructions |
| `_kDartIsolateSnapshotInstructions` | `0x176b40` | 4,085,920 | Dart AOT isolate instructions |

- Header ของทั้ง VM และ isolate snapshot: magic `0xdcdcf5f5`, snapshot hash `80a49c7111088100a233b2ae788e1f48`; flags: `product no-code_comments dwarf_stack_traces_mode dedup_instructions no-tsan no-msan arm64 android compressed-pointers`
- ไฟล์ blob แยกที่สกัดไว้: `snapshot_build_id.bin`, `vm_snapshot_data.bin`, `isolate_snapshot_data.bin`, `vm_snapshot_instructions.bin`, `isolate_snapshot_instructions.bin`

### 2.1 หลักฐานเวอร์ชัน Flutter/Dart จาก `libflutter.so` ใน APK เต็ม

- `libflutter.so`: 10,714,752 B, SHA-256 `0baa710d6b7f7de2f8bcc05aa2950bab2989f3a4c95bc7f7bcc23ce84626ee52`; `.note.gnu.build-id` BuildID `67d6564b8d334123ab2f76cbe8615dc2688a7cf8`; NDK r26b (build `10909125`); `.comment` Linker Fuchsia LLD 18.0.0 / Android clang 17.0.2; SONAME `libflutter.so`; `BIND_NOW` + `NOW`; `GNU_RELRO`; dynsym 511 entries = 465 UND (รวม null entry, weak NOTYPE 5, OBJECT 2, FUNC 457) + 46 defined (44 GLOBAL FUNC, NOTYPE 1, OBJECT 1); `JNI_OnLoad` ที่ `0x45aac4` size 3,924 (`0x45aac4..0x45ba18`); รายละเอียด `apk/libflutter_elf.txt`, `apk/libflutter_dynsym.txt`
- **Dart VM (direct string evidence)**: `3.5.4 (stable) (Wed Oct 16 16:18:51 2024 +0000) on "android_arm64"` ที่ file offset `0x1fa533` (line 25500 ของ `apk/libflutter_strings.txt`) → Dart 3.5.4, stable, build date 2024-10-16, target android_arm64 — **ความเชื่อมั่นสูง (direct)**
- **Engine revision string**: `a18df97ca57a249df5d8d68cd0820600223ce262` ที่ file offset `0x1ec6e7`; ตรงกับ `bin/internal/engine.version` ของ Flutter tag `3.24.5` (tag `3.24.4` ใช้ `db49896cf25ceabc44096d5f088d86414e05a7aa`); official release JSON: Flutter `3.24.5` stable (release date 2024-11-14) ใช้ `dart_sdk_version=3.5.4`; GitHub commit ของ engine `a18df97...` (2024-11-13) มี subject `[CP] Roll Skia to 93461bed7394e3c554125b0c50b00fb81eea42c6 (#56545)` — และใน `libflutter.so` พบ hex `93461bed7394e3c554125b0c50b00fb81eea42c6` ที่ file offset `0x1eb1f9` ด้วย (สอดคล้องกับ Skia roll ของ engine commit นั้น)
- **ข้อจำกัดของ inference**: ไม่มี raw string `3.24.5`, `Flutter 3`, หรือ `Dart 3.5.4` ใน APK ทั้งไฟล์; hex `a18df97...`/`93461bed...` อยู่ใน `.rodata` ติดกับสตริง crypto/OID (เช่น `ANSI X9.62`, `PBKDF2`) และยังไม่มี direct code xref ว่าเป็น field ไหน → สรุป **Flutter framework 3.24.5 เป็น heuristic/external-mapping inference (กลาง-สูง)**; ส่วน **Dart VM 3.5.4 เป็น direct string (สูง)** และ snapshot hash `80a49c...` เข้ากันได้กับ Dart 3.5.4
- หลักฐานภายนอก/หลักฐานไฟล์: `apk/flutter_version_evidence.json` (official release JSON extract + engine.version + commit metadata + offsets), `apk/libflutter_strings.txt`; แหล่ง: `https://storage.googleapis.com/flutter_infra_release/releases/releases_linux.json`, `https://raw.githubusercontent.com/flutter/flutter/<tag>/bin/internal/engine.version`, GitHub API `repos/flutter/engine/commits/a18df97...`

## 3. Blutter: การ build/run และความครบของผลลัพธ์

### 3.1 Dart 3.7.2 (ไม่ตรง hash — ใช้ไม่ได้)

- Build Dart 3.7.2 ล้มเหลว 2 ครั้งเรื่อง build env (`capstone.h not found`, `__android_log_vprint` undefined) → แก้ด้วย pkg-config override, stub `__android_log_vprint` และ symlink `libcapstone.so.5` → build/install ผ่าน
- รันกับ `libapp.so` แล้วจบด้วย `exception: Wrong full snapshot version, expected 'd91c0e6f35f0eb2e44124e8f42aa44a7' found '80a49c7111088100a233b2ae788e1f48'` (exit 1; `blutter_run.log`) → ยืนยันว่า snapshot ไม่ใช่ Dart 3.7.2

### 3.2 Dart 3.5.4 (สำเร็จ)

1. Build Dart 3.5.4 ครั้งแรก compile ผ่านถึงขั้น link (`[22/22] Linking CXX executable blutter_dartvm3.5.4_android_arm64`) แต่ล้มเหลวที่ `ld.lld: error: undefined symbol: __android_log_vprint` (อ้างจาก `os_android.cc`/`syslog_android.cc`); ninja จบด้วย exit 1 — หลักฐาน `blutter_build_354.log:709-739`
2. เพิ่ม stub object (`log_stub.o` ที่ให้สัญลักษณ์ `__android_log_vprint`) เข้า static archive ของ Dart VM แล้ว link/install ใหม่ด้วย `ninja` + `cmake --install .` — สำเร็จ (exit 0); binary ที่ใช้คือ `/data/user/0/ai.antigem/files/home/.local/re-tools/blutter/bin/blutter_dartvm3.5.4_android_arm64` (4,376,064 ไบต์)
3. รัน Blutter 3.5.4 กับ `libapp.so` สำเร็จ (exit 0): `libapp is loaded at 0x7939b52000`, `Dart heap at 0x7800000000`, ผ่านขั้น `Analyzing the application` → `Dumping Object Pool` → `Generating application assemblies` → `Generating Frida script` — หลักฐาน `blutter_run_354.log` (6 บรรทัด)

### 3.3 Output inventory (`blutter_out_354/`, รวม 7.6 MB)

| ไฟล์/ไดเรกทอรี | ขนาด/จำนวน | เนื้อหา |
|---|---:|---|
| `pp.txt` | 1,050,838 ไบต์, 32,352 บรรทัด | Object pool: **18,786 PP entries** (offset ไม่ซ้ำ 18,786), ในนั้นเป็น `String:` **6,915 รายการ**; offset เป็น **PP-relative** ไม่ใช่ file offset |
| `objs.txt` | 280,061 ไบต์, 19,568 บรรทัด | Object/class dump จาก Blutter |
| `asm/` | 672 `.dart` ไฟล์ | 670 ไฟล์ใน `asm/` (แอป) + 2 ไฟล์ใน `asm/flutter/` (`message_codec.dart`, `platform_channel.dart`) |
| `ida_script/addNames.py` | 2,824,489 ไบต์, 43,705 บรรทัด | `set_name` 7,976 บรรทัด ครอบคลุม 5,647 ที่อยู่ไม่ซ้ำ; `add_func` 3,066 บรรทัด |
| `ida_script/ida_dart_struct.h` | 420,796 ไบต์, 19,066 บรรทัด | IDA structure definitions |
| `blutter_frida.js` | 210,024 ไบต์, 4,123 บรรทัด | Frida script ที่ Blutter สร้าง |
| `dump.dart` | **ไม่มีไฟล์** | Blutter 3.5.4 ไม่ได้สร้างไฟล์นี้ |

### 3.4 ความครบของ disassembly (`asm/`)

- Method headers ที่มี comment `// ** addr: ..., size: ...`: **1,743**
  - body ที่มีขนาดจริง (`size > 0`): **98 เมธอด ใน 39 ไฟล์**
  - `size: -0x1` (ไม่มี body ที่ Blutter แสดง): **1,645 เมธอด**
- ตัวอย่างไฟล์ที่มี positive-size body: `Kkg.dart`, `Xkg.dart`, `kkg.dart`, `Ieg.dart`, `Beg.dart`, `bfg.dart` ฯลฯ
- **ไม่มี `dump.dart` และไม่มี high-level Dart decompilation** — ชื่อคลาส/เมธอดเป็นชื่อ obfuscate จาก snapshot (`_Bpa`, `_Ypa`, `_Wpa`, `_bqa`, `_spa`, `_zpa`, `_mpa`, `_ioa` ฯลฯ)

## 4. Object-pool strings และความหมายเชิงธุรกิจ

> หมายเหตุ: `pp+0x...` คือ offset ใน object pool (`pp.txt`) **ไม่ใช่ file offset** ใน `libapp.so`; สตริงในไฟล์ต้นฉบับดูได้ใน `strings_with_offsets.txt` (file offset) แต่รายงานนี้ใช้ `pp+` เพื่อผูกกับ xref ของ Blutter โดยตรง

### 4.1 Upload flow (profile image / multipart)

Object-pool metadata (`pp.txt`) แสดงความเชื่อมโยงโดยตรง:
- `pp+0x139c8`: `AnonymousClosure: (0x2f8998), in [Kkg] _Bpa::<anonymous closure> (0x2f8928)`
- `pp+0x139f0`: `AnonymousClosure: (0x533110), in [Kkg] _Bpa::<anonymous closure> (0x2f8928)`
- `pp+0x13960`: `AnonymousClosure: (0x2f7aac), of [Kkg] _Bpa`

| PP offset | String (ตามที่ปรากฏใน `pp.txt`) | ความหมาย/บทบาท | หลักฐาน xref | ความเชื่อมั่น |
|---|---|---|---|---:|
| `pp+0x139b0` | `"profile_image"` | ชื่อฟิลด์/คีย์รูปโปรไฟล์ | `0x2e8c78` (`Dkg__mpa::_anon_closure_2e854c`), `0x2f84c4` (`Kkg__Bpa::_anon_closure_2f7aac`) | สูง (string+xref direct) / กลาง (semantic) |
| `pp+0x139d8` | `"https://rest.snakeseller.com/api/request/"` | base URL ของ seller API | `0x2f8a64` (`Kkg__Bpa::_anon_closure_2f8998`) | สูง (string+xref direct) |
| `pp+0x139e0` | `"\?action=upload_profile_image"` | query action สำหรับอัปโหลดรูปโปรไฟล์ (อยู่ถัดจาก URL base 16 ไบต์) | `0x2f8a74` (ฟังก์ชันเดียวกัน) | สูง (string+xref direct) |
| `pp+0x139f8` | `"success"` | ข้อความผลลัพธ์ที่ถูกนำไปเทียบ/ประมวลผล | `0x533148` (`Kkg__Bpa::_anon_closure_533110`, body size `0x188`) | สูง (positive body + xref) |
| `pp+0x13a38` | `"----WebKitFormBoundary"` | รากของ multipart boundary | `0x52d578`; อยู่ในช่วง `0x52d42c` (`AllocaterqaStub_52d42c`) — **ไม่ทราบเจ้าของที่แน่ชัด** | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a40` | `"multipart/form-data; boundary="` | multipart Content-Type | `0x52d658` (ช่วงเดียวกัน) | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a48` | `"Content-Type"` | HTTP header | `0x52d680` (ช่วงเดียวกัน) | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a50` | `"--"` | ตัวคั่น multipart | `0x52d6ac` (ช่วงเดียวกัน; ยังพบใน `Bkg__hpa::_anon_closure_2dde7c` ที่ `0x2ddfb4`) | กลาง |
| `pp+0x13a58` | `"\r\nContent-Disposition: form-data; name=\"image\"; filename=\""` | ส่วน header ของไฟล์ image | `0x52d6c4` (ช่วงเดียวกัน) | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a60` | `"image"` | ชื่อฟิลด์ multipart | `pp+0x13a58` ระบุ `name="image"` ตรงกัน | สูง (string) |
| `pp+0x13a68` | `"\"\r\nContent-Type: image/jpeg\r\n\r\n"` | ส่วน header JPEG | `0x52d6dc` (ช่วงเดียวกัน) | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a70` | `"\r\n--"` | ตัวคั่น multipart | `pp+0x13a38..0x13a78` กลุ่มเดียวกัน | กลาง-สูง |
| `pp+0x13a78` | `"--\r\n"` | ตัวปิด multipart | กลุ่มเดียวกัน | กลาง-สูง |
| `pp+0x13a80` | `"Upload failed with status: "` | ข้อความ error เมื่อ HTTP status ไม่สำเร็จ | `0x52d9c0` (ช่วงเดียวกัน) | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a88` | `"Upload error: "` | ข้อความ error ของ upload | `0x52da30` (ช่วงเดียวกัน) | สูง (string); กลาง-ต่ำ (owner) |
| `pp+0x13a90` | `"post"` | HTTP method | `0x2fc300` (heuristic ผูกกับ `Kkg__Bpa::_anon_closure_2f8998`) | กลาง (string+xref; ขอบเขตฟังก์ชันห่างจากต้นฟังก์ชัน) |

**การตีความ (ระดับกลาง-สูง):** กลุ่มสตริง `pp+0x139d8`/`0x139e0` และกลุ่ม multipart `pp+0x13a38..0x13a88` ชี้ว่าแอปมีเส้นทางสร้าง HTTP POST อัปโหลดรูปโปรไฟล์ไปยัง `https://rest.snakeseller.com/api/request/?action=upload_profile_image` เป็น multipart/form-data (ฟิลด์ `image`, JPEG) และตรวจผลลัพธ์ `"success"` — แต่ **ยังไม่ได้ยืนยันว่าถูกเรียกจาก UI ใดหรือส่งข้อมูลจริงเมื่อใด** (ไม่มี runtime/network trace) และช่วง `0x52d...` ยังไม่ทราบเจ้าของฟังก์ชันที่ยืนยันได้

### 4.2 URL และช่องทางภายนอก

| PP offset | String | ฟังก์ชันที่อ้างอิงได้ (heuristic) | ความหมาย | ความเชื่อมั่น |
|---|---|---|---|---:|
| `pp+0x139d8` | `https://rest.snakeseller.com/api/request/` | `Kkg__Bpa::_anon_closure_2f8998` (`0x2f8a64`) | Seller REST API base | สูง |
| `pp+0x17790` | `https://www.snakeengine.com/topup/` | `Wkg__Ypa::_anon_closure_327b40` (`0x327b6c`) | หน้า top-up | สูง (string+xref direct) / กลาง (owner) |
| `pp+0x178b0` | `https://apkpure.com/search\?q=` | `Vkg__Wpa::_anon_closure_325c54` (`0x325ce8`) | ค้นหา APK บน APKPure | สูง/กลาง |
| `pp+0x178b8` | `https://play.google.com/store/apps/details\?id=` | `Vkg__Wpa::_anon_closure_325c54` (`0x325d20`) | ลิงก์ Google Play ของแอป | สูง/กลาง |
| `pp+0x17c88` | `https://flagsapi.com/` | `Wkg__Ypa::_anon_closure_32895c` (`0x32a120`), `Xkg__bqa::_anon_closure_32e498` (`0x32e708`) | ฐาน URL รูปธง | สูง/กลาง |
| `pp+0x17c90` | `/flat/64.png\?r=0` | ทั้งสองฟังก์ชัน (`0x32a14c`, `0x32e72c`) | path รูปธงขนาด 64px | สูง/กลาง |
| `pp+0x17d78` | `https://discord.com/invite/` | `Xkg__bqa::_anon_closure_32c0b4` (`0x32c108`) | ลิงก์ Discord | สูง/กลาง |
| `pp+0x17d80` | `https://t.me/` | ฟังก์ชันเดียวกัน (`0x32c150`) | ลิงก์ Telegram | สูง/กลาง |
| `pp+0x17d88` | `https://wa.me/` | ฟังก์ชันเดียวกัน (`0x32c1ec`) | ลิงก์ WhatsApp | สูง/กลาง |
| `pp+0x17d90` | `https://www.facebook.com/` | ฟังก์ชันเดียวกัน (`0x32c288`) | ลิงก์ Facebook | สูง/กลาง |

### 4.3 ข้อความ UI/ธุรกิจสำคัญ (PP offsets)

| PP offset | String | หมวด | ความเชื่อมั่น |
|---|---|---|---:|
| `pp+0xf620` | `"Snake Engine"` | ชื่อแอป | สูง (string) |
| `pp+0xf630` | `"You are not connected to the internet, Snake Engine needs an active internet connection"` | offline error | สูง (string) |
| `pp+0xf6c0` | `"The device you try to activate is BANNED"` | device activation/banned | สูง (string) |
| `pp+0xf780` | `"The target device already has an active subscription, please use another device ID"` | subscription/device | สูง (string) |
| `pp+0xf7e0` | `"This device is already added"` | device list | สูง (string) |
| `pp+0xf998` | `"Create Key"` | key generation | สูง (string) |
| `pp+0xf9c8` | `"Activate For (*)"` | key activation | สูง (string) |
| `pp+0xfc90` | `"Activation was successful"` | activation result | สูง (string) |
| `pp+0xfcc0` | `"Keys were created successfully"` | key result | สูง (string) |
| `pp+0xfd50` | `"Your Keys"` | key list | สูง (string) |
| `pp+0xfe68` | `"Key Details"` | key detail | สูง (string) |
| `pp+0x101b0` | `"Enter device id"` | device input | สูง (string) |
| `pp+0x10240` | `"Login only for sellers"` | seller login | สูง (string) |
| `pp+0x10350` | `"Login Error."` | login error | สูง (string) |
| `pp+0x10488` | `"Seller Alert!"` | seller notice | สูง (string) |
| `pp+0x108d0` | `"Top Up"` | top-up | สูง (string) |
| `pp+0x109c0` | `"Entry Key"` | key entry | สูง (string) |
| `pp+0x11508` | `"Access Token"` | seller token | สูง (string) |
| `pp+0x115c0` | `"This is your secure access token. Keep it safe and do not share it with others."` | คำเตือน token | สูง (string) |
| `pp+0x17ba8` | `"No token available"` | token UI | สูง (string; xref direct `0x2d6f74`) |
| `pp+0x17bc0` | `"Tap the eye icon above to show the token"` | token UI | สูง (string; xref direct `0x2d7154`) |
| `pp+0x13cd8` | `^[\w-\.]+@([\w-]+\.)+[\w-]{2,4}$` | email regex | สูง (string; xref direct `0x2efb74`) |
| `pp+0x17700` | `"fb_login_method"` | Facebook login method/key (ไม่พบ xref ที่ยืนยันในชุดที่คัด) | สูง (string) / ต่ำ (บทบาท) |
| `pp+0x17e30` | `"user_country"` | คีย์ประเทศของผู้ใช้ (xref `0x5357bc`, body size `0x10c`) | สูง (string+body) |

- พบข้อความแปลหลายภาษาในกลุ่ม PP offset ใกล้กัน เช่น อังกฤษ (`pp+0xf630`), อาหรับ (`pp+0xf638`), สเปน (`pp+0xf640`), ภาษากลุ่มมาเลย์/อินโดนีเซีย (`pp+0xf650`) และฟิลิปปินส์ (`pp+0xf658`, `pp+0xf778`) — บ่งชี้ระบบ localization หลายภาษา แต่ไม่ได้แปลว่าผู้ใช้เลือกภาษาใด
- ค่าคงที่ hex ที่ยังไม่ทราบบทบาท: `pp+0x13918` `"d0166552cf5886ffc1fcadeffd892870dd077f45d50cccfed5e4b7"` (48 hex) และ `pp+0x13920` `"b8621122bc62a9d0b68bdac18ee7491b"` (32 hex) — ถูกอ้างอิงใน `Jkg__zpa::_anon_closure_2f52bc` ที่ `0x2f6648`/`0x2f6654`; **ไม่ยืนยันว่าเป็น key, salt, hash หรือ값อื่น**
- สตริงเกี่ยวข้องกับ process/maps: `pp+0xe448` `"/proc/self/maps"`, `pp+0xe458` `"com.snake"`, `pp+0xe460` regex `"([0-9a-f]+)-([0-9a-f]+)\\s+(\\S+)\\s+([0-9a-f]+)\\s+(\\w+):([0-9a-f]+)\\s+(\\d+)\\s+(.*)"`
  - regex ถูกอ้างอิงใน `kkg__ioa::_anon_closure_37fe90` (`0x37ff60`) — รูปแบบคล้ายการ parse บรรทัด `/proc/self/maps` แต่ **ยังไม่ยืนยัน**
  - `/proc/self/maps` (`0x53cf74`) และ `com.snake` (`0x53d108`) อยู่ภายในช่วง `IsType_doa_Stub_53cb0c` (synthetic label; ไม่มี asm body) — **ยังไม่ทราบเจ้าของ/บทบาท** ไม่ควรสรุปว่า `kkg__ioa` เป็นผู้อ่าน `/proc/self/maps` โดยตรง
- การตรวจแบบ string-only ใน `pp.txt`: ไม่พบ `xposed`, `magisk`, `ptrace`, `isDebuggerConnected`, `libflutter.so`, `libapp.so`, `libengine`; `frida` ปรากฏเพียงเป็น substring ในคำว่า `"Friday"` ของรายการวัน-weekday — เป็นการ "ไม่พบสตริง" ใน object pool เท่านั้น ไม่ได้พิสูจน์ว่าไม่มีการทำงานนั้น

## 5. Dart closure/function xref (heuristic)

### 5.1 วิธีและตัวเลข

- สแกนคำสั่ง AArch64 ในช่วง `0x160000..0x560000` (4,194,304 ไบต์ = 1,048,576 คำสั่ง) ด้วย Capstone โดยติดตามรูปแบบ `add xN, x27, #hi, lsl #12` แล้ว `ldr/ldrb/... [xN, #off]` → คำนวณ `pp = (hi<<12)+off`; ล้าง register เมื่อถึงคำสั่งที่เขียนค่าทับ
- แมปคำสั่งไปยังชื่อ/ที่อยู่ฟังก์ชันจาก `addNames.py` และ `asm/*.dart` โดยเลือก **start address ที่ใกล้ที่สุดก่อนหน้า** (heuristic)
- ผลรวม: direct PP refs ดิบ **7,067** รายการ → หลัง dedup ต่อ `(function, pp)` เหลือ **4,881 refs ใน 696 ฟังก์ชัน**
- เลือก 21 PP offset สำคัญ → ได้ **24 แถว** ที่มีชื่อ/ไฟล์ asm และบันทึกใน `dart_business_xrefs.tsv` (columns: `pp_offset`, `string`, `owner`, `asm_file`, `insn_addr`, `insn_pair`, `confidence`, `note`)
- ข้อควรระวัง: ตัวเลข/ชื่อฟังก์ชันที่ `size: -0x1` ไม่มี body ให้ตรวจขอบเขต; การ scan นี้เป็นการวิเคราะห์แบบ heuristic ไม่ใช่ decompiler และไม่ติดตาม data flow/control flow

### 5.2 ตาราง xref สำคัญ

| เจ้าของ (ตาม metadata ของ Blutter/addNames) | asm file | คำสั่ง (address) | PP offset → string | การตีความ | ความเชื่อมั่น |
|---|---|---|---|---|---:|
| `Kkg__Bpa::_anon_closure_2f8998` (อยู่ใต้ `_Bpa::<anonymous closure> 0x2f8928`) | `Kkg.dart` | `0x2f8a64`; `0x2f8a74`; `0x2fc300` | `pp+0x139d8`; `pp+0x139e0`; `pp+0x13a90` | upload API base + action; `post` | PP xref สูง; ขอบเขตฟังก์ชัน/`post` กลาง (size `-0x1`, `0x2fc300` ห่างจาก 0x2f8998 มาก) |
| `Kkg__Bpa::_anon_closure_2f7aac` | `Kkg.dart` | `0x2f84c4` | `pp+0x139b0` `profile_image` | ฟิลด์/คีย์รูปโปรไฟล์ | กลาง-สูง (direct xref; body ไม่แสดง) |
| `Kkg__Bpa::_anon_closure_533110` (body size `0x188`) | `Kkg.dart` | `0x533148` | `pp+0x139f8` `success` | ตรวจผลลัพธ์ success; positive-size body | สูง (string/body) / กลาง (semantic) |
| `Wkg__Ypa::_anon_closure_327b40` | `Wkg.dart` | `0x327b6c` | `pp+0x17790` top-up URL | เปิดหน้า top-up | กลาง-สูง |
| `Wkg__Ypa::_anon_closure_32895c` | `Wkg.dart` | `0x32a120`; `0x32a14c` | `pp+0x17c88`; `pp+0x17c90` | สร้าง URL รูปธง | กลาง-สูง |
| `Vkg__Wpa::_anon_closure_325c54` | `Vkg.dart` | `0x325ce8`; `0x325d20` | `pp+0x178b0` APKPure; `pp+0x178b8` Play Store | ลิงก์ค้นหา/รายละเอียดแอป | กลาง-สูง |
| `Xkg__bqa::_anon_closure_32c0b4` | `Xkg.dart` | `0x32c108`; `0x32c150`; `0x32c1ec`; `0x32c288` | `pp+0x17d78`; `0x17d80`; `0x17d88`; `0x17d90` | ลิงก์ Discord/Telegram/WhatsApp/Facebook | กลาง-สูง |
| `Xkg__bqa::_anon_closure_32e498` | `Xkg.dart` | `0x32e708`; `0x32e72c` | `pp+0x17c88`; `pp+0x17c90` | flagsapi (เส้นทางซ้ำ) | กลาง-สูง |
| `Xkg__bqa::_anon_closure_535770` (body size `0x10c`) | `Xkg.dart` | `0x5357bc` | `pp+0x17e30` `user_country` | async closure เก็บ/ใช้คีย์ `user_country` | สูง (string/body) / กลาง (semantic) |
| `Ikg_xpa::_anon_closure_2ce534` | `Ikg.dart` | `0x2d6f74`; `0x2d7154` | `pp+0x17ba8`; `pp+0x17bc0` | ข้อความ token ว่าง/วิธีแสดง token | กลาง-สูง |
| `Fkg__spa::_anon_closure_2ee4bc` | `Fkg.dart` | `0x2efb74` | `pp+0x13cd8` email regex | ตรวจรูปแบบอีเมล (หน้า login) | กลาง-สูง |
| `Dkg__mpa::_anon_closure_2e854c` | `Dkg.dart` | `0x2e8c78` | `pp+0x139b0` `profile_image` | ฟิลด์/คีย์รูปโปรไฟล์ | กลาง-สูง |
| `Jkg__zpa::_anon_closure_2f52bc` | `Jkg.dart` | `0x2f6648`; `0x2f6654` | `pp+0x13918` (48 hex); `pp+0x13920` (32 hex) | ค่าคงที่ hex ไม่ทราบบทบาท | กลาง (xref); ต่ำ (semantic) |
| `kkg__ioa::_anon_closure_37fe90` | `kkg.dart` | `0x37ff60` | `pp+0xe460` maps-like regex | parse ข้อความรูปแบบหนึ่ง (อาจเกี่ยวกับ maps) | กลาง (xref); ต่ำ (semantic) |

- **ช่วงที่ยังไม่ทราบเจ้าของ:** `pp+0x13a38..0x13a88` (multipart/upload error) ถูกอ้างอิงที่ `0x52d578..0x52da30`; heuristic ผูกกับ `AllocaterqaStub_52d42c` (`0x52d42c`, synthetic, ไม่มี asm file) — **ห้ามสรุปว่าเป็น body ของ `Kkg` โดยตรง**; และ `/proc/self/maps`/`com.snake` ที่ `0x53cf74`/`0x53d108` ผูกกับ `IsType_doa_Stub_53cb0c` (synthetic) — ไม่ทราบเจ้าของ
- การมีอยู่ของ PP string + xref โดยตรงเป็นหลักฐานว่าโค้ดบางส่วนโหลด pointer ของสตริงนั้น; แต่ไม่ได้พิสูจน์ว่าโค้ดนั้นถูก execute จริงหรือใช้ค่าเหล่านั้นอย่างไร

## 6. โครงสร้าง Flutter/Dart ที่เกี่ยวข้องกับ MethodChannel

- `entry`: DEX มี `com.Entry.C` เป็น MethodChannel handler (`Entry.java:60-137`) ที่กระจาย method `"0"`, `"A"`, `"F"`, `"B"`, `"D"`, `"C"`, `"E"`, `"G"`, `"H"`, `"J"`, `"I"` ไปยัง Native/Android APIs (รายละเอียดใน `dex/analysis.md`)
- ฝั่ง Dart พบโครงสร้างที่สอดคล้องกับ platform channel:
  - `asm/jeg.dart` — `class AT extends Object implements zT` มี field `late MethodChannel _hnd; // offset: 0x8` (ไม่มี body)
  - `asm/Beg.dart` — `class GU` มี static `late final GU _Ytb`, field `late AS _Mpd` (`0x18`), `late MethodChannel _Kpd` (`0x10`) และ closures หลายตัว (`size: -0x1`); มี positive-size 2 methods ในไฟล์
  - `asm/flutter/src/services/platform_channel.dart` — `class vT extends MethodChannel` (1 positive body); `asm/flutter/src/services/message_codec.dart` มีอยู่
- **ยังไม่ยืนยัน** ว่าช่องทาง Dart ใดเรียก method ชื่อใดใน `Entry.C` — ต้องวิเคราะห์ string `MethodChannel` name/arguments ใน body ที่ยังไม่ถูก disassemble หรือใช้ dynamic trace

## 7. การตีความเชิงธุรกิจและข้อจำกัด

### 7.1 ภาพรวมธุรกิจจากหลักฐาน static

- **Seller/key/subscription**: หน้า login สำหรับ seller (`Login only for sellers`, `Email Address`, `Password`, `Forget Password`, `Login Error.`), seller token (`Access Token`, `Your Access Token`, `No token available`), Seller ID (`Your Seller Id :`, `Global Seller`), การสร้าง/ใช้งาน key (`Create Key`, `Activate For (*)`, `Your Keys`, `New Keys`, `Used Keys`, `Key Details`, `Entry Key`), device/subscription (`Enter device id`, `The target device already has an active subscription...`, `This device is already added`, `The device you try to activate is BANNED`, `Shared Devices:`, `Slot Used`, `Add Device`, `Subscribe`, `Extend`)
- **การเงิน/โฆษณา**: `Top Up`, `Transactions`, `Refunded`, `Refunded ID`, ลิงก์ `https://www.snakeengine.com/topup/`
- **โปรไฟล์/สื่อสาร**: อัปโหลดรูปโปรไฟล์ (`profile_image`, upload action, multipart JPEG), การแจ้งเตือน/ผู้ขาย (`Seller Alert!`, `Official Sellers`), ช่องทางติดต่อ (Discord, Telegram, WhatsApp, Facebook), `flagsapi` สำหรับธงประเทศ, `user_country`
- **Fallback**: ถ้าเกมไม่ติดตั้ง จะเปิดลิงก์ Play Store/APKPure (`This game is not Installed on your device . please install it from Google Play first .`, `https://play.google.com/store/apps/details?id=`, `https://apkpure.com/search?q=`)
- ข้อความเหล่านี้ยืนยันว่า business logic หลักของ seller/key/subscription อยู่ใน **Dart snapshot** ไม่ใช่ DEX (DEX มีเพียง MethodChannel bridge/native/container)

### 7.2 ข้อจำกัดที่ต้องถือตามจริง

1. **เวอร์ชัน Flutter/Dart**: Dart VM 3.5.4 เป็นหลักฐานโดยตรงจากสตริงใน `libflutter.so`; Flutter framework 3.24.5 เป็น inference จาก engine revision string `a18df97...` ที่ตรงกับ official `engine.version` ของ tag 3.24.5 (ไม่มี raw framework version string, ไม่มี direct code xref ของ hex ดังกล่าว) — ดู §2.1; ไม่ได้วิเคราะห์ code ของ `libflutter.so` เชิงลึกนอกเหนือจาก ELF/dynsym/strings/JNI_OnLoad metadata
2. **Blutter coverage ต่ำ**: 1,743 method headers แต่มี body จริง 98 เมธอด/39 ไฟล์; 1,645 เมธอด `size: -0x1`; ไม่มี `dump.dart`; ไม่สามารถ decompile Dart เป็น source ระดับสูงได้ครบ
3. **xref เป็น heuristic**: ใช้ start address ที่ใกล้ที่สุด; ฟังก์ชัน `0x2f8998` ครอบช่วงกว้างถึง `0x2fc300`; `0x52d...`/`0x53c...` เป็น synthetic stub labels — จึงระบุ confidence ระดับกลาง/ต่ำสำหรับ owner/semantic; ไม่มี data-flow/control-flow proof
4. **ไม่มี runtime verification**: ไม่ได้รัน `libapp.so`/Flutter engine/APK; URL ทั้งหมดเป็นเพียงสตริง ไม่ได้ตรวจการเชื่อมต่อจริง, TLS, headers, payload, หรือ response; ไม่ได้ยืนยันว่า flow ใดทำงานจริง
5. **บทบาทของค่าคงที่และ maps-like strings ยังไม่ทราบ**: PP hex constants (`0x13918`/`0x13920`), `fb_login_method`, `/proc/self/maps`, `com.snake`, maps-like regex — ห้ามตีความเป็น key/anti-debug/เจตนาโดยไม่มีหลักฐานเพิ่ม
6. **ไม่ตัดสินเจตนา**: ข้อมูลใน `libapp.so` เป็นหลักฐานเชิงฟังก์ชัน/ข้อความ ไม่ใช่ข้อสรุปว่าแอป malicious หรือ benign

### 7.3 ขั้นถัดไปที่แนะนำ

- ตรวจ `libflutter.so` เชิงลึกกว่านี้หากต้องการยืนยัน Flutter framework/engine patch จาก code path โดยตรง (ตอนนี้ยืนยันจาก string + official mapping); ตรวจ snapshot hash เทียบกับ Dart 3.5.4 แล้ว
- เพิ่มความครบของ Blutter (หรือเครื่องมือ Dart AOT decompiler ที่รองรับ 3.5.x) เพื่อดึง body ของ `_Bpa`, `_Ypa`, `_Wpa`, `_bqa`, `_spa`, `_zpa`, `_mpa`, `_ioa` และผูก MethodChannel กับ `Entry.C`
- Dynamic trace บนอุปกรณ์ทดสอบ (ได้รับอนุญาต): ตรวจ MethodChannel calls, HTTP request ไป `rest.snakeseller.com`, การอ่าน `/proc/self/maps` และค่าใน object pool ที่ยังไม่ทราบบทบาท
- ตรวจ `dart_business_xrefs.tsv` และ `pp.txt` ประกอบทุกครั้งก่อนอ้างอิง offset; อย่าใช้ `pp+` ปนกับ file offset

## 8. Artifacts ที่เกี่ยวข้อง

- `libapp/elf_header.txt`, `sections.txt`, `program_headers.txt`, `dynamic.txt`, `dynsym.txt`, `notes.txt` — ELF metadata
- `libapp/snapshot_meta.json`, `snapshot_build_id.bin`, `vm_snapshot_data.bin`, `isolate_snapshot_data.bin`, `vm_snapshot_instructions.bin`, `isolate_snapshot_instructions.bin` — snapshot metadata/blobs
- `libapp/strings_with_offsets.txt`, `strings_min3.txt`, `strings_min6.txt` — raw strings (file offsets) จากต้นฉบับ
- `libapp/blutter_build.log`, `blutter_build2.log`, `blutter_build3.log`, `blutter_run.log` — ความพยายาม Dart 3.7.2 (ใช้ไม่ได้)
- `libapp/blutter_build_354.log` — log build Dart 3.5.4 ครั้งแรก (ล้มเหลว `__android_log_vprint`; 709–739)
- `libapp/blutter_run_354.log` — log การรัน Blutter 3.5.4 ที่สำเร็จ
- `libapp/blutter_out_354/` — `pp.txt`, `objs.txt`, `asm/`, `ida_script/`, `blutter_frida.js` (7.6 MB; ไม่มี `dump.dart`)
- `libapp/dart_business_xrefs.tsv` — 24 แถว xref สำหรับ 21 PP offset สำคัญ (heuristic; confidence ระบุในไฟล์)
- `apk/libflutter.so`, `apk/libflutter_elf.txt`, `apk/libflutter_dynsym.txt`, `apk/libflutter_strings.txt`, `apk/flutter_version_evidence.json` — หลักฐาน `libflutter.so` และเวอร์ชัน Dart 3.5.4 / Flutter 3.24.5 (inference)
