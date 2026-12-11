# Firebase / GMS Capability Classification

**Status:** Classification only — no implementation; no SDK/credential/API configuration included  
**Evidence:** `docs/reference/snake/EVIDENCE_REGISTER.md` §2.3; F3 manifest; device package `com.snake` 2.2.6  
**Rule:** maintain a capability only when there is evidence it is part of the prototype. Unverified declarations are not implemented without a product decision and runtime/API verification.

## 1. Evidence baseline

- F3 lists Firebase/GMS/androidx components in the manifest (51 components).
- The evidence bundle contains **no runtime call edge** from the engine/native layer to these components.
- No Firebase project ID, API key, sender ID, credential, or SDK configuration is present in the supplied evidence. **Do not invent or include any.**
- Device inspection shows the app installed/running, but no runtime Firebase/GMS request was captured in this review.

## 2. Classification

### Required (evidence-backed as prototype behavior)

**None currently.** A manifest declaration alone is not proof of required runtime behavior. A component can move here only with a verified call path, runtime request, or product/behavior evidence.

### Optional / host integration (may be excluded or replaced by product decision)

| Family | Components (prototype) | Evidence | Why optional |
|---|---|---|---|
| Firebase Cloud Messaging | `FirebaseInstanceIdReceiver`, `FirebaseMessagingService`, `FirebaseInitProvider`, `ComponentDiscoveryService` | F3 manifest; metadata `FINISHED_AFTER_HANDLED` | Host messaging capability; no engine call edge proven; requires product decision + credentials/config outside this scope |
| GMS measurement/analytics | `AppMeasurementReceiver`, `AppMeasurementService`, `AppMeasurementJobService`, `GoogleApiActivity` | F3 manifest | Host analytics; no engine call edge proven |
| GMS datatransport | `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver` | F3 manifest | Telemetry transport; no engine call edge proven |
| AndroidX startup/profile | `androidx.startup.InitializationProvider`, `ProfileInstallReceiver` | F3 manifest | Host framework integration; optional |
| androidx FileProvider | `androidx.core.content.FileProvider` | F3 manifest | Host file-sharing surface; product decision |

### Unverified (declared, behavior not recovered)

All components in the table above are **behaviorally UNVERIFIED**. They are listed in the prototype inventory but have no recovered runtime call path in this evidence set. They must not be reported as implemented or required.

## 3. Implementation gate

A Firebase/GMS component may be implemented only when all are true:

1. Architect/product decision explicitly includes it.
2. A verified prototype behavior/call path exists (not just a manifest entry).
3. Required configuration (project ID, credentials, SDK) is supplied through an approved, non-committed configuration channel.
4. Tests prove the capability; device evidence is tied to exact APK/commit.

Until then: mark `THIRD-PARTY / UNVERIFIED` in the mapping; do not add SDK dependencies, credentials, or API configuration.

## 4. Impact on full parity

- These components are **not engine call points** unless evidence proves otherwise.
- Full parity review must decide: implement, replace, or explicitly exclude each family.
- Exclusion is allowed only as an Architect product decision recorded here; it is not a silent omission.
