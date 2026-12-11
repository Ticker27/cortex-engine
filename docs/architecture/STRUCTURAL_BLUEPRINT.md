# STRUCTURAL BLUEPRINT — ต้นแบบ 2.2.6 → Cortex

สกัดจาก `SE_2.2.6.apk` (SHA-256 `f8476086…96d561`) ด้วย androguard + ARSC
วันที่ 2026-12-11 · HEAD `998c9c5`

## 1. สิ่งที่ต้นแบบพรางชื่อ (ยืนยันแล้ว)

| สิ่งที่พราง | หลักฐาน | Cortex |
|---|---|---|
| ชื่อไฟล์ resource | `res/-1.xml`, `res/0Z.png`, `res/0c.9.png` (642 XML, 886 entries) — resource obfuscation | ไม่ต้องพราง (ไม่กระทบ behavior) |
| ชื่อ process ใน manifest | `android:process="@7F100041"` → `@string/engine_service_name` = **`:engine`** | **พอร์ตแล้ว**: `@string/engine_service_name` |
| ชื่อ theme | `@7F11045F` → `style/base_theme`, `@7F110122` → `style/LaunchTheme` | **พอร์ตแล้ว**: `res/values/styles.xml` |
| icon | `@7F0D0000` → `mipmap/ic_launcher` | Cortex ใช้ไอคอนตัวเอง |
| method/class ใน dex | `qwerty.asdfgh.zxcvbn`, `iOAjL0…` (string encryption + RegisterNatives) | ไม่ต้องเลียนแบบชื่อ |

## 2. Manifest — ต้นแบบ 51 component

### Activities 20
| ต้นแบบ | attrs | Cortex |
|---|---|---|
| `com.Entry` | exported, theme=LaunchTheme, launchMode=singleTop, orientation=portrait, 1 filter | host `MainActivity` (module แยก) — ต้องใส่ theme/orientation ให้ตรง |
| `helper.ProxyActivity` | exported | `stub.ProxyActivity` (base) ✅ |
| `helper.ProxyActivity$Pn` | proc `:pn`, exported, **base_theme**, orientation=portrait(slot0), pip | ✅ P0–P3 |
| `helper.ProxyActivity$Pn_L` | proc `:pn`, exported, **base_theme**, orientation=landscape, pip | ✅ P0_L–P3_L |
| `helper.TransparentProxyActivity$Pn` | proc `:pn`, exported, `@android:Theme.Translucent.NoTitleBar`, pip | ✅ (เพิ่ม theme แล้ว) |
| `helper.ProxyPendingActivity$Pn` | proc `:pn`, exported, Translucent, noHistory | ✅ (เพิ่ม theme แล้ว) |
| `helper.InternalWebBrowser` | not exported, launchMode=singleTask, VIEW filter | **พอร์ตใหม่**: `stub.InternalWebBrowser` ✅ |
| `gms.GoogleApiActivity` | — | ไม่พอร์ต (GMS — product decision) |

### Services 17
| ต้นแบบ | Cortex |
|---|---|
| `DaemonService` + `$DaemonInnerService` (proc `:engine`) | ✅ |
| `ProxyService$P0..P3` (exported) | ✅ |
| `ProxyJobService$P0..P3` (exported) | ✅ |
| `ProxyVpnService` (BIND_VPN_SERVICE, filter) | ✅ |
| Firebase/GMS/datatransport 4 ตัว | ไม่พอร์ต (optional) |

### Providers 9
| ต้นแบบ | Cortex |
|---|---|
| `SystemCallProvider` (exported, authority `<pkg>.helper.SystemCallProvider`) | ✅ |
| `ProxyContentProvider$P0..P3` (exported, `<pkg>.proxy_content_provider_n`) | ✅ |
| `androidx.core.content.FileProvider` (`<pkg>.fileprovider`) | **ยังไม่พอร์ต** |
| `helper.FileProvider` (`<pkg>.helper.FileProvider`) | **ยังไม่พอร์ต** |
| FirebaseInit / androidx-startup | Cortex มี androidx-startup จาก dependency เท่านั้น |

### Receivers 5
| ต้นแบบ | Cortex |
|---|---|
| `ProxyBroadcastReceiver` (proc `:engine`, exported, BOOT_COMPLETED + MY_PACKAGE_REPLACED) | ✅ |
| Firebase / GMS / transport / profileinstaller | มีเฉพาะ profileinstaller (จาก dependency) |

### Application
| ต้นแบบ | Cortex |
|---|---|
| `com.snake.App`, label, **`extractNativeLibs=false`** | `com.cortex.HostApp` — ต้องตรวจ `extractNativeLibs` ให้ตรง |

## 3. Assets / Flutter

ต้นแบบ (`assets/flutter_assets/`):
`AssetManifest.bin/.json`, `FontManifest.json`, `NOTICES.Z`, `shaders/ink_sparkle.frag`,
`fonts/fa-{light-300,regular-400,solid-900}.woff`, `fonts/slick.ttf`,
`assets/{discord,facebook,link,telegram,whatsapp}.svg`

Cortex: Flutter host มี asset ของตัวเอง — **ยังไม่มี** ชุดนี้
→ ต้องตัดสินว่าใช้ icon/ฟอนต์ของเราเองหรือพอร์ต (Font Awesome = OFL, `slick.ttf` เป็น proprietary)

## 4. res/ ที่ Cortex สร้างใหม่ (พอร์ตแล้ว)

```
engine/stub/src/main/res/values/strings.xml   engine_service_name = ":engine", app_name
engine/stub/src/main/res/values/styles.xml    base_theme / LaunchTheme / NormalTheme
```

`base_theme` = Theme.Translucent.NoTitleBar + windowBackground black + fullscreen + no dim
`LaunchTheme` = Theme.Light.NoTitleBar + black window (เหมือน Flutter host ปกติ)

## 5. สถานะการติดตั้งจริง (ยืนยันบนเครื่อง)

```
Provider  com.cortex/.engine.stub.ProxyContentProvider$P0..P3
Provider  com.cortex/.engine.stub.SystemCallProvider   authority com.cortex.helper.SystemCallProvider
Receiver  com.cortex/.engine.stub.ProxyBroadcastReceiver
Service   com.cortex/.engine.stub.ProxyVpnService (BIND_VPN_SERVICE)
Activity  com.cortex/.MainActivity
installed OK · versionName 1.0.0 · APK SHA-256 8e16cba8…8278
```

## 6. งานที่ยังค้าง (ตามลำดับ)

1. `FileProvider` 2 ตัว (androidx + helper) + authority ให้ตรง
2. Host `MainActivity` attributes: `LaunchTheme`, orientation, launchMode
3. `extractNativeLibs` ของ host manifest ให้เทียบต้นแบบ
4. Assets/ฟอนต์/SVG (ต้องตัดสินเรื่องลิขสิทธิ์)
5. VPackageManagerService / VActivityManagerService (ชั้นที่ยังไม่เริ่ม — ตามรายงานก่อนหน้า)
