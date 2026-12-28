# AndroidManifest.xml — ถอดจาก APK เต็มและ resolve resource แล้ว

- แหล่ง decode: `apk/apktool_full/AndroidManifest.xml` (SHA-256 `1af21719812147e31ab0fdad0298bb67556a60f66f82d4751598f52a311ab223`, 324 บรรทัด)
- ต้นฉบับใน APK: `AndroidManifest.xml` 55,176 B SHA-256 `3471243c394371496cfdab37eb7a2ccd33389612b221a39c51148267ef9440a0` (เหมือนไฟล์แนบเดิมทุกไบต์)
- หลักฐานประกอบ: `apk/badging.txt`, `apk/manifest_xmltree.txt`, `apk/resources.txt`, `apk/apktool_full/res/values/*.xml`, `apk/apktool_full/res/xml/*.xml`
- เอกสารนี้เป็นแหล่งจริงสำหรับ manifest; `manifest/summary.md` เดิมถอดจาก AXML เดี่ยวที่ไม่มี `resources.arsc` และมีค่า theme/process/icon ที่ล้าสมัย (ดู Addendum ที่ต้นไฟล์นั้น)

## 1. แพ็กเกจ / SDK / application

| รายการ | ค่า |
|---|---|
| package | `com.snake` |
| versionName | `2.2.6` (aapt2 xmltree, badging, apktool.yml) |
| versionCode | **ไม่มี attribute `android:versionCode` ใน binary manifest; `aapt2 dump badging` แสดง `versionCode=''`** |
| compileSdkVersion | `35` (codename `15`) |
| minSdkVersion / targetSdkVersion | `28` / `35` (aapt2 badging; decoded XML ไม่มี `<uses-sdk>`) |
| platformBuildVersion | `35` / `15` |
| application android:name | `com.snake.App` |
| application android:label | `Snake Engine` (literal ใน manifest) |
| application android:icon | `@mipmap/ic_launcher` → `res/mipmap-anydpi/ic_launcher.xml` (adaptive: background `@color/ic_launcher_background` = `#00102a`, foreground `@mipmap/ic_launcher_foreground`) |
| application android:appComponentFactory | `androidx.core.app.CoreComponentFactory` |
| application android:extractNativeLibs | `false` |
| application android:vmSafeMode | `true` |
| app meta-data `flutterEmbedding` | `2` |
| app meta-data `com.google.android.gms.version` | `@integer/google_play_services_version` → `12451000` |
| app property `android.adservices.AD_SERVICES_CONFIG` | `@xml/ga_ad_services_config` → `res/xml/ga_ad_services_config.xml`: `<ad-services-config><attribution allowAllToAccess="true" /></ad-services-config>` |
| `<uses-library>` | `androidx.window.extensions` (required=false), `androidx.window.sidecar` (required=false), `android.ext.adservices` (required=false) |

## 2. Resource references ใน manifest (resolve แล้ว)

| reference | จำนวนจุด | ค่าที่ resolve / ความหมาย |
|---|---:|---|
| `@android:style/Theme.Translucent` | 8 | Android framework style `@android:style/Theme.Translucent` (resource ของ framework ไม่อยู่ใน resources.arsc ของแอป; standalone decode เดิมแสดงเป็น `@style/Theme.Translucent` โดยผิด) |
| `@style/base_theme` | 8 | style `base_theme`: parent `@android:style/Theme.Light.NoTitleBar`; items: `android:windowBackground`=`@android:color/transparent`, `android:windowDisablePreview`=`true` |
| `@string/engine_service_name` | 4 | `:engine` |
| `@xml/filepath` | 2 | `res/xml/filepath.xml`: `files-path` name=`internal_files` path=`.`; `cache-path` name=`cache` path=`.`; `external-path` name=`external` path=`.`; `external-files-path` name=`external_files` path=`.`; `external-cache-path` name=`external_cache` path=`.` |
| `@android:style/Theme.Translucent.NoTitleBar` | 1 | Android framework style `@android:style/Theme.Translucent.NoTitleBar` (resource ของ framework) |
| `@integer/google_play_services_version` | 1 | `12451000` |
| `@mipmap/ic_launcher` | 1 | adaptive icon `res/mipmap-anydpi/ic_launcher.xml` (background `@color/ic_launcher_background` = `#00102a`; foreground `@mipmap/ic_launcher_foreground`); มี webp ความหนาแน่น mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi (launcher/round/foreground) |
| `@style/LaunchTheme` | 1 | style `LaunchTheme`: parent `@style/Theme.AppCompat.DayNight.NoActionBar` (AppCompat DayNight NoActionBar; `resources.txt` มีทั้ง default และ `(night)` parent → `0x01030009`); items: `android:windowBackground`=`@drawable/launch_background` |
| `@style/NormalTheme` | 1 | style `NormalTheme`: parent `@style/Theme.AppCompat.DayNight.NoActionBar` (AppCompat DayNight NoActionBar; `resources.txt` มีทั้ง default และ `(night)` parent → `0x01030009`); items: `android:windowBackground`=`?android:colorBackground` |
| `@xml/ga_ad_services_config` | 1 | `res/xml/ga_ad_services_config.xml`: `<attribution allowAllToAccess="true" />` |

- รวม attribute refs: **28 จุด** / **10 unique**; เป็น resource ของแอป **19 จุด** (resolve ได้ครบจาก `values/`), framework refs **9 จุด**
- `android:process="@string/engine_service_name"` ทุกจุด → **`:engine`** (`res/values/strings.xml`)

## 3. Permissions / features / queries

- `<uses-permission>`: **184 รายการ**, ชื่อไม่ซ้ำ **174**, ชื่อที่ซ้ำ **10 ชื่อ**
  - ซ้ำ: `android.permission.CALL_PHONE` ×2, `android.permission.CAMERA` ×2, `android.permission.GET_INTENT_SENDER_INTENT` ×2, `android.permission.PROCESS_OUTGOING_CALLS` ×2, `android.permission.QUERY_ALL_PACKAGES` ×2, `com.android.launcher.permission.READ_SETTINGS` ×2, `com.htc.launcher.permission.READ_SETTINGS` ×2, `com.huawei.android.launcher.permission.CHANGE_BADGE` ×2, `com.huawei.android.launcher.permission.READ_SETTINGS` ×2, `com.oppo.launcher.permission.READ_SETTINGS` ×2
- `<permission>`: `com.snake.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` protectionLevel=`signature`
- `<uses-feature>`: `android.hardware.camera` required=(ไม่ระบุ → default true)
- `<uses-feature>`: `android.hardware.camera.autofocus` required=false
- `<uses-feature>`: `android.hardware.nfc` required=false
- `<queries><intent>`: action=['android.intent.action.PROCESS_TEXT'], mimeType=['text/plain']

## 4. Components — รวม 51 รายการ, exported=true 34, exported=false 17

| ประเภท | ทั้งหมด | exported=true | exported=false | exported=true และไม่มี permission |
|---|---:|---:|---:|---:|
| activity | 20 | 18 | 2 | 18 |
| service | 17 | 8 | 9 | 4 |
| receiver | 5 | 3 | 2 | 1 |
| provider | 9 | 5 | 4 | 5 |
| **รวม** | **51** | **34** | **17** | **28** |

### 4.1 Activity (20)

| ชื่อ | exported | process | permission | ค่าหลัก | ค่าอื่น / children |
|---|---|---|---|---|---|
| `com.Entry` | true | — | — | theme=`@style/LaunchTheme` | configChanges=`locale\|keyboard\|keyboardHidden\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|density\|layoutDirection\|fontScale`; hardwareAccelerated=`true`; launchMode=`singleTop`; screenOrientation=`portrait`; taskAffinity=``; windowSoftInputMode=`adjustResize`; meta{name=io.flutter.embedding.android.NormalTheme, resource=@style/NormalTheme (style; ดู §2)}; intent-filter{action=android.intent.action.MAIN ; category=android.intent.category.LAUNCHER} |
| `com.snake.helper.ProxyActivity` | true | — | — | — | — |
| `com.snake.helper.InternalWebBrowser` | false | — | — | — | launchMode=`singleTask`; intent-filter{action=android.intent.action.VIEW ; category=android.intent.category.DEFAULT,android.intent.category.BROWSABLE ; data=scheme=http;scheme=https} |
| `com.snake.helper.ProxyActivity$P0` | true | :p0 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; screenOrientation=`portrait`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P0_L` | true | :p0 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; screenOrientation=`landscape`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P1` | true | :p1 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P1_L` | true | :p1 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; screenOrientation=`landscape`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P2` | true | :p2 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P2_L` | true | :p2 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; screenOrientation=`landscape`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P3` | true | :p3 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyActivity$P3_L` | true | :p3 | — | theme=`@style/base_theme` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; screenOrientation=`landscape`; supportsPictureInPicture=`true` |
| `com.snake.helper.TransparentProxyActivity$P0` | true | :p0 | — | theme=`@android:style/Theme.Translucent` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.TransparentProxyActivity$P1` | true | :p1 | — | theme=`@android:style/Theme.Translucent` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.TransparentProxyActivity$P2` | true | :p2 | — | theme=`@android:style/Theme.Translucent` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.TransparentProxyActivity$P3` | true | :p3 | — | theme=`@android:style/Theme.Translucent` | configChanges=`mcc\|mnc\|locale\|touchscreen\|keyboard\|keyboardHidden\|navigation\|orientation\|screenLayout\|uiMode\|screenSize\|smallestScreenSize\|fontScale`; supportsPictureInPicture=`true` |
| `com.snake.helper.ProxyPendingActivity$P0` | true | :p0 | — | theme=`@android:style/Theme.Translucent` | — |
| `com.snake.helper.ProxyPendingActivity$P1` | true | :p1 | — | theme=`@android:style/Theme.Translucent` | — |
| `com.snake.helper.ProxyPendingActivity$P2` | true | :p2 | — | theme=`@android:style/Theme.Translucent` | — |
| `com.snake.helper.ProxyPendingActivity$P3` | true | :p3 | — | theme=`@android:style/Theme.Translucent` | — |
| `com.google.android.gms.common.api.GoogleApiActivity` | false | — | — | theme=`@android:style/Theme.Translucent.NoTitleBar` | — |

### 4.2 Service (17)

| ชื่อ | exported | process | permission | ค่าหลัก | ค่าอื่น / children |
|---|---|---|---|---|---|
| `com.google.firebase.messaging.FirebaseMessagingService` | false | — | — | — | directBootAware=`true`; intent-filter{action=com.google.firebase.MESSAGING_EVENT} |
| `com.google.firebase.components.ComponentDiscoveryService` | false | — | — | — | directBootAware=`true`; meta{name=com.google.firebase.components:com.google.firebase.messaging.FirebaseMessagingKtxRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.messaging.FirebaseMessagingRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.analytics.connector.internal.AnalyticsConnectorRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.installations.FirebaseInstallationsKtxRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.installations.FirebaseInstallationsRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.ktx.FirebaseCommonLegacyRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.FirebaseCommonKtxRegistrar, value=com.google.firebase.components.ComponentRegistrar}; meta{name=com.google.firebase.components:com.google.firebase.datatransport.TransportRegistrar, value=com.google.firebase.components.ComponentRegistrar} |
| `com.snake.helper.DaemonService` | false | @string/engine_service_name → `:engine` | — | foregroundServiceType=`dataSync\|specialUse` | property{name=android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE, value=snake_engine} |
| `com.snake.helper.DaemonService$DaemonInnerService` | false | @string/engine_service_name → `:engine` | — | foregroundServiceType=`dataSync\|specialUse` | property{name=android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE, value=snake_engine_inner} |
| `com.snake.helper.ProxyVpnService` | false | — | android.permission.BIND_VPN_SERVICE | — | enabled=`true`; intent-filter{action=android.net.VpnService}; meta{name=android.net.VpnService.SUPPORTS_ALWAYS_ON, value=true} |
| `com.snake.helper.ProxyService$P0` | true | :p0 | — | — | — |
| `com.snake.helper.ProxyService$P1` | true | :p1 | — | — | — |
| `com.snake.helper.ProxyService$P2` | true | :p2 | — | — | — |
| `com.snake.helper.ProxyService$P3` | true | :p3 | — | — | — |
| `com.snake.helper.ProxyJobService$P0` | true | :p0 | android.permission.BIND_JOB_SERVICE | — | — |
| `com.snake.helper.ProxyJobService$P1` | true | :p1 | android.permission.BIND_JOB_SERVICE | — | — |
| `com.snake.helper.ProxyJobService$P2` | true | :p2 | android.permission.BIND_JOB_SERVICE | — | — |
| `com.snake.helper.ProxyJobService$P3` | true | :p3 | android.permission.BIND_JOB_SERVICE | — | — |
| `com.google.android.gms.measurement.AppMeasurementService` | false | — | — | — | enabled=`true` |
| `com.google.android.gms.measurement.AppMeasurementJobService` | false | — | android.permission.BIND_JOB_SERVICE | — | enabled=`true` |
| `com.google.android.datatransport.runtime.backends.TransportBackendDiscovery` | false | — | — | — | meta{name=backend:com.google.android.datatransport.cct.CctBackendFactory, value=cct} |
| `com.google.android.datatransport.runtime.scheduling.jobscheduling.JobInfoSchedulerService` | false | — | android.permission.BIND_JOB_SERVICE | — | — |

### 4.3 Receiver (5)

| ชื่อ | exported | process | permission | ค่าหลัก | ค่าอื่น / children |
|---|---|---|---|---|---|
| `com.google.firebase.iid.FirebaseInstanceIdReceiver` | true | — | com.google.android.c2dm.permission.SEND | intent-filter{action=com.google.android.c2dm.intent.RECEIVE} | meta{name=com.google.android.gms.cloudmessaging.FINISHED_AFTER_HANDLED, value=true} |
| `com.snake.helper.ProxyBroadcastReceiver` | true | @string/engine_service_name → `:engine` | — | intent-filter{action=com.snake.stub_receiver} | enabled=`true` |
| `com.google.android.gms.measurement.AppMeasurementReceiver` | false | — | — | — | enabled=`true` |
| `com.google.android.datatransport.runtime.scheduling.jobscheduling.AlarmManagerSchedulerBroadcastReceiver` | false | — | — | — | — |
| `androidx.profileinstaller.ProfileInstallReceiver` | true | — | android.permission.DUMP | intent-filter{action=androidx.profileinstaller.action.INSTALL_PROFILE}; intent-filter{action=androidx.profileinstaller.action.SKIP_FILE}; intent-filter{action=androidx.profileinstaller.action.SAVE_PROFILE}; intent-filter{action=androidx.profileinstaller.action.BENCHMARK_OPERATION} | directBootAware=`false`; enabled=`true` |

### 4.4 Provider (9)

| ชื่อ | exported | process | permission | ค่าหลัก | ค่าอื่น / children |
|---|---|---|---|---|---|
| `com.snake.helper.SystemCallProvider` | true | @string/engine_service_name → `:engine` | — | authorities=`com.snake.helper.SystemCallProvider` | enabled=`true` |
| `androidx.core.content.FileProvider` | false | — | — | authorities=`com.snake.fileprovider` | grantUriPermissions=`true`; meta{name=android.support.FILE_PROVIDER_PATHS, resource=@xml/filepath (xml; ดู §2)} |
| `com.snake.helper.FileProvider` | false | — | — | authorities=`com.snake.helper.FileProvider` | grantUriPermissions=`true`; meta{name=android.support.FILE_PROVIDER_PATHS, resource=@xml/filepath (xml; ดู §2)} |
| `com.snake.helper.ProxyContentProvider$P0` | true | :p0 | — | authorities=`com.snake.proxy_content_provider_0` | — |
| `com.snake.helper.ProxyContentProvider$P1` | true | :p1 | — | authorities=`com.snake.proxy_content_provider_1` | — |
| `com.snake.helper.ProxyContentProvider$P2` | true | :p2 | — | authorities=`com.snake.proxy_content_provider_2` | — |
| `com.snake.helper.ProxyContentProvider$P3` | true | :p3 | — | authorities=`com.snake.proxy_content_provider_3` | — |
| `com.google.firebase.provider.FirebaseInitProvider` | false | — | — | authorities=`com.snake.firebaseinitprovider` | directBootAware=`true`; initOrder=`100` |
| `androidx.startup.InitializationProvider` | false | — | — | authorities=`com.snake.androidx-startup` | meta{name=androidx.emoji2.text.EmojiCompatInitializer, value=androidx.startup}; meta{name=androidx.lifecycle.ProcessLifecycleInitializer, value=androidx.startup}; meta{name=androidx.profileinstaller.ProfileInstallerInitializer, value=androidx.startup} |

## 5. รายการ exported=true ที่ไม่มี permission (ตาม manifest)

| ประเภท | ชื่อ | process |
|---|---|---|
| activity | `com.Entry` | — |
| activity | `com.snake.helper.ProxyActivity` | — |
| activity | `com.snake.helper.ProxyActivity$P0` | :p0 |
| activity | `com.snake.helper.ProxyActivity$P0_L` | :p0 |
| activity | `com.snake.helper.ProxyActivity$P1` | :p1 |
| activity | `com.snake.helper.ProxyActivity$P1_L` | :p1 |
| activity | `com.snake.helper.ProxyActivity$P2` | :p2 |
| activity | `com.snake.helper.ProxyActivity$P2_L` | :p2 |
| activity | `com.snake.helper.ProxyActivity$P3` | :p3 |
| activity | `com.snake.helper.ProxyActivity$P3_L` | :p3 |
| activity | `com.snake.helper.TransparentProxyActivity$P0` | :p0 |
| activity | `com.snake.helper.TransparentProxyActivity$P1` | :p1 |
| activity | `com.snake.helper.TransparentProxyActivity$P2` | :p2 |
| activity | `com.snake.helper.TransparentProxyActivity$P3` | :p3 |
| activity | `com.snake.helper.ProxyPendingActivity$P0` | :p0 |
| activity | `com.snake.helper.ProxyPendingActivity$P1` | :p1 |
| activity | `com.snake.helper.ProxyPendingActivity$P2` | :p2 |
| activity | `com.snake.helper.ProxyPendingActivity$P3` | :p3 |
| service | `com.snake.helper.ProxyService$P0` | :p0 |
| service | `com.snake.helper.ProxyService$P1` | :p1 |
| service | `com.snake.helper.ProxyService$P2` | :p2 |
| service | `com.snake.helper.ProxyService$P3` | :p3 |
| receiver | `com.snake.helper.ProxyBroadcastReceiver` | @string/engine_service_name → `:engine` |
| provider | `com.snake.helper.SystemCallProvider` | @string/engine_service_name → `:engine` |
| provider | `com.snake.helper.ProxyContentProvider$P0` | :p0 |
| provider | `com.snake.helper.ProxyContentProvider$P1` | :p1 |
| provider | `com.snake.helper.ProxyContentProvider$P2` | :p2 |
| provider | `com.snake.helper.ProxyContentProvider$P3` | :p3 |

- รวม **28 รายการ** (activity 18 + service 4 + receiver 1 + provider 5); อีก 6 รายการ exported=true มี permission กำกับ: `ProxyJobService$P0..P3` (`android.permission.BIND_JOB_SERVICE`), `FirebaseInstanceIdReceiver` (`com.google.android.c2dm.permission.SEND`), `ProfileInstallReceiver` (`android.permission.DUMP`)

## 6. ข้อสังเกตและข้อแก้จาก `manifest/summary.md` เดิม

- `versionCode` ไม่มีใน binary manifest (`aapt2 dump badging`: `versionCode=''`); ระบุได้เพียง `versionName=2.2.6`
- `DaemonService`, `DaemonService$DaemonInnerService`, `ProxyBroadcastReceiver`, `SystemCallProvider`: process attr เป็น `@string/engine_service_name` → **`:engine`** (ไม่ใช่ `(default)`)
- `TransparentProxyActivity$P0..P3` และ `ProxyPendingActivity$P0..P3`: theme เป็น **`@android:style/Theme.Translucent`** (framework) — standalone decode เดิมแสดง `@style/Theme.Translucent` ซึ่งไม่มีอยู่ใน full manifest/resources ของแอป
- `GoogleApiActivity`: theme `@android:style/Theme.Translucent.NoTitleBar` (framework)
- `ProxyActivity$P0..P3(_L)`: theme `@style/base_theme` (parent `@android:style/Theme.Light.NoTitleBar`; windowBackground `@android:color/transparent`; windowDisablePreview `true`)
- `com.Entry`: theme `@style/LaunchTheme` (parent `Theme.AppCompat.DayNight.NoActionBar`; windowBackground `@drawable/launch_background` → layer `?android:colorBackground`), meta NormalTheme `@style/NormalTheme` (parent เดียวกัน; windowBackground `?android:colorBackground`)
- `application`: icon `@mipmap/ic_launcher` (adaptive), label literal `Snake Engine`; FileProvider meta `@xml/filepath` (files/cache/external/external_files/external_cache ชี้ `.`); GMS meta `@integer/google_play_services_version` = `12451000`; app property `AD_SERVICES_CONFIG` = `@xml/ga_ad_services_config`
- รายการ exported=true ไม่มี permission ฝั่ง non-activity ยังมี **10 รายการ** เหมือนเดิม (`ProxyService$P0..P3`, `ProxyBroadcastReceiver`, `SystemCallProvider`, `ProxyContentProvider$P0..P3`); รวม activity เป็น 28 รายการ

