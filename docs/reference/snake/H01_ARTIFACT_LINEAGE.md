# H-01 — Artifact Lineage Verification (CLOSED)

**Status:** **OPEN — NO CANONICAL SELECTION** (directive 2026-12-10 21:46; earlier closure superseded)  
**Lineage:** received artifact fully described; historical hash unverified  
**Correction proposal:** submitted, not applied

## 1. Artifact identities

| Artifact | Name | Size | Full SHA-256 |
|---|---|---|---|
| Primary APK | `SE_2.2.6.apk` | 31,456,198 B | `f847608605ea1da9a7452f2072ee59e4dc26a900ca2aad0315c967c9c896d561` |
| **Canonical bundle (accepted)** | `blutter-dart-aot-.zip` | 93,748 B | `63abdb815b67e017deab3c2b1b87436b79bdeda574cd6d8e6c746ef9614e833e` |
| Historical claim | `blutter-dart-aot-.zip` | not stated | `69cd67b6dad207efdfc8fca1f2aa55ed0dba4217ff8be4261cafe09a07f380b4` (unavailable) |

## 2. Verified lineage chain

```text
installed APK f8476086…96d561
  = SE_2.2.6.apk f8476086…96d561
  = F1 claim inside accepted zip
  = APK native members match F1 hashes
  = F4/F5/F6 identities match APK members
  = accepted zip 45/45 PASS
```

| Edge | Status |
|---|---|
| Installed APK == supplied APK | VERIFIED |
| Supplied APK == F1 claim | VERIFIED |
| APK native members == F1 binary hashes | VERIFIED |
| F4/F5/F6 identity == APK members | VERIFIED |
| Zip inner consistency | VERIFIED (17 entries, 45/45) |
| Historical `69cd…` == accepted `63ab…` | **HISTORICAL — unavailable; not used** |

## 3. Correction applied

- Canonical archive identity: `63abdb81…` (size 93,748, 17 entries, content digest `8c47e0d9…`).
- Historical `69cd67b6…` retained as an unavailable canonical claim; not deleted.
- APK-derived evidence remains valid because it is tied to member hashes.

## 4. Closure

H-01 is **CLOSED**. The lineage is verified for the accepted artifact; the historical canonical hash remains unavailable and is documented.
