# สถานะจริงของ Cortex — 11 ธ.ค. 2026 10:00

## คำตัดสิน: ยังไม่ทำงานตามเป้า (ยืนยันด้วยหลักฐาน)

เป้าหมายคือ "รัน 8 Ball Pool (`com.miniclip.eightballpool`) ได้เหมือนต้นแบบ" — **ยังไม่ถึง**
และ UI ของ Cortex **ไม่ใช่ UI ของต้นแบบ**

## สิ่งที่พิสูจน์แล้วว่าทำงาน (บนเครื่องจริง)

| ส่วน | หลักฐาน |
|---|---|
| Wire protocol ต้นแบบ | `VM` → `_S_|_server_`; `_Engine_|_init_process_` → `_Engine_|_client_` |
| storage conf 3 ไฟล์ | `uid/user/shared-user.conf` **byte-identical** กับ `com.snake` |
| package.conf framing | length-prefixed + UTF-16LE, header `17 00 00 00` (ต้นแบบ `1f 00 00 00`, ต่างเพราะความยาว) |
| ไม่คัดลอก APK | `root/data/app/<pkg>/` ไม่มี `base.apk` เหมือนต้นแบบ |
| guest activity (แอปทดสอบเล็ก) | `Cortex.Instr: guest activity instantiated` + เขียนไฟล์ผ่าน IO translation |
| `/proc` virtual | `root/proc/<pid>/cmdline` = guest package |

## สิ่งที่พัง (ต้นเหตุจริง ไม่ใช่การเดา)

### B-1 guest Application ของเกมตายที่ native

```
E/Cortex.GuestApp: guest Application failed: com.miniclip.eightballpool.EightBallPoolApplication
java.lang.UnsatisfiedLinkError: No implementation found for void
qwerty.asdfgh.zxcvbn.lkjhgf() ... at iOAjL0...<clinit>
```

สาเหตุ: ไลบรารีของ guest ไม่ถูก map ก่อนคลาสของมันถูก init
`package.conf` รุ่นก่อนชี้ `libDir` ไปที่ `root/data/app/<pkg>/lib` ซึ่ง **ว่าง**
ของจริงอยู่ที่ `/data/app/.../lib/arm64` (20 ไฟล์, `extractNativeLibs=true`)

→ แก้โค้ดให้ใช้ `ApplicationInfo.nativeLibraryDir` แล้ว **แต่ยังไม่เคยรันยืนยัน**
เพราะหลังติดตั้ง build ล่าสุด แพ็กเกจ `com.cortex` ถูกถอดออกจากเครื่อง
(`/data/user/0/com.cortex` ไม่มีอยู่แล้ว) — ต้องติดตั้งใหม่ก่อนทดสอบ

### B-2 ยังไม่มี VA-core ที่เกมต้องใช้

เกม Unity/IL2CPP ขนาด 174 MB ต้องการสิ่งที่ Cortex ยังไม่มี:

1. `NativeLibraryHelper`-style extraction + linker namespace ของ guest
2. ActivityThread swap เต็ม (`mBoundApplication`, `mInitialApplication`, `mInstrumentation`)
   — ปัจจุบันมีแค่ instrumentation patch
3. AMS/PMS interception (`startActivity`, `getPackageInfo`, `resolveIntent`)
4. IO redirection ครอบทั้ง process — hook 6 ตัว (open/openat/faccessat/mkdirat/statx) ไม่พอ
   เกมอ่าน `linker`/`/proc`/`/data/user` ตรง ๆ
5. Service/broadcast/receiver hooks

Cortex วันนี้เป็น "skeleton + wire parity" ไม่ใช่ VirtualApp

### B-3 UI ไม่ตรงต้นแบบ

- ต้นแบบ: Flutter 4 แท็บ (Home+Supported Games, Chat, Store/Get Subscription, Settings+Account/Language)
- สกัดจาก `libapp.so` ได้แค่บางส่วน: `Supported Games`, `Get Subscription`, `Account Manager`,
  `Chat is coming soon`, `Language` (มีจริง) — แต่ `Best Cheat Engine`, `8 Ball Pool`,
  `Carrom Pool`, `Soccer Stars`, `Read More` **ไม่อยู่ในรูป plaintext** (อยู่ใน Dart snapshot ที่ obfuscate)
- Cortex UI ปัจจุบัน = หน้าจอ status/apps/logs — คนละดีไซน์โดยสิ้นเชิง

## ข้อเสนอ: ทางเดียวที่คุ้ม

เลิกไล่ปะ parity ทีละจุด → **พอร์ต VirtualApp core เข้า Cortex** (ต้นแบบคือ VA fork อยู่แล้ว)

ลำดับที่ต้องทำ (แต่ละขั้นมี test บนเครื่องจริง):

1. `NativeLibraryHelper` + lib extract + linker namespace → Application ของเกมผ่าน
2. ActivityThread เต็มรูปแบบ (`mBoundApplication`/`mInitialApplication`) → เกมได้ `Application` จริง
3. AMS/PMS proxies → เกม `startActivity` ภายในตัวเองได้
4. IO redirection ครบ (เพิ่ม hook: `stat`, `lstat`, `readlink`, `access`, `execve`, `inotify`)
5. UI: decompile `libapp.so` ด้วย blutter → ได้ string/โครงสร้างครบ แล้วทำ Flutter UI ตาม

## สถานะ Git

branch `feat/prototype-call-parity` (ไม่ merge): wire parity, storage parity, install-by-reference,
guest Application runner, native preload — build ผ่านทุกครั้ง (`audit: clean`)
แต่ **ยังไม่มี runtime PASS สำหรับ 8 Ball Pool**
