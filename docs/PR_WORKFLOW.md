# VORTEXION — Pull Request Workflow

## 1. เป้าหมาย
ทุก Phase ส่งมอบผ่าน PR ที่เล็ก ตรวจสอบได้ ทดสอบได้ และย้อนกลับได้ ไม่รวมงานหลาย subsystem ใน PR เดียวโดยไม่มีเหตุผล

## 2. Branch Naming
- Phase: `phase/00-architecture-baseline`
- Feature: `feature/05-session-lifecycle`
- Fix: `fix/06-vfs-path-normalization`
- Contract: `contract/04-c-abi-v1`
- Test: `test/05-session-race-cases`
- Docs: `docs/phase-07-managed-runtime`

## 3. PR Granularity
- หนึ่ง PR ควรตอบโจทย์ behavior หรือ contract หนึ่งเรื่อง
- Contract change ต้องมาก่อน implementation ที่พึ่ง contract ใหม่
- ห้ามรวม refactor ใหญ่กับ feature ใหม่ใน PR เดียว เว้นแต่จำเป็นและมีเหตุผลชัดเจน
- ถ้ามี shared file conflict ให้แบ่งงานตาม ownership แล้วรวมผ่าน PR ตามลำดับ

## 4. Required PR Content
ทุก PR ต้องระบุ:
1. Phase / PR ID / requirement / ADR ที่เกี่ยวข้อง
2. Scope และ non-goals
3. Files changed และ file owner
4. API/contract changes (หรือระบุว่าไม่มี)
5. Build/test commands ที่รันจริง
6. Test results พร้อม environment/device/API level
7. Risks, limitations และ rollback plan
8. Screenshots/log excerpts เมื่อจำเป็น โดย redact secrets

## 5. Review Rules
- Module owner review implementation
- Contract owner review public C ABI, AIDL, generated platform API หรือ schema
- Architecture Owner review cross-process/cross-layer change และ ADR
- QA review test coverage และ acceptance criteria
- ผู้เขียน PR ห้ามเป็นผู้อนุมัติแต่เพียงผู้เดียวใน breaking contract change

## 6. Merge Gates
ห้าม merge เมื่อ:
- build ไม่ผ่าน หรือ test ที่กำหนดไม่ผ่าน
- มี public API ที่ไม่มี version/contract documentation
- มี data race/lifecycle issue ที่ยังไม่ได้ประเมิน
- มีไฟล์นอก ownership scope โดยไม่มีเหตุผล
- มี unsupported Android API/hook/bypass เป็น dependency โดยไม่มี approved ADR
- มี TODO/FIXME ที่ทำให้ acceptance criteria ยังไม่ครบ
- รายงานผลทดสอบไม่ได้ระบุคำสั่งและ environment

## 7. Local-first Delivery
ช่วง Phase 00–01 อนุญาตให้ใช้ local reproducible scripts เป็น gate ก่อนเปิด CI pipeline เต็มรูปแบบ แต่คำสั่ง build/test ต้อง commit ไว้ใน repository และรันซ้ำได้ เมื่อเริ่ม PR ต่อเนื่อง/หลาย Agent ให้เพิ่ม CI ใน Phase ที่กำหนดโดยไม่ทำให้ GitHub Actions เป็นข้อบังคับที่ไม่จำเป็นตั้งแต่วันแรก

## 8. Sequential Phase Policy
- Phase N ต้องผ่าน Exit Gate ก่อนเปิดงานที่พึ่งพา Phase N+1
- ทำ PR ภายใน Phase ตาม dependency order
- ถ้า test พบ defect ให้เปิด fix PR ที่อ้างอิง PR ต้นเหตุ
- ห้ามรวม PR ที่ยังไม่ผ่าน tests ด้วยเหตุผลว่า “จะซ่อมทีหลัง”

## 9. PR Status Labels
`draft`, `ready-for-review`, `contract-change`, `needs-tests`, `blocked`, `approved`, `merged`

## 10. Revert and Migration
ทุก PR ที่แตะ persistent schema, ABI, AIDL หรือ on-disk format ต้องมี migration/compatibility/rollback note ก่อน merge ห้ามใช้ destructive migration โดยไม่มี backup/recovery strategy


---
