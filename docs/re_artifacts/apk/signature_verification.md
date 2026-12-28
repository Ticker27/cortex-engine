# APK signing — หลักฐานการตรวจสอบ (static, APK เต็ม)

- APK: `Snake Engine_2.2.6.apk` — 31,456,198 B, SHA-256 `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561`
- หลักฐานเครื่อง: `apk/apk_signature_evidence.json` (v2 + v1), `apk/apk_v2_cert.der` (893 B), `apk/apk_v2_signed_data.bin` (957 B), `apk/apk_v2_signature.bin` (256 B), `apk/jarsigner_verify.txt`, `apk/CERT.RSA` (1,374 B), `apk/manifest_entries_head.txt`
- ข้อสรุป: **v2 signature ผ่านการตรวจ cryptographic แบบครบ (content digest + RSA PKCS#1 v1.5 SHA-256 + public key ตรงกับ certificate)**; **v1 ผ่าน `jarsigner` ใน JarFile mode (`jar verified.`)** แต่มี warnings ตามรายการด้านล่าง; **ไม่มี v3/v3.1**

## 1. APK Signing Block

- EOCD: offset `31,456,176` (22 B); central directory: offset `31,388,301`, size `67,875`
- magic `APK Sig Block 42` ที่ offset `31,388,285`; block start `31,376,013`, block end `31,388,301`, size field `12,280` (block size รวม = `12,280 + 8` = `12,288` B)
- ID-value pairs ใน signing block:

| ID | value length | การระบุ |
|---|---:|---|
| `0x7109871a` | 1,539 | APK Signature Scheme v2 block |
| `0x504b4453` | 6,876 | **ยังไม่ทราบชื่อ/วัตถุประสงค์** (byte ลำดับแรกอ่านได้เป็น ASCII `SDKP`; ไม่พบใน AOSP `apksig` ที่ค้น; ระบุเป็น unknown pair — ห้ามตีความเป็นความหมายใดโดยไม่มีหลักฐาน) |
| `0x42726577` | 3,805 | `VERITY_PADDING_BLOCK_ID` (ยืนยันจาก AOSP `apksig` `ApkSigningBlockUtils.java`: `public static final int VERITY_PADDING_BLOCK_ID = 0x42726577;`) |

- ไม่มี pair ของ v3 (`0xf05368c0`) / v3.1 (`0x1b93ad61`)

## 2. APK Signature Scheme v2 — ตรวจแล้วผ่านทั้งหมด

- v2 block: 1 signer; `signed_data` 957 B (SHA-256 `da91762f1e6298cda9626b1825f563a191e477962282ed37242e83ab86c4dd22`), `signatures` 268 B (1 รายการ: alg ID `0x103`, signature 256 B), `public_key` 294 B
- Digest record: signature algorithm ID `0x103` = `RSA_PKCS1_V1_5_WITH_SHA256` (ตาม AOSP `apksig` `SignatureAlgorithm`); stored content digest 32 B = `f4bdfd8f83577e8149245ad9ebb64ec642e40e6933b768244631b7bcb4380340`
- **Content digest ตรงกันแบบ byte-for-byte**: คำนวณตาม AOSP `ApkSigningBlockUtils.computeOneMbChunkContentDigests` — แต่ละ section (ZIP entries `[0, block_start)`, Central Directory `[cd_off, eocd)`, EOCD 22 B ที่ patch CD offset) แบ่งเป็น chunk ละไม่เกิน 1 MiB; digest ของแต่ละ chunk = `SHA-256(0xa5 || LE32(chunk_len) || chunk)`; digest สุดท้าย = `SHA-256(0x5a || LE32(total_chunks) || concat(chunk_digests ตามลำดับ))` — ได้ `f4bdfd8f83577e8149245ad9ebb64ec642e40e6933b768244631b7bcb4380340`; จำนวน **32 chunks** จาก 3 ส่วน: `[0, block_start)`, `[central_dir_offset, eocd_offset)`, EOCD 22 B ที่ patch central-dir offset เป็น `31,376,013` (block_start) — ตรงกับ stored digest
- **RSA signature ผ่าน**: `pow(signature, e, n)` โดย `e=65537`, `n` 2048-bit (จาก SPKI ใน `public_key`/certificate) ได้ `EM` เป็น PKCS#1 v1.5 SHA-256 DigestInfo ของ `signed_data` เป๊ะ (`rsa_pkcs1_sha256_valid: true`); `signature_len=256`
- **Public key ตรงกับ certificate**: `public_key` (294 B, SHA-256 `696f5271d75407d7c0df093cbb320a7a61ad0b42c70f039fcfd45bbbfb8d84b1`) เท่ากับ SubjectPublicKeyInfo ใน certificate DER (893 B, SHA-256 `b0d624f5a3380bb3037ea38046b332a0755c2ae83793dd76d0d2d6a1d515a6d0`) ทุกไบต์
- signed_data ประกอบด้วย digests seq, certificates seq (1 cert), additional attributes seq (ว่าง) + trailing 4 zero bytes (`00 00 00 00`; เป็น empty length-prefixed element ตัวที่ 4 ตามรูป `V2SchemeSigner.encodeAsSequenceOfLengthPrefixedElements(..., new byte[0])`); `v2_outer_trailing=0`, `signer_block_trailing=0`
- Certificate (`keytool -printcert -file apk_v2_cert.der`): Owner=Issuer `CN=SNAKE, OU=SNAKE ENGINE, O=SNAKE ENGINE, L=DUBAI, ST=UAE, C=UAE`; serial `31ed4c3dc612b533`; valid `Mon Apr 14 18:13:48 GMT 2025` ถึง `Fri Aug 30 18:13:48 GMT 2052`; v3; self-signed; signature algorithm `SHA384withRSA` (คนละ alg กับ v2 signer record `0x103`); SHA-1 `9cdf5890008e5b0d84ac96e18b785fb484ab4199`; SHA-256 `b0d624f5a3380bb3037ea38046b332a0755c2ae83793dd76d0d2d6a1d515a6d0`; SKI `0f6fd02c647378117e711f88f215244f227e068f`

## 3. v1 (JAR signature) — `jar verified.` แต่มี warnings

- ไฟล์: `META-INF/MANIFEST.MF` 93,622 B (994 `Name:` entries), `META-INF/CERT.SF` 93,696 B (994 `Name:` entries), `META-INF/CERT.RSA` 1,374 B (PKCS#7)
- `MANIFEST.MF`: `Manifest-Version: 1.0`, `Built-By: Signflinger`, `Created-By: Android Gradle 8.2.0`; entry digests เป็น SHA-256
- `CERT.SF`: `Signature-Version: 1.0`, `Created-By: Android Gradle 8.2.0`, `SHA-256-Digest-Manifest: PIbsBSZSGqKxyMk7m7TBkCvxByHfqYs35jcHM7MlnDU=`, `X-Android-APK-Signed: 2`
- **ตรวจ digest ของ manifest เอง**: SHA-256(MANIFEST.MF) base64 = `PIbsBSZSGqKxyMk7m7TBkCvxByHfqYs35jcHM7MlnDU=` ตรงกับ `SHA-256-Digest-Manifest` ใน `CERT.SF` (คำนวณซ้ำได้)
- Certificate ภายใน `CERT.RSA` (PKCS#7) เป็น cert เดียวกับ v2 (`SHA-256 B0:D6:24:...:A6:D0` ตาม `keytool -printcert`), แต่ **ไฟล์ `CERT.RSA` (1,374 B, SHA-256 `1822664d...`) ไม่ใช่ไฟล์เดียวกับ `apk_v2_cert.der` (893 B)** เพราะเป็น PKCS#7 envelope
- `jarsigner -verify -verbose -certs` (OpenJDK): exit 0, `jar verified.`; digest `SHA-256`, signature `SHA256withRSA, 2048-bit key`; ตรวจ 994 entries
- **Warnings ที่ต้องรายงานตามจริง**:
  1. `Invalid certificate chain: PKIX path building failed ...` — self-signed/ไม่มี chain ที่ trust (ไม่ใช่ cert ที่ถูก trust โดยค่าเริ่มต้น)
  2. `This jar contains entries whose signer certificate is self-signed.`
  3. `This jar contains signatures that do not include a timestamp.` (cert หมดอายุ 2052-08-30)
  4. `POSIX file permission and/or symlink attributes detected. These attributes are ignored when signing and are not protected by the signature.`
  5. `This JAR file contains internal inconsistencies ...` — `Manifest is missing when reading via JarInputStream` และ 995 entries (รวม `META-INF/MANIFEST.MF`) `signed in JarFile but is not signed in JarInputStream`; สาเหตุจาก `META-INF/MANIFEST.MF` อยู่ entry index 996/997 (ไม่ใช่ entry แรกของ ZIP ตามที่ JarInputStream คาด) — **v1 ที่ตรวจผ่านคือโหมด JarFile (central directory) ไม่ใช่ streaming mode**
- **ไม่อ้างว่า certificate chain ถูก trust**; เป็นเพียง proof ว่า APK นี้ลงนามด้วย private key ที่คู่กับ public key ใน self-signed cert นี้ และเนื้อหาตรงกับ signature ทั้ง v1/v2

## 4. สิ่งที่ยังไม่ยืนยัน

- ไม่มี `apksigner`/`openssl` ในเครื่อง; การตรวจ v2 ทำด้วย Python ล้วนเทียบกับโครงสร้าง/alg ตาม AOSP `apksig` (`V2SchemeVerifier`/`V2SchemeSigner`/`ApkSigningBlockUtils`) ไม่ได้รัน official `apksigner verify`
- `0x504b4453` (6,876 B, `SDKP`) ยังไม่ทราบชื่อ/วัตถุประสงค์; ไม่ได้ตีความ
- ไม่ได้ทดสอบการติดตั้ง/การยอมรับ signature บนอุปกรณ์หรือ Play/ระบบภายนอก
