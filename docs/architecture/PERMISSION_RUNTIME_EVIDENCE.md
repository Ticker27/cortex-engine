# Permission Runtime Evidence — Dex/Literal Analysis

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Evidence date:** 2026-12-10 21:46–22:25 +07:00  
**Inputs:** `classes.dex` `e2b1fb58…af11`; `libapp.so` `2d3577fb…`; `libflutter.so` `0baa710d…`; F3 manifest  
**Method:** byte-level literal search across DEX and both native libraries; F3 manifest review; device `dumpsys` grant state.

## 1. Status vocabulary (Architect-required)

| Status | Meaning |
|---|---|
| MANIFEST DECLARED | present in F3 manifest |
| RUNTIME REQUEST VERIFIED | an actual permission request observed |
| RUNTIME CHECK VERIFIED | a `checkSelfPermission`-style call bound to that permission observed |
| API USAGE VERIFIED | a verified call path requires the permission |
| DEVICE GRANT VERIFIED | current dumpsys grant state (not usage proof) |
| UNKNOWN | insufficient evidence |

## 2. Results

### 2.1 Permission-API surface in DEX

| API string | DEX occurrences |
|---|---|
| `checkSelfPermission` | 1 |
| `requestPermissions` | 1 |
| `onRequestPermissionsResult` | 4 |
| `checkPermission` | 2 |
| `requestPermission` | 2 |
| `enforcePermission` | 0 |
| `ContextCompat` | 0 |
| `ActivityCompat` | 0 |

**Inference:** a runtime permission request/check mechanism exists in the app's Java layer, but binding to a specific permission is not established by the string count alone.

### 2.2 Permission literals in DEX

**Note on `WAKE_LOCK`:** earlier drafts listed `WAKE_LOCK` in both the "found" list and the "0 hits" list. The byte scan result is **1 occurrence** in `classes.dex` (`1`), 0 in `libapp.so`, 0 in `libflutter.so`. It belongs only in the found list. This document is corrected; the conflicting sentence is removed.

| Permission | DEX literal | libapp | libflutter | Manifest (F3) |
|---|---|---|---|---|
| INTERNET | 1 | – | – | declared |
| POST_NOTIFICATIONS | 1 | 0 | 0 | declared |
| READ_PHONE_STATE | 1 | 0 | 0 | declared |
| WAKE_LOCK | 1 | 0 | 0 | declared |
| CAMERA | 0 | 0 | 0 | declared |
| RECORD_AUDIO | 0 | 0 | 0 | declared |
| ACCESS_FINE_LOCATION | 0 | 0 | 0 | declared |
| READ_CONTACTS | 0 | 0 | 0 | declared |
| SEND_SMS | 0 | 0 | 0 | declared |
| CALL_PHONE | 0 | 0 | 0 | declared |
| READ_CALENDAR | 0 | 0 | 0 | declared |
| READ_CALL_LOG | 0 | 0 | 0 | declared |
| QUERY_ALL_PACKAGES | 0 | 0 | 0 | declared |
| MANAGE_EXTERNAL_STORAGE | 0 | 0 | 0 | declared |
| READ_LOGS | 0 | 0 | 0 | declared |
| INSTALL_PACKAGES | 0 | 0 | 0 | declared |
| DELETE_PACKAGES | 0 | 0 | 0 | declared |
| CLEAR_APP_USER_DATA | 0 | 0 | 0 | declared |
| PACKAGE_USAGE_STATS | 0 | 0 | 0 | declared |
| BIND_APPWIDGET | 0 | 0 | 0 | declared |
| FOREGROUND_SERVICE | 0 | 0 | 0 | declared |
| SYSTEM_ALERT_WINDOW | 0 | 0 | 0 | declared |
| REQUEST_INSTALL_PACKAGES | 0 | 0 | 0 | declared |
| RECEIVE_BOOT_COMPLETED | 0 | 0 | 0 | declared |

Only **4** permission literals appear in executable code: `INTERNET`, `POST_NOTIFICATIONS`, `READ_PHONE_STATE`, `WAKE_LOCK`.

**Critical limitation — a literal is not evidence of use.** A permission string constant can appear for logging, error text, a manifest dump, or an SDK check that is never executed for that permission. None of these four literals establishes:

- RUNTIME REQUEST VERIFIED
- RUNTIME CHECK VERIFIED
- API USAGE VERIFIED

Each of the four must be traced to an enclosing method and call path before any status above `MANIFEST DECLARED` is assigned. All four are currently `MANIFEST DECLARED`.

**This means:** at least 20 of the reviewed permissions are declared **only in the manifest**; no runtime request/check/API usage evidence was found for them in DEX or the two native libraries.

### 2.3 Method named `update` (not a permission)

`Lcom/snake/helper/FileProvider;`, `ProxyContentProvider`, `SystemCallProvider` each declare `update(Uri, ContentValues, String, String[])` — standard `ContentProvider.update`, unrelated to `Native.update`. Recorded to avoid mis-attribution.

## 3. Capability matrix (updated)

| Permission | Manifest | Request | Check | API usage | Device grant | Status |
|---|---|---|---|---|---|---|
| INTERNET | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST DECLARED (literal present, not usage proof) |
| POST_NOTIFICATIONS | Yes | UNKNOWN | UNKNOWN | UNKNOWN | granted | MANIFEST + DEVICE GRANT (neither is usage proof) |
| READ_PHONE_STATE | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST DECLARED (literal present, not usage proof) |
| WAKE_LOCK | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST DECLARED (literal present, not usage proof) |
| QUERY_ALL_PACKAGES | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY |
| READ_LOGS | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY (privileged) |
| INSTALL_PACKAGES | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY (privileged) |
| DELETE_PACKAGES | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY (privileged) |
| CLEAR_APP_USER_DATA | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY (privileged) |
| MANAGE_EXTERNAL_STORAGE | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY |
| CAMERA / RECORD_AUDIO / LOCATION / CONTACTS / SMS / CALL / CALENDAR / CALL_LOG | Yes | UNKNOWN | UNKNOWN | UNKNOWN | partial | MANIFEST ONLY |
| FOREGROUND_SERVICE (+subtypes) | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST DECLARED |
| PACKAGE_USAGE_STATS / BIND_APPWIDGET / SYSTEM_ALERT_WINDOW / REQUEST_INSTALL_PACKAGES | Yes | UNKNOWN | UNKNOWN | UNKNOWN | unknown | MANIFEST ONLY |

Device grant observed earlier: `POST_NOTIFICATIONS=granted`; `READ_CALENDAR`/`READ_CALL_LOG` not granted. **Grant is not usage proof.**

## 4. Interpretation limits

1. A literal absent from DEX does not prove the permission is unused — it could be referenced indirectly, generated, or used by a bundled SDK's runtime behavior.
2. A literal present does not prove a request or check exists; it may be a log string.
3. The manifest includes SDK-merged declarations; origin attribution requires the SDK manifests/source, not available here.

## 5. Required next evidence

1. Cross-reference the single `checkSelfPermission` and `requestPermissions` call sites to their enclosing methods and constant operands.
2. Recover permission→caller mapping from the DEX code, not string presence.
3. Determine SDK-merged permission origin (AGP manifest merger report not available).
4. Device test with permission revoked/denied to observe actual behavior.

## 6. Conclusion

**RUNTIME EVIDENCE INCOMPLETE.** Only manifest declarations are established for most permissions; runtime request/check/API usage is UNKNOWN. No permission may be implemented in Cortex on manifest evidence alone, and no prototype permission behavior may be removed without evidence.
