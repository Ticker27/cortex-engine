# CALL FLOW PARITY — CORTEX vs PROTOTYPE (recovered from extracted artifacts)

**Date:** 2026-12-11 01:05–01:35 +07:00  
**Prototype:** `SE_2.2.6.apk` (SHA-256 `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561`) — `classes.dex` instruction dumps + decoded `AndroidManifest.xml`  
**Cortex:** HEAD `ea41dc37d64b184d546a6f7c268e5b27dbc1e697` (branch `fix/phase-1.1-callflow-guard`)  
**Mode:** read-only static comparison. No source modified. No device test for the newly recovered items.

---

## 0. Method

Prototype facts were recovered by parsing `classes.dex` (androguard) and printing the exact `const-string` operands and `invoke` targets inside:

| Prototype class | Method | Why it matters |
|---|---|---|
| `Lcom/snake/helper/ProxyContentProvider;` | `call(String,String,Bundle)` | slot-level bootstrap |
| `Lcom/snake/helper/SystemCallProvider;` | `call(String,String,Bundle)`, `b(Bundle)` | server binder lookup |
| `Landroidx/appcompat/view/menu/a7;` | `m(...)` | **client side** of the slot bootstrap |
| `Landroidx/appcompat/view/menu/yu0;` | `t(String)` | **client side** of server lookup |
| `Lcom/snake/helper/DaemonService;` / `$DaemonInnerService;` | `a`, `c`, `onStartCommand` | daemon + Flutter channels |
| `Lcom/snake/helper/{Proxy,TransparentProxy,ProxyPending}Activity;` | — | activity family |
| `Landroidx/appcompat/view/menu/xs0;` | `<clinit>` | `ActivityThread.attach` reflection |

(Obfuscated classes are renamed into `androidx.appcompat.view.menu.*`; their identity is evidenced by the protocol strings they carry, not by their names.)

---

## 1. Prototype call flow (reconstructed, VERIFIED)

```text
[client process :pN]
  │
  ├─ (1) ContentResolver.call(
  │        uri  = content://<hostPkg>.proxy_content_provider_<slot>      [format: "%s.proxy_content_provider_%d"]
  │        method = "_Engine_|_init_process_"
  │        extras = Bundle { "SnakeEngine_client_config" -> Parcelable }
  │                 extras.setClassLoader(provider.getClassLoader())
  │      )
  │
  └─ ProxyContentProvider.call
        str "_Engine_|_init_process_" ; equals(method)
        extras.setClassLoader(getClassLoader())
        cfg = extras.getParcelable("SnakeEngine_client_config")
        <engine singleton>.P2(cfg)                     ← adopt client config
        reply = Bundle { "_Engine_|_client_" -> IBinder }    [putBinder helper]

[client]
  │
  ├─ (2) ContentResolver.call(
  │        uri    = content://<hostPkg>.SystemCallProvider       (authority == class FQCN)
  │        method = "VM"
  │        extras = Bundle { "_S_|_server_name_" -> String }
  │      )
  │
  └─ SystemCallProvider.call
        b(extras)  → setClassLoader + iterate keySet (unparcel)
        if method == "VM":
            name = extras.getString("_S_|_server_name_")
            binder = <binder registry>.b(name)          [at0.b(String) -> IBinder]
            reply = Bundle { "_S_|_server_" -> binder }

  … binder obtained is used by the client afterwards (yu0.t returns IBinder)

[engine/daemon]
  DaemonService (foreground service)
    notification channel "com.snake.snake_engine" / "Snake Engine Service Channel"
    Flutter channel  "com.snake.snake_engine"            (DaemonService.a/c)
  DaemonService$DaemonInnerService
    Flutter channel  "com.snake.snake_engine.inner"      (onStartCommand)
  <engine singleton> sv0: a()/b()   — explicit init path invoked from SystemCallProvider.a()

[activity layer]
  ActivityThread.attach reflected & patched   (xs0.<clinit>, 68 Instrumentation/ActivityThread invoke sites)
  ProxyActivity            (only <init> + onNewIntent  → work is done by the patch layer)
  TransparentProxyActivity extends ProxyActivity        (+P0..P3)
  ProxyPendingActivity extends Activity, has onCreate   (+P0..P3)  ← PendingIntent-capable family
```

## 2. Cortex call flow (current source)

```text
[client]
  GuestLauncher.attach                       (GuestLauncher.kt:167–197)
    uri    = content://<hostPkg>.proxy_provider_<slot>     (EngineContract.kt:36,39)
    method = "engine.v1.attach"                            (EngineContract.kt:16)
    extras = Bundle { "engine.v1.client_config" -> ClientConfig(Parcelable) }   (:24)
    reply  → read "engine.v1.result_code" ONLY             (:190–193)

  ProxyContentProvider.call                  (ProxyContentProvider.kt:24–25)
    → ProxyBridge.onProviderCall             (ProxyBridge.kt:70–79)
       "engine.v1.attach" → handleAttach     (:82–110)
          extras.classLoader = ClientConfig loader
          cfg = getParcelable("engine.v1.client_config")
          validate version / slotId
          Engine.onClientAttached(cfg)
          reply = { result_code, "engine.v1.client_binder" -> ClientBinder(cfg) }   (:105–108)

[client]
  GuestLauncher.attach reads only result_code → **KEY_CLIENT_BINDER is never consumed**
  (rg 'KEY_CLIENT_BINDER' → only ProxyBridge.kt:107 and EngineContract.kt:26)

[server]
  SystemCallProvider.call                    (SystemCallProvider.kt:30–33)
    if method != "engine.v1.resolve" → super.call → null
    "engine.v1.resolve" (EngineContract.kt:19)
      extras { "engine.v1.service_name" } (:27)
      reply = { result_code, service_name, "engine.v1.service_binder" -> binder }  (:55–59)
```

Cortex has **no** equivalent of:
- `DaemonService` hosting Flutter channels (Cortex daemon exists but see §5),
- `TransparentProxyActivity` / `ProxyPendingActivity` families,
- `ActivityThread.attach` patching (Cortex replaces `Instrumentation` instead — `ActivityThreadPatcher.kt`).

---

## 3. Side-by-side parity table

| # | Call point | Prototype (verified) | Cortex (verified) | Verdict |
|---|---|---|---|---|
| 1 | Slot bootstrap method | `"_Engine_|_init_process_"` | `"engine.v1.attach"` | **DIFFERENT (wire)** |
| 2 | Slot authority | `<pkg>.proxy_content_provider_<n>` | `<pkg>.proxy_provider_<n>` | **DIFFERENT (name)** |
| 3 | Client config key | `"SnakeEngine_client_config"` (Parcelable) | `"engine.v1.client_config"` (ClientConfig Parcelable) | **DIFFERENT (key)**, same shape |
| 4 | Slot reply | `Bundle{"_Engine_|_client_" -> IBinder}` | `Bundle{"engine.v1.client_binder" -> ClientBinder}` | **DIFFERENT (key)**, same shape |
| 5 | Slot reply consumed? | Yes — client reads binder | **No** — caller reads only result_code | **MISSING (consumer)** |
| 6 | Server lookup method | `"VM"` | `"engine.v1.resolve"` | **DIFFERENT (wire)** |
| 7 | Server authority | `com.snake.helper.SystemCallProvider` (FQCN) | `<pkg>.engine.systemcall` | **DIFFERENT (name)** |
| 8 | Server request key | `"_S_|_server_name_"` | `"engine.v1.service_name"` | **DIFFERENT (key)** |
| 9 | Server reply key | `"_S_|_server_"` | `"engine.v1.service_binder"` | **DIFFERENT (key)** |
| 10 | Extra arg signature | `call(method, arg, extras)` with `arg` unused in both | same | **MATCH (shape)** |
| 11 | ClassLoader fix-up before unparcel | `extras.setClassLoader(provider.getClassLoader())` | `extras.classLoader = ClientConfig::class.java.classLoader` | **MATCH (technique)** |
| 12 | Version negotiation | **none observed** in provider `call` | `engine.contract.version` required (VERSION=2) | **EXTRA (Cortex addition)** |
| 13 | Slot validation | not evidenced in provider | `raw.slotId != providerSlotId` → reject | **EXTRA** |
| 14 | `ping` method | **absent** from prototype strings | `"engine.v1.ping"` on slot provider only | **EXTRA** |
| 15 | Unknown method | falls through to `super.call` | falls through to `super.call` | **MATCH** |
| 16 | Daemon Flutter channel | `com.snake.snake_engine` + `.inner` | not present | **MISSING** |
| 17 | Foreground notification channel | `"Snake Engine Service Channel"` | `Cortex.Daemon` start; channel name differs | **PARTIAL** |
| 18 | ActivityThread.attach patch | reflected `android.app.ActivityThread;->attach` | `ActivityThreadPatcher` replaces `mInstrumentation` field | **DIFFERENT (mechanism)** |
| 19 | Activity families | `Proxy`, `TransparentProxy`, `ProxyPending` (×P0–P3, ±`_L`) | `ProxyActivity$P0..P3` (+`_L`) only | **MISSING 2 families** |
| 20 | Slot count | 4 | 4 | **MATCH** |
| 21 | Guest launch | native `Native.a/b(Activity,String,int,long,boolean)` | Kotlin `startActivity` | **DIFFERENT (mechanism)** |
| 22 | Binder registry | `at0.b(name)/c(name)` singleton | `EngineRegistry.resolve(name)` | **MATCH (concept)**, differs in API |

---

## 4. Findings

### CF-1 (High) — Wire protocol is not the prototype protocol
Every method string and Bundle key differs (`_Engine_|_init_process_` / `_S_|_server_` vs `engine.v1.*`). A prototype client cannot talk to a Cortex server and vice-versa. This is **not** a brand change; it is a contract change. Under the approved rule "KEEP V2 / additive only", adopting prototype strings would be a **breaking change requiring a V3 ADR**.

**Evidence:** dex `const-string` dumps above; `EngineContract.kt:16,19,24,27,29`.

### CF-2 (High) — Client binder returned but never used
`ProxyBridge.kt:105–108` returns `KEY_CLIENT_BINDER`; `GuestLauncher.kt:190–193` reads only `result_code`. Prototype's client explicitly consumes `_Engine_|_client_`.

**Consequence:** the slot↔host reverse channel exists in Cortex as dead code; any prototype flow that relies on that binder (e.g. callbacks) has no Cortex counterpart in use.

### CF-3 (Medium) — Daemon does not host the Flutter engine channel
Prototype `DaemonService` runs a Flutter engine on `com.snake.snake_engine` (and `.inner`), with channel name/description recorded in code. Cortex `DaemonService` starts a foreground service but **no Flutter channel was observed** on device.

**Evidence:** dex `DaemonService.a()` const `"com.snake.snake_engine"`, `c()` notification channel; `FlutterJNI`/`flutter` logcat showed no daemon-side engine in our run.

### CF-4 (Medium) — Two activity families missing
`TransparentProxyActivity` and `ProxyPendingActivity` (each ×P0–P3) do not exist in Cortex. `ProxyPendingActivity` has `onCreate` (the only activity in the prototype with real lifecycle code) and is the natural BAL-compatible launch surface, which is directly relevant to **D-01**.

**Evidence:** dex class list + superclasses; `ProxyActivity` has only `<init>`/`onNewIntent`.

### CF-5 (Low/Info) — Instrumentation mechanism differs
Prototype reflects `ActivityThread.attach`; Cortex rewrites the `mInstrumentation` field. Both then drive guest activity creation; mechanism difference is allowed if behavior is proven equivalent (it is **not** proven yet — only one guest activity has been observed).

### CF-6 (Info) — Cortex extras are additive and unverified against prototype
`engine.contract.version`, slot-id validation, and `engine.v1.ping` have no prototype evidence. They are Cortex design decisions, not parity.

---

## 5. What "write to the prototype's calls" would actually require

Presented as scope options for the Architect. **Nothing implemented.**

| Option | Change | Cost / risk |
|---|---|---|
| **A. Keep V2, document divergence** | Record in ADR that Cortex wire names are brand-specific equivalents; no code change | zero risk; parity claim limited to *shape*, not strings |
| **B. Add compatibility layer** (recommended if parity is the goal) | Accept **both** method sets: `_Engine_|_init_process_`, `_S_|_server_` alongside `engine.v1.*`; return **both** reply keys | additive → V2-compatible; needs tests for dual accept |
| **C. Switch to prototype strings only** | Rename constants, authorities, keys | **breaking** → V3 ADR, all clients updated |
| **D. B + consume client binder** | Also read `KEY_CLIENT_BINDER` in `GuestLauncher.attach` and expose it | additive; requires deciding what the host does with it |
| **E. Add PendingIntent family** | Add `ProxyPendingActivity$P0..P3` and route background launches through it | additive manifest + code; directly addresses D-01c; must not bypass BAL |

Authority names are a special case: `proxy_content_provider_` is a **manifest authority**, so supporting both means declaring alias providers (a manifest change, still additive).

## 6. Remaining UNKNOWNs (must not be guessed)

| ID | Unknown | Blocks |
|---|---|---|
| U-1 | What the prototype does with `_Engine_|_client_` binder after receiving it | Option D scope |
| U-2 | Prototype's `ProxyPendingActivity.onCreate` body (which intent keys, which flags) | Option E scope, D-01c |
| U-3 | Whether prototype's `arg` (2nd) parameter of `call()` carries data | exact signature parity |
| U-4 | Which channel methods the daemon exposes on `com.snake.snake_engine` | CF-3 scope |
| U-5 | Whether prototype's client config Parcelable layout matches Cortex `ClientConfig` | cross-compatibility (Option B) |
| U-6 | Prototype's `_S_|_server_name_` value set (manager names?) | server registry parity |

## 7. Verification status of this report

| Item | Status |
|---|---|
| Prototype strings/methods | **VERIFIED** (dex instruction dump, reproduced twice) |
| Cortex call flow | **VERIFIED** (source, HEAD `ea41dc3`) |
| Device behavior for new items | **NOT RUN** |
| Implementation | **NONE** |
| Source/workflow diff after this report | empty |

---

**Bottom line:** Cortex reproduces the *shape* of the prototype call flow (ContentProvider bootstrap → binder handoff, classloader fix-up, 4 slots), but **not its wire contract**: method strings, authority names, Bundle keys, the client-binder consumer, daemon Flutter channels, and two activity families are missing or different. Adopting the prototype strings is a contract-breaking change and therefore an Architect decision (V2 additive compatibility layer vs V3).
