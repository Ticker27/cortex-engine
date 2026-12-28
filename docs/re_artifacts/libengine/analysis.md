# วิเคราะห์ libengine.so (native engine / protector)

## 1. ข้อมูลไฟล์และ ELF

| รายการ | ค่า |
|---|---|
| ไฟล์ต้นฉบับ | `/data/user/0/ai.antigem/files/home/.antigem/uploads/cd7e9371ce4b4d39/libengine.so` |
| ขนาด | 8,544,568 ไบต์ |
| SHA-256 | `f5d751e6bde8f0595eda9836338e845b029a41d2362743a2a4619ba99f41e3be` |
| ELF | AArch64, `ET_DYN`, stripped, Android API note = 28 |
| หลักฐานใน APK เต็ม | `lib/arm64-v8a/libengine.so` ใน `Snake Engine_2.2.6.apk` **byte-identical** กับไฟล์แนบนี้ (SHA-256 เดียวกัน); APK ยังมี `libflutter.so` และ `resources.arsc`/assets ครบ — ดู `REPORT.md` §4.5 |
| Build ID | `1012c2caf5541be356d42b83494cc9bfe6bb1837` |
| Toolchain note | `.note.android.ident`: `r25b`, build `8937393` (NDK r25b) |
| `.comment` | `Android (8490178, based on r450784d) clang version 14.0.6 ...` |
| NEEDED | `libm.so`, `libdl.so`, `libc.so` (SONAME `libengine.so`, BIND_NOW) |
| โหลด segment | 3 LOAD: `R E` `0x0..0x81f830` (filesz=memsz=`0x81f830`); `RW` `0x820830..0x826848` (filesz=memsz=`0x6018`); `RW` `0x827848..0x83abb8` (filesz=`0x70`, memsz=`0x13370`; `.bss` จบที่ `0x83abb8`) |

### Sections สำคัญ

| Section | Address | Size | หมายเหตุ |
|---|---|---|---|
| `.rodata` | `0x10a50` | `0x32d64` | ค่าคงที่/ตารางเข้ารหัส, string pool (xcrash/libunwind) |
| `.text` | `0x52150` | `0x7ccd5c` | จบที่ `0x81eeac` |
| `.mytext` | `0x81eeac` | `0xf4` | |
| `.plt` | `0x81efa0` | `0x890` | |
| `.data.rel.ro` | `0x820830` | `0x5438` | relocations เติมตอนโหลด |
| `.init_array` | `0x825c78` | `0x160` | 44 pointers (file offset `0x824c78`) |
| `.got` / `.got.plt` | `0x825f88` / `0x8263f8` | `0x470` / `0x450` | |
| `.data` | `0x827848` | `0x70` | |
| `.bss` | `0x828000` | `0x12bb8` | NOBITS, จบ `0x83abb8` |

### สัญลักษณ์ที่ export (`.dynsym`)

- defined FUNC เพียงตัวเดียว: `JNI_OnLoad` ที่ `0xf3fa0` ขนาด 12,388 ไบต์ (`0xf3fa0..0xf7004`) — ตรวจจาก `readelf -Ws`
- สัญลักษณ์ exported อื่นเป็น weak C++ stringstream/iostream vtables/types ของ libc++ (`_ZTVNSt6__ndk1...`, `_ZTCNSt6__ndk1...`, `_ZTTNSt6__ndk1...`)
- imports ที่ไม่ซ้ำ 137 รายการ (`imports.txt`): รวม `xcrash` (`_ZN16xcrash_oneheader6detail5pipe2EPii`), `android_set_abort_message`, `dl_iterate_phdr`, `dladdr`, `dlsym`, `process_vm_readv`, `prctl`, `getauxval`, `__system_property_get`, `sigaction`, `sigaltstack`, `mmap/mprotect/munmap`, `mmap`, `pthread_*`, `getaddrinfo/freeaddrinfo`, `syslog/openlog/closelog`, C++ runtime (stringstream/locale)
- ไม่พบ string เชิงธุรกิจ/URL/ชื่อ JNI method ที่อ่านได้ใน `.rodata` (สตริงที่อ่านได้เป็นของ xcrash/libunwind/NDK runtime; ส่วนใหญ่ของไฟล์เป็นข้อมูลที่ดูเหมือนถูกเข้ารหัส/ไม่ใช่ ASCII)

## 2. `.init_array` (44 entries)

ตำแหน่ง pointer: `0x825c78 + 8*i` (file offset `0x824c78 + 8*i`); relocation เป็น `R_AARCH64_RELATIVE` ทำให้ค่าในไฟล์เป็นศูนย์ (ดู `relocations.txt`)

| กลุ่ม | จำนวน | ตำแหน่งเป้าหมาย |
|---|---|---|
| Template constructors | 36 | `0x11ab10`, `0x147dec`, `0x1750d8`, `0x1a23c4`, `0x1cf6b0`, `0x1fc99c`, `0x229c88`, `0x256f74`, `0x284260`, `0x2b154c`, `0x2de838`, `0x30bb24`, `0x338e10`, `0x3660ec`, `0x3933b8`, `0x3c06a4`, `0x3ed990`, `0x41ac7c`, `0x447f68`, `0x475254`, `0x4a2540`, `0x4cf82c`, `0x4fcb18`, `0x529e04`, `0x5570f0`, `0x5843dc`, `0x5b16c8`, `0x5de9b4`, `0x60bca0`, `0x638f8c`, `0x666278`, `0x693564`, `0x6c0850`, `0x6edb3c`, `0x71ae28`, `0x748114` |
| Initializer หลัก | 1 | `0xf8098` (อยู่ลำดับที่ 19 ในตาราง) |
| Others | 7 | `0x794ac`, `0x8e270`, `0x8f4f0`, `0x8f554`, `0x8f5b4`, `0x7e2590`, `0x81ae24` |

- กลุ่ม template: ช่องว่างระหว่างเป้าหมาย 34 ช่อง (36 เป้าหมาย; ไม่นับช่องที่แทรก `0xf8098`): `0x2d2ec` 31 ช่อง, `0x2d2dc` 2 ช่อง, `0x2d2cc` 1 ช่อง (ตรวจด้วยสคริปต์จาก `init_array_targets.txt`); ตรวจ 3 ตัวแรก/ตัวท้ายพบ prologue เหมือนกัน (`str d8,[sp,#-0x70]!; stp x29,x30,...`) และมี `ret` เดียวใกล้ท้ายฟังก์ชัน (ตำแหน่งคำสั่ง `ret`): `0x147dd4` (target `0x11ab10`), `0x1750c0` (target `0x147dec`), `0x7480fc` (target `0x71ae28`), `0x7753e4` (target `0x748114`)
- ตัวอย่างสถิติของ `0x11ab10..0x147dec` (185,052 ไบต์, 46,263 คำสั่งแบบ linear disassembly): `svc` 621, `blr` 338, call sites: `sysconf@plt` 300, helper `0x81ad58` 171, `rand@plt` 150, `malloc@plt` 14, `strlen@plt` 15, `memchr@plt` 10, `memcmp@plt` 10
- ตัว `0xf8098..0x11aacc` (141,944 ไบต์, 35,486 คำสั่ง; `ret` เดียวที่ `0x11aacc`): เรียก `0xf7004` ก่อนสร้าง RWX (`bl #0xf7004` ที่ `0xf80d4`), เรียก `sysconf@plt` 172 call sites, helper `0x81ad58` 159, `0x800314` 95, `rand@plt` 86, `malloc@plt` 51, `strlen` 33, `memcmp` 30, `memchr` 30, `0x800a60` 23; หลังเรียก `0xf7004` มี `mmap` แบบ raw syscall (`mov w8,#0xde; svc #0`) ขนาด 12 ไบต์ prot=7 flags=0x22 (`0xf80e8..0xf8104`) และ loop สร้าง RWX pages แบบเดียวกับ `JNI_OnLoad` (jump table ที่ `0x12694`)
- `0xf7004` (4,244 ไบต์, 1,061 คำสั่ง, 3 `ret`): ถูกเรียกจาก `0xf80d4` เท่านั้น (ตรวจการเรียก `bl #0xf7004` ทั่ว `.text` พบ 1 จุด) — helper ที่ทำงานร่วมกับ `0xf8098`

## 3. `JNI_OnLoad` (`0xf3fa0..0xf7004`, 12,388 ไบต์, 3,097 คำสั่ง)

### 3.1 ภาพรวม

- prologue: `sub sp,sp,#0xb0; stp x29,x30,[sp,#0x50]; ...; stp x1,x8,[sp]` (`0xf3fa0..0xf3fc8`) — เก็บ argument `x1` (reserved) ไว้ที่ `[sp]`
- `sysconf(39)` (`mov w0,#0x27; bl #0x81f110`) พบ 20 call sites ทั้งหมดส่ง 39; `_SC_PAGESIZE` ของ bionic = `0x27` (`bits/sysconf.h:116`)
- `svc #0` 40 จุด: 20 จุดมี `x8=0xde` (222 = `mmap`), 20 จุดมี `x8=0x35` (53 = `fchmodat`) — ตรวจเลข syscall กับ syscall table ของ arm64 (`asm-generic/unistd.h`)
- `blr` 20 จุด เป็น `blr x8` ทั้งหมด
- `bl` ไปยัง: `sysconf@plt` 20, `rand@plt` 10, `0x81ad58` 10, `strlen@plt` 4, `__stack_chk_fail@plt` 1 (ตัวเลขเป็นจำนวน call site ในโค้ด ไม่ใช่จำนวนครั้งที่รันจริง เพราะ loop เรียก `rand@plt` ทุกคำสั่งที่สร้าง)
- `ret` มีจุดเดียวที่ `0xf6ffc`; `mov w0, #-3` อยู่ที่ `0xf6fe0` (ก่อน epilogue `0xf6fe4..0xf6ff8`) → ค่าที่ส่งกลับตามเส้นทาง linear คือ `-3` (JNI_ERR)

### 3.2 ลำดับเหตุการณ์สำคัญ (หลักฐานจากคำสั่ง)

1. **สร้าง RWX page ชุดแรก (7 pages)** — `0xf3ffc..0xf40b8`:
   - `mmap(NULL, page_size, PROT_READ|PROT_WRITE|PROT_EXEC(7), MAP_PRIVATE|MAP_ANONYMOUS(0x22), -1, 0)` ผ่าน `svc #0` (`mov w8,#0xde` ที่ `0xf4014`)
   - ทำซ้ำ 7 ครั้ง (`cmp x22,#7; b.ne`), เก็บ pointer แต่ละหน้าไว้ที่ stack `[sp,#0x10+8*i]` (สูงสุด 7 หน้า)
   - แต่ละหน้าจะถูกเติมคำสั่ง 32-bit จำนวน `page_size/4` คำ (1024 คำสำหรับหน้า 4 KiB) จาก `rand@plt` โดยเลือก 1 ใน 4 กรณีผ่าน jump table ที่ `0x125d4`:
     - index 0: `(rand & 0x3ffffff) | 0x14000000` → คำสั่ง `B <imm26>`
     - index 1: `(rand & 0xffff) | 0xd4200000` → `BRK #imm16`
     - index 2: `(rand & 0xffff) | 0xd45e0000` → `HLT #0xf000` (capstone: `hlt #0xf000`)
     - index 3: `0xffffffff`
   - หน้าแรกไม่ถูก patch; หน้า 2..7 ถูก patch คำสุดท้ายของหน้าก่อนหน้าเป็น `B` ไปยังต้นหน้าถัดไป (`bfxil w10, w9, #2, #26` บน `0x14000000` ที่ `0xf409c`)
   - เรียก `0x81ad58` (helper flush icache: `dc cvau`/`ic ivau`/`dsb ish`/`isb` — ดู `JNI_OnLoad_disasm.txt`) 10 call sites
   - เรียกหน้าที่สร้างด้วย `blr x8` (`0xf40e0` เป็นจุดแรก; `x8` โหลดจาก `[sp,#0x10]`)
2. **สร้างตารางค่าคงที่ 0x550 ไบต์ใน RWX page** — `0xf40e4` เป็นต้นไป:
   - เรียก `sysconf(39)` อีกครั้ง, `mmap` อีกครั้ง (`0xf4100..0xf411c`), สร้างตารางขนาด `0x550` ไบต์ (loop `cmp x9,#0x550`) จาก seed/ค่าคงที่ (`x19=0xa40501a403480122`, `x20=0x520280d201a40091`, `x11=0xa9`, `x12=2`) ด้วย `str` ต่อเนื่อง (`0xf4130..0xf4174`)
   - หลัง `0xf4178` เขียนค่าคงที่ qword เพิ่มเติมลง offset `0x550..0x5e8+` ของ RWX page นั้น โดยผสมค่าจาก `.bss` (`adrp #0x828000` + offset `0x48,0x50,0x58,...`) ด้วย `lsl/orr/and`
   - แล้วเรียก `blr x8` ผ่าน pointer ที่จัดเตรียม (`mov x6,x8; blr x8`) — พบรูปแบบ `blr x8` สลับกับการสร้าง page/ตารางรวม 10 ชุด (20 `blr` ทั้งหมด)
3. **การตรวจสตริงผ่าน argument `reserved` (x1)** — `0xf4460..0xf47xx`:
   - `ldr x19,[sp]` (ค่า x1), `cbz x19,#0xf5984`; ถ้า x1 เป็น NULL (ค่าปกติของ `JNI_OnLoad(vm, NULL)` บน Android) จะข้ามไปที่ `0xf5984`
   - ถ้าไม่เป็น NULL: เรียก `strlen(x19)` และเทียบกับความยาว 11, 10, 4 ตามลำดับ โดยเทียบ byte กับค่าที่ถอดจากตารางใน `.rodata` ที่ `0x2e890` (`adrp x1,#0x2e000; add x1,x1,#0x890`) ด้วยการ XOR/คูณ/หาร (magic `0x2492492492492492`) — ดูตัวอย่าง loop `0xf44b8..0xf45b0`
   - ต่อจากนั้นเทียบไบต์ตรง ๆ กับ `"load"` (`0xf4718..0xf4744`: `0x6c,0x6f,0x61,0x64`) และขึ้นต้นด้วย `"(i"` (`0xf4758..0xf4770`: `0x28,0x69`) — ไม่ได้ถอดความหมายของสตริงยาว 11/10 ตัวแรก (ต้อง emulate/additive transform ของตาราง)
4. **`svc` x8=53 (`fchmodat`) 20 จุด**: รูปแบบ `mov x8,#0x35; svc #0` (เช่น `0xf4424..0xf4428`, `0xf4454..0xf4458`, `0xf5958..0xf595c`, `0xf6f9c..0xf6fa0`) โดย `x0` ถูกโหลดจากค่าใน stack (`ldr x0,[x8]`) — operands ดูไม่สอดคล้องกับ `fchmodat(dirfd, path, mode, flags)` ปกติ; ยังไม่ยืนยันเจตนา (อาจเป็น opaque/dead code หรือ anti-emulation) — ความเชื่อมั่น ต่ำ
5. **ตอนจบ**: `mov w0,#-3` (`0xf6fe0`) → epilogue → `ret` (`0xf6ffc`) เป็น `ret` เดียวในฟังก์ชัน

### 3.3 ข้อสังเกตสำคัญ

- `JNI_OnLoad` มีลักษณะของ **native obfuscation/protector**: สร้างโค้ดใน anonymous RWX memory, เติมคำสั่งสุ่ม, patch branch, flush icache, เรียกโค้ดที่สร้าง, สร้างตารางค่าคงที่ใน RWX, ใช้ raw syscall และตาราง XOR สำหรับเทียบสตริง — ความเชื่อมั่น สูงสำหรับพฤติกรรมที่สังเกตจากคำสั่ง
- **ข้อขัดแย้งที่ยังไม่ยุติ**: ตามเส้นทาง linear `JNI_OnLoad` จบด้วย `return -3` (JNI_ERR) แต่ `com.snake.App.<clinit>` เรียก `System.loadLibrary("engine")` โดยไม่มี try/catch; หาก `JNI_OnLoad` คืน -3 จริง การโหลดคลาส `App` จะล้มเหลว — การเรียกโค้ดใน RWX pages (BLR/B/BRK/HLT) อาจทำให้ runtime path ไม่ใช่เส้นทาง linear นี้ หรืออาจมีผลข้างเคียงจาก `.init_array` (เช่น `0xf8098`) ก่อน `JNI_OnLoad`; **ไม่สามารถสรุปได้จาก static analysis อย่างเดียว** ต้องทดสอบบนอุปกรณ์
- ไม่พบการอ้าง `JNIEnv` function table offset มาตรฐาน (เช่น `RegisterNatives` ที่ offset `0x6b8` หรือ `FindClass` `0x30`) อย่างชัดเจนใน `JNI_OnLoad`; การ maps native method ของ `com.snake.helper.Native` กับ implementation จึงยังไม่ถูกพิสูจน์

## 4. ตารางหลักฐานไบนารี (Binary facts)

| Address | Section | Instruction(s) | Semantics | Confidence |
|---|---|---|---|---|
| `0xf3fa0` | `.text` | `sub sp,sp,#0xb0; stp x29,x30,...` | prologue ของ `JNI_OnLoad` (dynsym size 0x3064) | สูง |
| `0xf3fc4..0xf3fd8` | `.text` | `mov w0,#0x27` (`0xf3fc4`) … `bl #0x81f110` (`0xf3fd8`) | เรียก `sysconf(39)` = `_SC_PAGESIZE` | สูง |
| `0xf4014` | `.text` | `mov w8,#0xde; svc #0` | raw syscall 222 = `mmap` (len=page, prot=7, flags=0x22, fd=-1) | สูง |
| `0xf4048..0xf4054` | `.text` | `adr x10,#0xf4048; ldrsw x11,[x26,x9,lsl#2]; add x10,x10,x11; br x10` | jump table 4 ทางที่ `0x125d4` (เลือกคำสั่งสุ่ม) | สูง |
| `0xf4058..0xf4074` | `.text` | `mov w19,#0xffff; mov w28,#-0x2be00000; bl rand; and; orr; str w8,[x21,x27,lsl#2]` | สร้างคำ `BRK` (0xd4200000\|rand16); กรณีอื่นสร้าง `B`/`HLT`/`0xffffffff` | สูง |
| `0xf4088..0xf40a0` | `.text` | `bfxil w10,w9,#2,#0x1a; str w10,[x8]` | patch คำสุดท้ายของ page ก่อนหน้าเป็น `B` ไปหน้าใหม่ (จาก `0x14000000`) | สูง |
| `0xf40ac` | `.text` | `bl #0x81ad58` | เรียก helper flush cache (ดู `JNI_OnLoad_disasm.txt`) | กลาง-สูง |
| `0xf40e0` | `.text` | `blr x8` (โหลด pointer จาก `[sp,#0x10]` ที่ `0xf40c4`) | เรียกโค้ดที่สร้างใน RWX page ขึ้นต้น | สูง |
| `0xf40bc..0xf40dc` | `.text` | `mov x19/x20` + `movk` ต่อเนื่อง | สร้าง seed/ค่าคงที่สำหรับตาราง 0x550 ไบต์ | สูง |
| `0xf4120..0xf4174` | `.text` | `svc #0` (0xde) แล้ว loop `cmhi/str` เทียบ `x9` กับ `0x550` | สร้างตาราง 0x550 ไบต์ใน RWX page (seed + increments) | สูง |
| `0xf4178..0xf43f4` | `.text` | `ldr xN,[x8,#off]` (adrp `0x828000`), `lsl/orr/and`, `str xN,[x8,#0x550..]`, `blr x8` | เขียนค่าที่ผสมจาก `.bss` ลง RWX table และเรียกใช้ | กลาง-สูง |
| `0xf447c` | `.text` | `adrp x1,#0x2e000; add x1,x1,#0x890` | ชี้ตารางเทียบสตริงที่ `.rodata 0x2e890` | สูง |
| `0xf446c` | `.text` | `bl #0x81f0e0; cmp x0,#0xb` | `strlen(reserved)` เทียบ 11 (ต่อด้วย 10, 4) ในเส้นทาง reserved != NULL | สูง |
| `0xf4718..0xf4744` | `.text` | `ldrb w8,[x19,#n]; cmp w8,#0x6c/#0x6f/#0x61/#0x64` | เทียบ byte ตรงกับ `"load"` | สูง |
| `0xf4454..0xf4458` (และอีก 19 จุด) | `.text` | `mov x8,#0x35; svc #0` | raw syscall 53 = `fchmodat` (operands ดูผิดปกติ) | ต่ำ (เจตนา) |
| `0xf6fe0..0xf6ffc` | `.text` | `mov w0,#-3` (`0xf6fe0`), epilogue, `ret` (`0xf6ffc`) | ค่าที่คืนตามเส้นทาง linear = `JNI_ERR(-3)`; เป็น `ret` เดียวใน `JNI_OnLoad` | สูง |
| `0xf7004` | `.text` | ฟังก์ชัน helper 4,244 ไบต์, 3 `ret` | ถูกเรียกเฉพาะจาก `0xf80d4` (initializer `0xf8098`) | สูง |
| `0xf80d4` | `.text` | `bl #0xf7004` | initializer `0xf8098` เรียก helper ก่อนสร้าง RWX (12-byte mmap ที่ `0xf80e8..0xf8104`) | สูง |
| `0x825c78+8*43` | `.init_array` | pointer `0x81ae24` | entry สุดท้ายของ init_array (44 entries, 0x160 ไบต์) | สูง |
| `0x11ab10..0x748114` | `.text` | 36 target prologues `str d8,[sp,#-0x70]!; ...` | template constructors ใน `.init_array` ขนาด ~`0x2d2ec` ต่อตัว | สูง |

## 5. ข้อจำกัดและสิ่งที่ยังไม่ยืนยัน

- ยังไม่สามารถ **devirtualize/deobfuscate** โค้ด 8 MB หรือถอดสตริงที่เข้ารหัสได้จาก static analysis ในเวลานี้
- ไม่สามารถยืนยัน mapping ระหว่าง `com.snake.helper.Native.*` (13 เมธอด) กับ native implementation หรือค่า `Native.ilil(int)` ทั้ง 6 ค่า
- ไม่ได้รัน `libengine.so` บนอุปกรณ์ (ไม่ทราบค่า runtime ของ `.init_array`, RWX pages, signal/exception ที่อาจเกิดจาก `BRK`/`HLT`, และผลของ `JNI_OnLoad` ที่คืน -3)
- ควรตรวจ dynamic (Frida/strace/emulator ที่มี libengine.so + DEX ครบ) เป็นขั้นถัดไป หากต้องการพิสูจน์ behavior จริง
