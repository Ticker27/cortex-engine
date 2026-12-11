# ความคืบหน้า VA-core — 11 ธ.ค. 2026

## สถานะ: ยังไม่ boot 8 Ball Pool แต่บล็อกเกอร์เลื่อนลึกขึ้นชัดเจน

### ทำเสร็จและยืนยันบนเครื่อง

| ขั้น | หลักฐาน |
|---|---|
| attach ผ่าน (เดิม reject) | `attached: ClientConfig(pkg=com.miniclip.eightballpool …) (ioRules=6, hooks=complete)` |
| init_process คืน client binder | `init_process slot 0 -> client binder BinderProxy` |
| guest ApplicationInfo swap (VA core) | `Cortex.GuestAppInfo: guest ApplicationInfo installed` |
| Activity ของเกมถูกสร้าง | `guest activity instantiated: …EightBallPoolActivity` + `create …EightBallPoolActivity` |
| import ไม่อ้าง path ปลอม | `apk=/data/app/.../base.apk lib=/data/app/.../lib/arm64` (platform จริง) |

### บล็อกเกอร์ปัจจุบัน (แม่นและแคบ)

```
FATAL EXCEPTION: com.cortex:p0
java.lang.UnsatisfiedLinkError: No implementation found for
  void qwerty.asdfgh.zxcvbn.lkjhgf()
  at iOAjL0…nSHC76.<clinit>
  at …EightBallPoolActivity.onCreate
```

**สาเหตุ:** คลาส `qwerty.asdfgh.zxcvbn` ถูก register natives ไว้ใน lib ของเกม
แต่ **ไม่มีใครโหลด lib นั้น** เพราะในแอปจริง ตัวที่โหลดคือ **ContentProvider**
(`androidx.startup` / FirebaseInitProvider / ตัวเกมเอง) ซึ่ง Android รัน *ก่อน*
`Application.onCreate` — และ virtual process ของเรายัง **ไม่รัน provider ของ guest เลย**

พิสูจน์ประกอบ: grep ทุก `.so` ในโฟลเดอร์ lib ของเกม **ไม่พบ** ทั้ง
`Java_qwerty_asdfgh_zxcvbn_lkjhgf` และ `RegisterNatives` แบบ plaintext
⇒ natives ถูก register ใน `JNI_OnLoad` แบบ obfuscate และ lib ต้องถูก `dlopen`
ก่อนคลาสนั้นถูก init

### ขั้นถัดไป (VA core ที่ยังขาด)

1. **Provider lifecycle**: เก็บ providers ใน `package.conf` แล้วรัน
   `ContentProvider.attachInfo()` + `onCreate()` ตามลำดับที่ PackageManager กำหนด
   (นี่คือจุดที่โหลด native libs ของเกม)
2. **Application lifecycle เต็ม**: `mInitialApplication` + `onCreate` ก่อน provider
3. **AMS/PMS proxies**: ให้เกมเรียก `startActivity`/`getPackageInfo` ของตัวเองได้

### ปิดช่องที่ลองแล้วไม่ได้ผล (บันทึกไว้เพื่อไม่วนซ้ำ)

- preload ทั้ง 20 lib เข้า process host → process ตาย (soname ชนกับ libc++ ของ engine)
- แก้ `package.conf` ให้ชี้ platform lib ถูกต้อง → ดีขึ้น แต่ไม่พอ เพราะไม่มีใครเรียก load

### Git

branch `feat/prototype-call-parity` — commit ล่าสุด `54bceba` (VA ApplicationInfo), build success,
APK `c9bac55d…`, `audit: clean`, ไม่ merge main
