# Native Parity Investigation — 13 JNI Methods and Dynamic Mechanisms

**Status:** Investigation register — **all semantics UNKNOWN unless stated**  
**Evidence:** F2, F4, F4b, F4c, F4d, F7; APK `f8476086…96d561`  
**Rule:** every JNI call point and its relationship to a native function must be verified. UNKNOWN is not promoted to IMPLEMENTED without a call edge, runtime trace, or repeatable behavioral test.

## 1. JNI declarations and registration attribution

| # | Java class | Method | Descriptor | RegisterNatives site | Attribution confidence | Native fnPtr recovered | Semantic status |
|---|---|---|---|---|---|---|---|
| 1 | `Lcom/snake/helper/Native;` | `ac` | `(Ljava/lang/Object;Ljava/lang/Object;)V` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 2 | `Lcom/snake/helper/Native;` | `aior` | `(Ljava/lang/String;Ljava/lang/String;)V` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 3 | `Lcom/snake/helper/Native;` | `awl` | `(Ljava/lang/String;)V` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 4 | `Lcom/snake/helper/Native;` | `chl` | `([B)Z` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 5 | `Lcom/snake/helper/Native;` | `djp` | `(I)[B` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 6 | `Lcom/snake/helper/Native;` | `eio` | `()V` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 7 | `Lcom/snake/helper/Native;` | `i` | `(I)V` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 8 | `Lcom/snake/helper/Native;` | `ic` | `(Landroid/content/Context;)V` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 9 | `Lcom/snake/helper/Native;` | `ilil` | `(I)Ljava/lang/String;` | not individually recovered | UNKNOWN | no | UNKNOWN |
| 10 | `Lcom/snake/helper/Native;` | `pjowqpxe` | `(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V` | `0xb0140` (n=1) by elimination | PROBABLE | no | UNKNOWN |
| 11 | `Lcom/snake/helper/Native;` | `update` | `(Ljava/lang/Object;Ljava/lang/reflect/Method;)V` | `0xf3a08` (n=10, FindClass) | STRONG | **probable `0x81eeb0`** (.mytext) | UNKNOWN; signature match only |
| 12 | `Lcom/snake/helper/flagger;` | `na` | `()V` | `0xb40a8` (n=2) by elimination | PROBABLE | no | UNKNOWN |
| 13 | `Lcom/snake/helper/flagger;` | `nb` | `()V` | `0xb40a8` (n=2) by elimination | PROBABLE | no | UNKNOWN |

**Current verified relationship count:** 1 probable fnPtr (`update` → `.mytext 0x81eeb0`) out of 13. All other declaration→function relationships are UNKNOWN. The three registration sites (n=1,2,10) total 13, matching declarations, but the individual table entries are assembled at runtime.

## 2. Dynamic mechanisms requiring investigation

| Mechanism | Evidence | Status | Required investigation | Parity test |
|---|---|---|---|---|
| `.mytext` (244 B, exec, non-toolchain) | F4b: `0x81eeac–0x81efa0`; stub calls JNIEnv+0x38, forwards to `0xb01c4` | UNKNOWN | Recover purpose and callers; correlate with `update(Object, Method)` | Behavior equivalence for reflected-method path; no RWX needed |
| `JNI_OnLoad` RWX mmap | F4c: 2 raw `svc #0` mmap PROT=7 at `0xf4018`, `0xf411c`; F7: 10 mmap PROT=7 | UNKNOWN | Recover generated code and registration trampoline | JNI registration count/behavior parity; W^X alternative if secure |
| Synthesized AArch64 branch opcodes | F4c: `0x14000000` materialized at `0xf4040`, `0xf4090`; F7: 10 stores | UNKNOWN | Identify targets and why dynamic branches are used | Same registration/behavior with static or safer trampoline |
| 44 `.init_array` constructors | F4/F7: 44 pointers from RELA; Ghidra 0/44 decompiled | UNKNOWN | Recover constructor behavior or prove irrelevance | Startup state parity or documented exclusion |
| 3 RegisterNatives sites | F4/F4d | PARTIAL (counts verified; class attribution partly probable) | Recover all JNI table entries and fnPtrs | All 13 methods registered and callable |
| `System.loadLibrary("engine")` | F2: byte payload `engine` | VERIFIED mechanism | Map to Cortex library identity (allowed change) | Load + JNI init parity |

## 3. Rules for internal mechanism changes

An internal implementation may differ (e.g. no RWX, no `.mytext`, explicit registration) only if:

1. A parity test proves equivalent observable behavior: same JNI methods callable, same input/output/return/error semantics, same registration count, same lifecycle ordering.
2. The change improves security (e.g. W^X, no runtime code generation) and the improvement is documented.
3. The prototype mechanism's purpose is either recovered or explicitly marked UNKNOWN with residual risk accepted by the Architect.
4. The change is recorded in `PROTOTYPE_TO_CORTEX_CALL_MAPPING.md` as behavior parity, not mechanism identity.

## 4. Current conclusion

- 13 declarations verified; 3 registration sites verified by count; **12 individual function mappings remain UNKNOWN**.
- No Cortex implementation may claim native parity until the per-method mapping and parity tests exist.
- This is Phase 4/9 investigation; no code changes in Phase 1A.
