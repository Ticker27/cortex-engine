# วิเคราะห์ classes.dex (com.snake v2.2.6)

## 1. ข้อมูลไฟล์และโครงสร้าง DEX

| รายการ | ค่า |
|---|---|
| ไฟล์ต้นฉบับ | `/data/user/0/ai.antigem/files/home/.antigem/uploads/9e14eda29ea94b44/classes.dex` |
| ขนาด | 3,881,048 ไบต์ |
| SHA-256 | `e2b1fb586a9a85b4f094340458ea350eb1faafd602b8a4a287d4b3b97297af11` |
| magic | `dex\n039\0` |
| checksum (Adler-32) | `0x604c8bcb` |
| SHA-1 signature | `097424b84026dd46b87eb15a2354f2d5e5f7965c` |
| file_size / header_size | 3,881,048 / 112 |
| map_off | `0x3b3788` (3,880,840) |
| string_ids / types / protos | 20,037 / 6,610 / 8,774 |
| field_ids / method_ids | 14,008 / 34,990 |
| class_defs | 5,448 (มี bytecode 4,730 คลาส) |
| data_size / data_off | 3,102,740 / `0xbe044` (778,308) |
| native methods ทั้งหมด | 54 (com.snake 13 + FlutterJNI 41) |

ที่มา: `dex_summary.json`, `dex/parse_dex.py`, `dex/native_methods.txt`, `dex/classes_detailed.txt`

## 2. ผลลัพธ์การถอดและข้อจำกัด của jadx

- `dex/jadx-src/sources/`: 3,084 ไฟล์ `.java`
- `apktool/decoded/smali/`: 5,448 ไฟล์ `.smali` (ครบทุก class_def; ใช้เป็นแหล่งยืนยันเมื่อ jadx ถอดไม่ครบ)
- `dex/dex_strings.txt`: 20,037 สตริงจาก string pool
- jadx log จบด้วย `ERROR - finished with errors, count: 10`; ในไฟล์ที่ได้พบคอมเมนต์ `JADX ERROR` 6 จุด ใน 6 ไฟล์:
  - `androidx/appcompat/view/menu/ws.java:39` — `JadxOverflowException in pass: RegionMakerVisitor`
  - `androidx/appcompat/view/menu/mf.java:693` — `Type inference failed`
  - `androidx/appcompat/view/menu/ft1.java:51` — `Type inference failed`
  - `androidx/appcompat/view/menu/rs.java:493` — `JadxOverflowException in pass: RegionMakerVisitor`
  - `androidx/appcompat/view/menu/ru1.java:31` — `JadxRuntimeException in pass: ProcessVariables`
  - `androidx/appcompat/view/menu/vw0.java:54` — `JadxOverflowException in pass: RegionMakerVisitor`
- ความต่าง smali vs jadx: มี 455 top-level classes ที่ไม่มีไฟล์ `.java` ชื่อตรงกัน (453 อยู่ใน `androidx.appcompat.view.menu`, 2 อยู่ใน `com.google.android.material.timepicker`) และมี inner classes อีก 1,911 (รวมเป็น 2,366 ตาม `jadx_missing_classes.txt`) — ทุกคลาสมี smali ครบ
- การกระจายคลาสสูงสุด: `androidx.appcompat.view.menu.*` 4,583 คลาส, `com.google.*` 230, `androidx.recyclerview.widget.*` 107, `io.flutter.*` 81, `com.snake.*` 50

**ข้อสรุป:** แพ็กเกจ `androidx.appcompat.view.menu` ถูกใช้เป็นที่รวมคลาสจริงของเอนจิน (ไม่ใช่ AndroidX AppCompat จริง) โดยคลาสหลักเช่น `yu0`, `jv0`, `z10`, `vx`, `b8`, `p60`, `st`, `x3`, `s3` อยู่ที่แพ็กเกจนี้

## 3. Native methods และจุดเรียกใช้ใน DEX

### 3.1 รายการ native ของแอป (13 เมธอด)

| คลาส; เมธอด | signature | flags |
|---|---|---|
| `Lcom/snake/helper/Native;` | | |
| `ac` | `(Ljava/lang/Object;Ljava/lang/Object;)V` | public static native |
| `aior` | `(Ljava/lang/String;Ljava/lang/String;)V` | public static native |
| `awl` | `(Ljava/lang/String;)V` | public static native |
| `chl` | `([B)Z` | public static native |
| `djp` | `(I)[B` | public static native |
| `eio` | `()V` | public static native |
| `i` | `(I)V` | public static native |
| `ic` | `(Landroid/content/Context;)V` | public static native |
| `ilil` | `(I)Ljava/lang/String;` | public static native |
| `pjowqpxe` | `(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V` | public static native |
| `update` | `(Ljava/lang/Object;Ljava/lang/reflect/Method;)V` | public static native |
| `Lcom/snake/helper/flagger;` | | |
| `na` | `()V` | public static native |
| `nb` | `()V` | public static native |

หมายเหตุ: `com.snake.helper.Native` ยังมีเมธอด Java ปกติ (`gcuid`, `getApplicationInfo`, `il`, `logIn`) ซึ่ง jadx แสดงรวมกับ native; เมธอด synthetic `a(...)`/`b(...)` ใน smali ถูก jadx inline เป็น `Runnable` ใน `logIn` จึงไม่ปรากฏใน `native_methods.txt` และไม่ใช่ native

### 3.2 Native ของ Flutter (41 เมธอด)

อยู่ใน `io.flutter.embedding.engine.FlutterJNI` ทั้งหมด (`private native` / `private static native` / `public static native`) เช่น `nativeInit`, `nativeAttach`, `nativeRunBundleAndSnapshotFromLibrary`, `nativeDispatchPlatformMessage`, `nativeOnVsync`, `nativeSurfaceCreated` ฯลฯ — ดูรายการครบใน `dex/native_methods.txt`

### 3.3 จุดเรียก native ของแอปใน smali (จาก `grep -rn 'Lcom/snake/helper/Native;->' apktool/decoded/smali`)

| ไฟล์:บรรทัด (smali) | คำสั่ง | เมธอด |
|---|---|---|
| `androidx/appcompat/view/menu/b8.smali:374` | `invoke-static {p1, v0}, ...Native;->ac(Object,Object)V` | `ac` (ส่ง activity + Method `pjowqpxe`) |
| `androidx/appcompat/view/menu/jv0.smali:1126` | `invoke-static {v5}, ...Native;->i(I)V` | `i` (ส่ง `Build.VERSION.SDK_INT`) |
| `androidx/appcompat/view/menu/p60.smali:98` | `invoke-static {p1}, ...Native;->chl([B)Z` | `chl` (ส่ง stack trace เป็น byte[]) |
| `androidx/appcompat/view/menu/z10.smali:83` | `invoke-static {p1}, ...Native;->awl(String)V` | `awl` |
| `androidx/appcompat/view/menu/z10.smali:135` | `invoke-static {p1, p2}, ...Native;->aior(String,String)V` | `aior` |
| `androidx/appcompat/view/menu/z10.smali:755` | `invoke-static {}, ...Native;->eio()V` | `eio` |
| `androidx/appcompat/view/menu/vx.smali:97` | `invoke-static {v7}, ...Native;->ilil(I)String` | `ilil(0xf11301 = 15799041)` |
| `androidx/appcompat/view/menu/vx.smali:230` | `invoke-static {v2}, ...Native;->ilil(I)String` | `ilil(0xf11501 = 15799553)` |
| `androidx/appcompat/view/menu/vx.smali:242` | `invoke-static {v2}, ...Native;->ilil(I)String` | `ilil(0xf21501 = 15865089)` |
| `androidx/appcompat/view/menu/vx.smali:282` | `invoke-static {p0}, ...Native;->ilil(I)String` | `ilil(p0)` รับค่า `0xf31501 = 15930625` จาก `vx.c` |
| `androidx/appcompat/view/menu/vx.smali:329` | `invoke-static {p0}, ...Native;->ilil(I)String` | `ilil(p0)` รับค่า `0xf31501 = 15930625` จาก `vx.c` |
| `androidx/appcompat/view/menu/vx.smali:532` | `invoke-static {p1}, ...Native;->ilil(I)String` | `ilil(0xf11520 = 15799584)` |
| `androidx/appcompat/view/menu/vx.smali:538` | `invoke-static {v0}, ...Native;->ilil(I)String` | `ilil(0xf11521 = 15799585)` |
| `androidx/appcompat/view/menu/yu0.smali:495` | `invoke-static {p1}, ...Native;->ic(Context)V` | `ic` |
| `androidx/appcompat/view/menu/yu0.smali:529` | `invoke-static {p1}, ...Native;->ic(Context)V` | `ic` |
| `com/Entry.smali:118` | `invoke-static {p1}, ...Native;->djp(I)[B` | `djp` (method channel "0") |
| `androidx/appcompat/view/menu/b8.smali:352` | `const-string v2, "pjowqpxe"` + `getDeclaredMethod` | เรียก `pjowqpxe` ทาง reflection |

- `Native.pjowqpxe` ถูกอ้างผ่าน reflection ใน `b8.callActivityOnResume` และไม่มีการเรียกตรงใน smali
- `Native.update` ไม่พบจุดเรียกตรงใน smali (อาจถูกเรียกจาก native หรือไม่มี caller ใน DEX)
- `flagger.na()` / `flagger.nb()` ไม่พบจุดเรียกใน smali (ไม่มี caller ฝั่ง Java)
- ข้อสรุป: ตัวแปลงสตริง `Native.ilil(int)` ถูกเรียกเฉพาะใน `vx` (7 จุด) และมีค่าคงที่ 6 ค่าที่ตรวจพบ (0xf11301, 0xf11501, 0xf21501, 0xf31501, 0xf11520, 0xf11521)

## 4. สถิติคำสั่งที่เกี่ยวข้องกับ reflection / dynamic loading (นับ occurrences ใน smali)

| คำสั่ง/คลาส | จำนวนครั้ง |
|---|---|
| `Ljava/lang/reflect/Method;->invoke` | 189 |
| `Ljava/lang/Class;->forName` | 49 |
| `Ljava/lang/reflect/Field;->set` | 8 |
| `Ldalvik/system/PathClassLoader` | 4 |
| `Ljava/lang/System;->load` | 0 (ใช้ `System.loadLibrary` ใน `App.smali:24` แทน) |

## 5. สถาปัตยกรรมที่พบใน DEX

### 5.1 การเริ่มต้นแอปและRoles

- `com.snake.App.<clinit>` (`App.smali:11-39`, `App.java:23-25`): สร้างสตริง `"engine"` จาก byte array `{0x65,0x6e,0x67,0x69,0x6e,0x65}` (`App.smali:30-38`) แล้วเรียก `System.loadLibrary("engine")` (`App.smali:24`) → โหลด `libengine.so`
- `com.snake.App.attachBaseContext` (`App.java:27-33`): เรียก `zh.a(this)` (`App.java:30`) → `n1.c().d(app)` และ `p60.a().b()` (ติดตั้ง uncaught-exception handler) แล้วส่ง `a` (implementation ของ `wb`) ให้ `yu0.h().f(context, ...)` (`App.java:32`)
- `yu0.f(Context, wb)` (`yu0.java:157-181`): กำหนด role เป็น `a.Main` / `a.Server` / `a.ChildAppClient` โดยเทียบชื่อ process กับชื่อแพ็กเกจ/ค่าคงที่ `bn0.a`
  - `Main` → `Native.ic(i)` (smali `yu0.smali:495`)
  - `ChildAppClient` → `Native.ic(i)` (smali `yu0.smali:529`)
  - `Server` → ไม่เรียก `Native.ic`
- `yu0.t(String)` (`yu0.java:201-211`) ขอ IBinder ของ server ผ่าน `e9.b(gl0.b(kl0.b(), "VM", null, bundle), "_S_|_server_")` แล้ว cache ตามชื่อ server; สอดคล้องกับ `SystemCallProvider.call("VM")` (`SystemCallProvider.java:37-47`) ซึ่งอ่าน `_S_|_server_name_` และตอบกลับด้วย `_S_|_server_` (ผ่าน `at0.b(...)`)

### 5.2 Native bridge กับ libengine.so

| เมธอด Java | จุดเรียก | ข้อมูลที่ส่ง | การตีความ (ความเชื่อมั่น) |
|---|---|---|---|
| `Native.ilil(int):String` | `vx` 7 จุด | ค่าคงที่ 6 ค่า | ถอดรหัส/ดึงสตริงที่ซ่อนจาก native (สูง) |
| `Native.awl(String)` | `z10.a()` | path ที่ต้องซ่อน/แปลง | ลงทะเบียน path virtual (กลาง-สูง) |
| `Native.aior(String,String)` | `z10.b()` | path ต้นทาง, ปลายทาง | ลงทะเบียนคู่ path mapping (กลาง-สูง) |
| `Native.eio()` | `z10.c()` ท้ายเมธอด | — | สั่งให้ engine ใช้ mapping ที่ลงทะเบียน (กลาง) |
| `Native.ic(Context)` | `yu0.f` | Context | init ฝั่ง native ตาม role Main/ChildAppClient (กลาง) |
| `Native.ac(Object,Object)` | `b8.callActivityOnResume` | Activity + Method `pjowqpxe` | ผูก callback/Instrumentation กับ native (กลาง) |
| `Native.i(int)` | `jv0.O2` | `Build.VERSION.SDK_INT` | แจ้ง API level ให้ native (กลาง) |
| `Native.djp(int):byte[]` | `Entry.C` method channel "0" | int จาก Dart | คืน byte[] ให้ Dart ผ่าน channel (สูงสำหรับทิศทาง; หน้าที่จริงของ byte[] ยังไม่ทราบ) |
| `Native.chl(byte[]):boolean` | `p60.uncaughtException` | stack trace UTF-8 | ส่ง crash trace ให้ native (กลาง-สูง) |

### 5.3 ระบบ Virtual App / Proxy (จากโค้ด Java + manifest)

- `z10` (`z10.java:48-146`) สร้าง mapping:
  - `/data/data/<pkg>/lib`, `/data/user/<id>/<pkg>/lib`, `/data/user_de/<id>/<pkg>/lib` → `nativeLibraryDir`
  - `/data/data/<pkg>`, `/data/user/<id>/<pkg>` → `dataDir`; `/data/user_de/<id>/<pkg>` → `deviceProtectedDataDir`
  - `/sdcard`, `/storage/emulated/<id>` → `lv0.n(userId)` (pseudo storage ของ engine); รายการใต้ `/sdcard/Pictures`, `DCIM`, `Download` ฯลฯ ถูกส่งเข้า `a()` → `Native.awl`
  - `z10.e()` (`z10.java:103-114`) ถ้า `yu0.h().b()` เป็นจริง เพิ่ม 10 คู่สำหรับซ่อน root: `Superuser.apk`, `/sbin/su`, `/system/bin/su`, `/system/xbin/su`, `/data/local/xbin/su`, `/data/local/bin/su`, `/system/sd/xbin/su`, `/system/bin/failsafe/su`, `/data/local/su`, `/su/bin/su` → `*-fake`
  - `z10.f()` (`z10.java:116-122`) map `/proc/<mypid>/cmdline` และ `/proc/self/cmdline` → `<dir>/cmdline` (สร้าง cmdline ปลอม)
  - `z10.h()` (`z10.java:131-146`) ถ้า path มี `/root/` จะคืนค่าเดิม (ข้ามการแปลง)
- `jv0.O2(String,String)` (`jv0.java:244-314`) เป็นตัวโหลดแอปเป้าหมายภายใน process ของเอนจิน: สร้าง `LoadedApk`/`ApplicationInfo`/context ของแพ็กเกจเป้าหมาย, เรียก `Native.i(Build.VERSION.SDK_INT)`, `z10.d().c(context)`, แทน `Instrumentation` และ `Application` ผ่าน field ของ `ActivityThread` (`t1.b.d.e(...)`, `t1.b.b.e(...)`, `t1.b.c.e(...)`, `t1.b.e.e(...)`, `t1.b.f.e(...)`), เรียก `zh.a(application)`, `r3.g().callApplicationOnCreate(application)` — ลักษณะเดียวกับ VirtualApp/container (สูงสำหรับพฤติกรรมที่อ่านจากโค้ด; ไม่ได้พิสูจน์ว่ามาจาก VirtualApp โดยตรง)
- `jv0.B2()` เป็น singleton ผูกกับ `ProxyContentProvider$P0..P3` ผ่าน `call("_Engine_|_init_process_")` และคืน client ผ่าน `_Engine_|_client_`
- `ProxyActivity$P0..P3(_L)`, `TransparentProxyActivity$P0..P3`, `ProxyPendingActivity$P0..P3`, `ProxyService$P0..P3`, `ProxyJobService$P0..P3`, `ProxyContentProvider$P0..P3` เป็นคลาส proxy ต่อ process `:p0..:p3`; ส่วนใหญ่ส่งต่อไปยัง `x3.c()`, `s3.a()`, `jv0.B2()`
- `ProxyPendingActivity.onCreate` (`ProxyPendingActivity.java:25-36`): `finish()` แล้ว `startActivity(ql0.a(getIntent()).b)` โดยเพิ่ม flag `FLAG_ACTIVITY_NEW_TASK`
- `ProxyVpnService extends VpnService` (`ProxyVpnService.java`) ไม่มีโค้ดเพิ่มเติมใน DEX; manifest ประกาศ `BIND_VPN_SERVICE` + `VpnService` intent-filter + `SUPPORTS_ALWAYS_ON=true`
- `DaemonService` (`DaemonService.java:18-112`): foreground service แจ้งเตือน (`com.snake.snake_engine`, `com.snake.snake_engine.inner`), เรียก `startService(DaemonInnerService)`, ตั้ง `AlarmManager` ปลุกตัวเองเมื่อ `onDestroy` (1500 ms) / `onTaskRemoved` (1000 ms) — เป็นกลไกคงกระบวนการทำงานเบื้องหลัง (สูง)

### 5.4 Flutter integration และ OAuth/login bridge

- `st` (คลาสช่วย Flutter loader ที่ถูก rename; `st.java:106-262`): inner class `a` (Callable, บรรทัด 30-80) เรียก `FlutterJNI.loadLibrary()` (บรรทัด 44), `updateRefreshRate()` (บรรทัด 45), `prefetchDefaultFontManager()` (บรรทัด 78); เมธอด `f(Context, String[])` (บรรทัด 127-216) สร้าง argument `--icu-symbol-prefix=_binary_icudtl_dat` (บรรทัด 142), `--icu-native-lib-path=...libflutter.so` (บรรทัด 144-148), `--aot-shared-library-name=libapp.so` (บรรทัด 153-154) — ยืนยันว่าเป็น Flutter embedding
- `vx.b` (`vx.java:49-84`): รับ URL ผลลัพธ์ OAuth, แยก fragment (`#`), หา key ที่ชื่อตรงกับ `Native.ilil(15799041)`, `Uri.decode` ค่า แล้วให้ `vx.h` (`vx.java:181-191`) split `.` และ Base64 URL-safe decode ส่วนที่ 2 เป็น JSON แล้วอ่าน `sub` → ลักษณะ JWT/โทเคน OAuth
- `vx.c` (`vx.java:86-117`): `Class.forName(Native.ilil(15799553), true, loader)`, `getDeclaredField(Native.ilil(15865089))` ตั้งค่า long แบบ static, ตั้ง `loginWithResult` (ถ้ามี), แล้วเรียกเมธอด `Native.ilil(15930625)` แบบ `(int, String, String, String)` หรือ fallback `(boolean, String, String)`; คลาสเป้าหมายถูกโหลดผ่าน classloader ของ `ActivityThread.currentApplication()`
- `vx.f` (`vx.java:152-166`): เรียก `yu0.e(Native.ilil(15799584), Native.ilil(15799585))`, ลงทะเบียน receiver สำหรับ `com.snake.INTERNAL_OAUTH_RESULT` / `com.snake.INTERNAL_OAUTH_CANCELLED`, เรียก `yu0.d(i)`
- `Native.logIn` (`Native.java:68-86`; overload `logIn(String, long)` ที่ `Native.java:99-101`): เรียก `vx.g`, หา Activity ปัจจุบันด้วย `vx.e()`, แล้ว `Activity.runOnUiThread(ne0 → vx.f(...))`; ถ้าไม่มี activity จะเรียก `vx.c(j, 3, ...)`; เป็นสะพานส่งผลลัพธ์ login/OAuth จากคอนเทนเนอร์ไปยังแอปเป้าหมาย
- `Entry.C(id0, kd0.d)` (`Entry.java:60-137`) ใน `Entry` (สืบทอด `dt` = FlutterActivity และ implement `kd0.c`): handler ของ MethodChannel ทำงาน:
  - `"0"` → `dVar.c(Native.djp(int))` (บรรทัด 61-63)
  - `"A"` → Toast ข้อความ
  - `"F"` → คืนค่า `i` (ถูกตั้งจาก `FirebaseMessaging` token callback `f0`/`zy0Var.i()`)
  - `"B"` → เขียน SharedPreferences หลายคู่
  - `"D"` → อ่าน SharedPreferences
  - `"C"` → เปิด image picker (`ACTION_PICK`, `MediaStore.Images.Media.EXTERNAL_CONTENT_URI`)
  - `"E"` → `ACTION_VIEW` เปิด URL
  - `"G"` → ตรวจ/เริ่มแอปผ่าน `yu0.h().A / x / C` (ส่ง package name + user id)
  - `"H"` → `s2.a(this, str).b()` (บรรทัด 119-125), `"J"` → `Boolean.valueOf(j0(this, str))` (บรรทัด 128-130), `"I"` → คืน `int[]{point.x, point.y}` จาก `Display.getRealSize` (บรรทัด 131-136)

### 5.5 Crash handler

- `p60.uncaughtException` (`p60.java:25-33`): เรียก handler เดิมก่อน, แปลง `Throwable.printStackTrace(StringWriter)` เป็น byte[] แล้วเรียก `Native.chl(byte[])`; เป็นการส่ง crash stack ไปยัง native (ความเชื่อมั่น กลาง-สูง; ยังไม่เห็นการอัปโหลดเครือข่ายใน Java)

## 6. สตริงสำคัญใน DEX

- URL (ไม่รวม URL ของ Android/Firebase library): `https://accounts.google.com/o/oauth2/v2/auth` (Google OAuth), `https://%s/%s/%s` (รูปแบบทั่วไป)
- Action เฉพาะของแอป: `com.snake.INTERNAL_OAUTH_RESULT`, `com.snake.INTERNAL_OAUTH_CANCELLED`, `com.snake.stub_receiver` (manifest)
- ContentProvider call protocol: `_Engine_|_init_process_`, `_Engine_|_client_`, `_S_|_server_`, `_S_|_server_name_`, `_S_|_P_target_`, `_S_|_P_user_id_`, `_S_|_UserId`, `_S_|_activity_info_`, `_S_|_activity_token_v_`, `_S_|_service_info_`, `_S_|_start_id_`, `_S_|_target_`, `_S_|_token_`, `_S_|_user_id_`
- ชื่อ native library: `"engine"` (สร้างจาก byte array), `"libapp.so"`, `"libflutter.so"`
- Notification channel: `com.snake.snake_engine`, `com.snake.snake_engine.inner`
- fake su path: ดูหัวข้อ 5.3 (`/system/app/Superuser.apk-fake`, `/system/xbin/su-fake`, ฯลฯ)
- ไม่พบสตริง `frida`, `xposed`, `magisk`, `ptrace`, `isDebuggerConnected` ใน DEX string pool
- ไม่พบ URL ของ backend `snakeengine.com` / `rest.snakeseller.com` ใน DEX (พบใน `libapp.so` เท่านั้น)

## 7. ข้อจำกัด

- ข้อจำกัดของรอบวิเคราะห์ DEX เดี่ยว: ตอนนั้นยังไม่มี `resources.arsc`/APK เต็ม ทำให้ชื่อ resource และค่า theme/label ของ manifest บางค่า resolve ไม่ได้ — **ต่อมาได้ตรวจ APK เต็ม** (`Snake Engine_2.2.6.apk`; `classes.dex` ใน APK byte-identical กับไฟล์แนบนี้) และ resolve manifest ครบแล้วใน `apk/manifest_resolved.md` (28 attribute refs / 10 unique; app refs 19 จุด resolve ได้ครบ) — ข้อจำกัดนี้ไม่ใช้กับผลรวมฉบับ APK เต็ม
- `Native.ilil(int)` ต้องอาศัย `libengine.so`; การวิเคราะห์ static ของ `libengine.so` ยังไม่สามารถถอดสตริงที่เข้ารหัสหรือผูก native method กับ implementation ได้ (ดู `libengine/analysis.md`)
- ยังไม่ได้รันบนอุปกรณ์/emulator และไม่ได้แก้ไขหรือรันไฟล์ต้นฉบับ
