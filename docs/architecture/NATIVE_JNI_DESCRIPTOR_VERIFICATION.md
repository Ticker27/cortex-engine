# Native JNI Investigation — 13 Methods (Descriptor-Verified Update)

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Evidence date:** 2026-12-10 21:46–22:20 +07:00  
**Inputs:** `SE_2.2.6.apk` `f8476086…96d561`; `classes.dex` `e2b1fb58…af11`; `libengine.so` `f5d751e6…e3be`  
**Method:** own DEX parser (class_defs → class_data → native access flag 0x100), ELF section/relocation inspection, objdump disassembly.  
**Rule:** UNKNOWN stays UNKNOWN. A descriptor is not a semantic purpose.

## 1. Confirmed declarations (VERIFIED)

All 13 methods confirmed from DEX `class_data_item` with `ACC_NATIVE` (0x109) and descriptor strings:

| # | Class | Method | Descriptor | Status |
|---|---|---|---|---|
| 1 | `Lcom/snake/helper/Native;` | `ac` | `(Ljava/lang/Object;Ljava/lang/Object;)V` | VERIFIED declaration |
| 2 | `Lcom/snake/helper/Native;` | `aior` | `(Ljava/lang/String;Ljava/lang/String;)V` | VERIFIED declaration |
| 3 | `Lcom/snake/helper/Native;` | `awl` | `(Ljava/lang/String;)V` | VERIFIED declaration |
| 4 | `Lcom/snake/helper/Native;` | `chl` | `([B)Z` | VERIFIED declaration |
| 5 | `Lcom/snake/helper/Native;` | `djp` | `(I)[B` | VERIFIED declaration |
| 6 | `Lcom/snake/helper/Native;` | `eio` | `()V` | VERIFIED declaration |
| 7 | `Lcom/snake/helper/Native;` | `i` | `(I)V` | VERIFIED declaration |
| 8 | `Lcom/snake/helper/Native;` | `ic` | `(Landroid/content/Context;)V` | VERIFIED declaration |
| 9 | `Lcom/snake/helper/Native;` | `ilil` | `(I)Ljava/lang/String;` | VERIFIED declaration |
| 10 | `Lcom/snake/helper/Native;` | `pjowqpxe` | `(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V` | VERIFIED declaration |
| 11 | `Lcom/snake/helper/Native;` | `update` | `(Ljava/lang/Object;Ljava/lang/reflect/Method;)V` | VERIFIED declaration |
| 12 | `Lcom/snake/helper/flagger;` | `na` | `()V` | VERIFIED declaration |
| 13 | `Lcom/snake/helper/flagger;` | `nb` | `()V` | VERIFIED declaration |

This matches F2 exactly (11 + 2) and the DEX parser's independent result.

## 2. Registration evidence (PARTIAL / UNKNOWN)

| Finding | Evidence | Status |
|---|---|---|
| 3 `RegisterNatives` call sites | F4d windows at `0xb0140` (n=1), `0xb40a8` (n=2), `0xf3a08` (n=10) | VERIFIED count |
| Method-name strings inside `libengine.so` | `pjowqpxe`, `aior`, `ilil`, `chl` → **0 occurrences** | VERIFIED absence |
| `RegisterNatives` symbol name in binary | 0 occurrences (called via `JNIEnv` offset `0x6b8`) | VERIFIED indirect call |
| Static `JNINativeMethod` tables | no name/signature triplets found in any PT_LOAD segment | VERIFIED absence |
| Per-method fnPtr binding | only `update` → `.mytext 0x81eeb0` (probable) | **UNKNOWN for 12** |
| Registration table construction | runtime-built on stack (`add x2, sp, #0x38`; `str x8,[x23]`) | VERIFIED dynamic |

**Inference (not fact):** names/signatures are likely produced at runtime (decoded/obfuscated), which is why they are absent as plaintext. No evidence yet shows how.

## 3. `.text` function pointers

`RELATIVE` relocations pointing into `.text`/`.mytext`: 11 entries (4 in `.data.rel.ro`, 7 in `.data`). None of them forms a static JNINativeMethod table. `libengine.so` has a stripped `.symtab` (only 1 `STT_FUNC` visible), so function ownership must be recovered from F4d/Ghidra, not symbols.

## 4. Descriptor → likely purpose (INFERENCE ONLY, none promoted)

| Method | Descriptor shape suggests | Label |
|---|---|---|
| `ic(Context)` | one-time native init with Android context | INFERENCE |
| `eio()` | global teardown/flush | INFERENCE |
| `i(int)` / `ilil(int) → String` | switch-like getter pair | INFERENCE |
| `chl(byte[]) → boolean` / `djp(int) → byte[]` | payload verify/produce pair | INFERENCE |
| `update(Object, Method)` | reflective method hook/bind | PROBABLE (matches `.mytext` thunk) |
| `pjowqpxe(Object,Object,Object)` | 3-arg callback registration | INFERENCE |
| `ac(Object,Object)` | 2-arg callback/copy | INFERENCE |
| `aior(String,String)` / `awl(String)` | path/url/flag setters | INFERENCE |
| `flagger.na()/nb()` | boolean feature flags | INFERENCE |

No inference is used as an implementation requirement.

## 5. Functional parity test requirements (per method)

| Test ID | Method | Required evidence before Cortex parity claim |
|---|---|---|
| NP-01 | `ic` | call with Context; observe native state change |
| NP-02 | `eio` | call; observe teardown effect |
| NP-03 | `i` | input→observable effect matrix |
| NP-04 | `ilil` | input→string table mapping |
| NP-05 | `chl` | valid/invalid byte[] → boolean |
| NP-06 | `djp` | int → bytes, boundary cases |
| NP-07 | `update` | Object+Method binding behavior |
| NP-08 | `pjowqpxe` | 3-arg callback behavior |
| NP-09 | `ac` | 2-arg callback behavior |
| NP-10 | `aior` | two-string setter effect |
| NP-11 | `awl` | one-string setter effect |
| NP-12 | `na` | flag behavior |
| NP-13 | `nb` | flag behavior |

All tests require a controlled runtime harness; none can be satisfied by static inspection.

## 6. Remaining UNKNOWN

1. Which registration site binds which method (only counts verified).
2. The 12 fnPtr addresses.
3. How names/signatures are reconstructed at runtime.
4. Purpose and callers of `.mytext`.
5. Role of the 44 `.init_array` constructors.
6. Whether RWX-derived code participates in registration.

**None of these may be marked IMPLEMENTED; none of the 13 call points may be dropped.**
