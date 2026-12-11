# Source Inventory & Coverage Expansion (v2)

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Evidence date:** 2026-12-10 21:46–22:35 +07:00  
**Supersedes:** `PROTOTYPE_SOURCE_INVENTORY.md` (v1) for coverage detail

## 1. Verified counts (independent re-check)

| Category | Count | Verification method |
|---|---|---|
| APK files | 1 | direct hash |
| ZIP entries | 997 | `zipfile` |
| DEX files | 1 (`classes.dex`, 3,881,048 B) | `zipfile` |
| Custom JNI native methods | **13** | own DEX parser, `ACC_NATIVE` |
| FlutterJNI native methods | 41 | F2 (declaration count) |
| Total native declarations | 54 | 13 + 41 = F2 header |
| RegisterNatives sites | 3 (n=1, 2, 10) | F4d |
| MethodCall closures | 3 | F8 |
| `.init_array` entries | 44 | F4/F7 |
| Android components | 51 | F3 family enumeration |
| Permission declarations | 184 (F3 heading) | F3; list lines 183 / unique 173; parser 174 |
| Bundle files | 17 | inner manifest |
| Linkage graph | 93 nodes / 136 links | LINKAGE |

## 2. Coverage by category

| Category | Items | Has per-item disposition? | Coverage |
|---|---|---|---|
| Android components | 51 | No — 19 family rows only | **PARTIAL** |
| Custom JNI | 13 | **Yes** — `NATIVE_JNI_DESCRIPTOR_VERIFICATION.md` (13 rows, descriptors verified) | **COMPLETE for declarations; UNKNOWN for semantics** |
| FlutterJNI | 41 | No | **NOT COMPLETE** |
| RegisterNatives sites | 3 | Counts + windows only | **PARTIAL** |
| MethodCall closures | 3 | Group row only | **NOT COMPLETE** |
| `.init_array` | 44 | Group row only | **NOT COMPLETE** |
| Permissions | 184 | 22 capability rows + 24 literal checks | **PARTIAL** |
| Firebase/GMS | 11 | Family rows | **PARTIAL** |
| Native libs / DEX / ZIP | 3+1+997 | Identity hashes | **COMPLETE (identity)** |

## 3. Newly verified facts (2026-12-10 evening)

1. **13 native declarations verified independently** from DEX, matching F2 exactly (11 `Native` + 2 `flagger`).
2. **Native method names are absent from `libengine.so` plaintext** (`pjowqpxe`, `aior`, `ilil`, `chl` = 0 occurrences). No static `JNINativeMethod` tables exist in any PT_LOAD segment.
3. **`RegisterNatives` is called indirectly** via `JNIEnv` offset `0x6b8`; tables are built on the stack at runtime.
4. **Only 4 permission literals occur in executable code**: `INTERNET`, `POST_NOTIFICATIONS`, `READ_PHONE_STATE`, `WAKE_LOCK`. ~20 reviewed permissions are manifest-only.
5. **11 RELATIVE relocations point into `.text`/`.mytext`**, none forming a JNI table.
6. **`libengine.so` has a stripped symbol table** (1 `STT_FUNC` visible), so function ownership must come from disassembly.

## 4. Call-point → module → test linkage (new rows)

| Call point | Prototype evidence | Cortex module | Test |
|---|---|---|---|
| JNI declaration set (13) | DEX parser + F2 | `engine:native` | NP-01…NP-13 |
| Native registration (3 sites) | F4d | `engine:native` | registration-count test |
| Permission request/check surface | DEX API strings | `engine:stub`, `host` | PT-16 revision |
| Manifest-only permissions | F3 + literal scan | TBD | product decision |

## 5. Remaining gaps (unchanged)

- Component-level dispositions for 51 items.
- FlutterJNI 41-method disposition.
- 44 `.init_array` disposition.
- MethodCall channel identity.
- Slot/storage/manager/daemon semantics.
- Permission→caller mapping.

## 6. Rule

The 42 mapping rows remain "rows created", not coverage proof. This document is the coverage baseline that must be reconciled at every phase gate. No call point may disappear without a discrepancy record.
