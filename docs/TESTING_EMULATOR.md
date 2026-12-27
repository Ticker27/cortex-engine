# Emulator Test Checklist — Cortex Engine v1.0.0-beta

ใช้กับ APK จาก GitHub Actions artifact `cortex-engine-apk` (PR #4)
บน `emulator-5554` (arm64) — อัปเดตล่าสุดหลังหลักฐาน 2026-12-28 03:08/03:41/04:24/04:38

## 1. Valid session cycle — ✅ PASS (2026-12-28 04:38)

กดตามลำดับนี้ **โดยไม่สลับลำดับ** สังเกตทั้งการ์ดผลลัพธ์และ Events:

| # | ปุ่ม | ผลที่คาดหวังบนการ์ด | Event ที่คาดหวัง |
|---|---|---|---|
| 1 | `Initialize` | `OK (0)`, engine=`READY` | `ENGINE_READY error=OK` |
| 2 | `Create` | `OK (0)`, session=`CREATED` | `SESSION_CREATED ... error=OK` |
| 3 | `Start` | `OK (0)`, session=`RUNNING` | `SESSION_RUNNING ... error=OK` |
| 4 | `Pause` | `OK (0)`, session=`PAUSED` | `SESSION_PAUSED ... error=OK` |
| 5 | `Resume` | `OK (0)`, session=`RUNNING` | `SESSION_RUNNING ... error=OK` |
| 6 | `State` | session=`RUNNING` | — (State ไม่ emit event) |
| 7 | `Stop` | `OK (0)`, session=`STOPPED` | `SESSION_STOPPED ... error=OK` |
| 8 | `Destroy` | `OK (0)`, session=`NOT_FOUND` | `SESSION_DESTROYED ... error=OK` |

ผลรอบ 04:38: Events #1–7 `OK` ครบตามลำดับ (`ENGINE_READY` … `SESSION_DESTROYED`)
ผ่าน bounded queue/dispatcher — ดูหลักฐานใน `docs/IMPLEMENTATION_STATUS.md`

หมายเหตุจากรอบ 03:41: การกด `Pause`/`Resume` ก่อน `Start` ให้
`INVALID_STATE (2)` ซึ่ง**ถูกต้อง**ตาม state machine — รอบนี้ให้กดตามลำดับข้างบน

## 2. Invalid transition — ✅ พิสูจน์เทียบเท่าแล้ว (2026-12-28 03:41)

สร้าง session ใหม่ด้วย ID อื่น (เช่น `probe-2`) แล้วกด `Pause` ก่อน `Start`
ต้องได้ `INVALID_STATE (2)` และ engine ยัง `READY` จากนั้น `Destroy` ล้างทิ้ง

สถานะ: พิสูจน์เทียบเท่าแล้วในรอบ 03:41 (Pause/Resume ขณะ `CREATED` →
`INVALID_STATE` ซ้ำ 3 ครั้ง + engine ยัง `READY`) — ข้อนี้ถือว่าผ่านแล้ว
ไม่ต้องทำซ้ำ เว้นแต่ต้องการทวน

## 3. Binder death + reconnect (เสริม, ต้องมี adb)

```bash
adb logcat -s "Cortex Engine" &
# ในหน้าจอแอป: กด Initialize ให้ได้ READY, จด engine PID จาก log
adb root
adb shell kill <ENGINE_PID>
```

คาดหวัง: Events ขึ้น `ENGINE_DISCONNECTED`, การ์ดแสดง `UNAVAILABLE`
พร้อม bind diagnostics — จากนั้นกด `Initialize` อีกครั้งต้อง bind ได้
engine PID ตัวใหม่ (ไม่ต้องเปิดแอปใหม่) และกลับเป็น `READY`

## 4. สิ่งที่ส่งกลับ

ภาพหน้าจอ Events หลังข้อ 1 (และข้อ 3 ถ้าทำ) หรือไฟล์ logcat ที่กรอง
เฉพาะแท็ก `Cortex Engine` — นำไปบันทึกเป็นหลักฐานปิด Phase 05 ฝั่ง emulator
ใน `docs/IMPLEMENTATION_STATUS.md`
