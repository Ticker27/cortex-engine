# Permission Matrix — Evidence-Based Scope

**Status:** Initial matrix — most runtime columns are NOT VERIFIED  
**Sources:** F3 manifest (184 declarations; 183 listed entries / 173 unique; direct parser 174), device `dumpsys package com.snake` (grants only), R1 Cortex logs (foreground service start)  
**Rule:** do not copy all 184 declarations. Implement a permission behavior only when there is evidence of manifest declaration + runtime request/check + API usage. Manifest declaration alone is not proof of use.

## 1. Matrix (capability-relevant subset)

| Permission | Manifest | Runtime request | Runtime check | API usage | Device grant (observed) | Status / action |
|---|---|---|---|---|---|---|
| `android.permission.WAKE_LOCK` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED — one DEX literal, no call path |
| `android.permission.INTERNET` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED — one DEX literal, no call path |
| `android.permission.POST_NOTIFICATIONS` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | granted | Grant is not usage; one DEX literal |
| `android.permission.FOREGROUND_SERVICE` | Yes | NOT VERIFIED | NOT VERIFIED | Cortex daemon starts foreground service (R1 log); prototype usage UNKNOWN | unknown | Prototype behavior UNVERIFIED; do not copy |
| `android.permission.FOREGROUND_SERVICE_DATA_SYNC` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.QUERY_ALL_PACKAGES` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; package enumeration must be proven |
| `android.permission.READ_LOGS` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; privileged, likely unavailable |
| `android.permission.INSTALL_PACKAGES` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; privileged, not normal grant |
| `android.permission.DELETE_PACKAGES` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; privileged |
| `android.permission.CLEAR_APP_USER_DATA` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; privileged |
| `android.permission.MANAGE_EXTERNAL_STORAGE` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; product decision |
| `android.permission.READ_PHONE_STATE` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED — one DEX literal, no call path |
| `android.permission.CALL_PHONE` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.SEND_SMS` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.READ_CALL_LOG` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | **not granted** | Not granted; usage UNVERIFIED |
| `android.permission.READ_CONTACTS` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.RECORD_AUDIO` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.CAMERA` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.ACCESS_FINE_LOCATION` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED |
| `android.permission.PACKAGE_USAGE_STATS` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; special access |
| `android.permission.BIND_APPWIDGET` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | unknown | UNVERIFIED; privileged |
| `android.permission.READ_CALENDAR` | Yes | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | **not granted** | Not granted; usage UNVERIFIED |

## 2. Evidence rules

1. `Manifest=Yes` comes from F3; the full declaration list has 184 heading count / 183 listed entries / 173 unique (parser variance recorded).
2. **Runtime request** means an actual permission request observed in a log/trace. None captured yet.
3. **Runtime check** means code calling `checkSelfPermission`/equivalent; not yet proven.
4. **API usage** means a verified call path that needs the permission; not yet proven.
5. **Device grant** is only the current dumpsys state; it is not proof of request or use.

## 3. Scope decision

- Do not copy the 184 declarations into Cortex.
- Maintain only permission behaviors that become evidence-backed (manifest + request/check + API usage) or are explicitly required by an approved product behavior.
- A permission matrix row cannot be marked `IMPLEMENTED` from manifest presence alone.
- Full per-permission inventory remains in the evidence register; this matrix is the capability-relevant working set.
