# Contract V2 Compatibility Review — Phase 1A Proposal

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Decision basis:** Architect 2026-12-10 — keep `VERSION=2`, additive backward-compatible changes only, no semantic changes to existing contract.  
**Status:** SUBMITTED — **NOT APPROVED** (directive 2026-12-10 21:46). Static 22/22 PASS; runtime NOT VERIFIED.  
**Compatibility evidence:** `docs/architecture/CONTRACT_V2_TEST_EVIDENCE.md`

## 1. Current contract facts

| Fact | Evidence |
|---|---|
| `EngineContract.VERSION = 2`; comment says bump on key-name or payload-layout change | `engine/api/src/main/kotlin/com/cortex/engine/api/EngineContract.kt:12–13` |
| Existing methods: `engine.v1.attach`, `engine.v1.resolve`, `engine.v1.ping` | `EngineContract.kt:15–22` |
| Existing keys: contract version, client config, client binder, service name/binder, result code | `EngineContract.kt:24–29` |
| Existing result codes `0..7` | `EngineContract.kt:51–58` |
| `EngineBundles.bundleOf` always writes `KEY_CONTRACT_VERSION`; supports only String/Int/Long/Boolean/IBinder/Parcelable/null | `engine/core/src/main/kotlin/com/cortex/engine/core/EngineBundles.kt:11–27` |
| Compatibility is exact equality of version | `EngineBundles.kt:29–33` |
| `ClientConfig` parcel order/count is fixed; `isValid` requires version == VERSION | `engine/core/src/main/kotlin/com/cortex/engine/core/ClientConfig.kt:12–24, 27–55, 59` |
| `SystemCallProvider` handles only `METHOD_RESOLVE`; other methods fall through to `super.call` | `engine/stub/src/main/kotlin/com/cortex/engine/stub/SystemCallProvider.kt:30–33` |
| Attach path validates version, provider slot, identity and returns typed `RESULT_*` | `engine/core/src/main/kotlin/com/cortex/engine/core/ProxyBridge.kt:82–108`; `ClientBootstrap.kt:31–95` |

## 2. Phase 1A additions (proposed, additive only)

| Addition | Type | Existing data touched? |
|---|---|---|
| `METHOD_STATUS`, `METHOD_LIST_PACKAGES`, `METHOD_LOGS` constants | new strings | none |
| `KEY_REQUEST_ID`, `KEY_STATUS_JSON`, `KEY_PACKAGES_JSON`, `KEY_LOGS_JSON` | new strings | none |
| `EngineStatus`, `PackageSummary`, `LogPage`, `ServiceState` | new plain-Kotlin DTOs in `engine:api`, serialized as JSON | none |
| Status/list/logs handlers in `SystemCallProvider` | new `when` branches | existing `METHOD_RESOLVE` branch unchanged |
| `HostFacade` + `EngineClient` | new host classes | no Core contract change |
| `MainActivity` status/logs/apps rewired | host-internal | MethodChannel existing method names preserved; response maps may gain fields |

## 3. Compatibility matrix

| Scenario | Behavior | Verdict |
|---|---|---|
| Old Host + new server | Old Host never calls new methods; attach/resolve/ping unchanged | Compatible |
| New Host + old server | New method falls through `SystemCallProvider` to `super.call` → likely null; `EngineClient` must map null/unknown to typed `PROVIDER_UNAVAILABLE`, never empty success | Compatible **only if** mapping is implemented |
| New Host + new server | Status/list/logs return typed JSON with existing `RESULT_*` codes | Compatible |
| Existing `ClientConfig` parcel | No field added/removed/reordered | Compatible |
| Existing attach/resolve/ping payloads | No key renamed, no type changed, no semantics changed | Compatible |
| Existing result codes | Values `0..7` unchanged | Compatible |
| Existing `EngineBundles` behavior | New helpers may be added only if existing supported types behave identically | Compatible with guardrail |
| Unknown method response | Must be a typed error, not `null` treated as success | Required |

## 4. V3 triggers (must not be done under V2)

1. Reorder/remove/rename any `ClientConfig` parcel field.
2. Change any `RESULT_*` value or meaning.
3. Rename/remove an existing method or change its payload semantics.
4. Add a required field to existing attach/resolve/ping responses.
5. Reuse an existing key with a different type or meaning.
6. Change `EngineBundles.isCompatible` semantics.
7. Change `KEY_CONTRACT_VERSION` handling.

## 5. Implementation guardrails

- Do **not** modify `ClientConfig.kt` field order or `isValid`.
- Do **not** change `EngineBundles.bundleOf` behavior for existing types; use JSON strings for lists instead of adding unsupported list types to the generic helper.
- `SystemCallProvider` must check `EngineBundles.isCompatible` for new methods and return `RESULT_VERSION_MISMATCH` on mismatch.
- `EngineClient` must map: null response → `PROVIDER_UNAVAILABLE`; non-OK code → typed failure; malformed JSON → `INTERNAL`; deadline → `DEADLINE_EXCEEDED`.
- `MainActivity` may add fields to its MethodChannel result maps but must not remove/rename existing fields used by Dart.
- `PingBinder` must be reported as `state=stub`, not `running`.

## 6. Risks / limitations

1. **No native ContentResolver timeout:** `ContentResolver.call` blocks until the provider returns. The 2 s deadline can bound UI waiting via an executor + `Future.get`, but it cannot cancel the Binder call; the worker may remain. This must be documented in `HOST_API.md`.
2. **`EngineBundles` generic helper** lacks list/Bundle support; adding JSON avoids changing it. If a future change extends it, existing type behavior must be regression-tested.
3. **Main-process `Engine`** will still exist for bootstrap; status must explicitly report the server process name to prove authority.
4. **Old-server compatibility** is best-effort typed failure, not a negotiated feature; both sides ship in one APK, so mixed versions are not a supported deployment.

## 7. Verdict

**COMPATIBLE WITH CONTRACT V2**, conditional on:
- strict additive keys/methods only;
- no `ClientConfig`/existing payload changes;
- typed handling of null/unknown responses;
- preserving existing MethodChannel fields;
- tests listed below.

No source change has been made to validate this beyond static inspection.

## 8. Required compatibility tests

1. Existing attach/resolve/ping fixture round-trip.
2. `ClientConfig` parcel layout regression (field count/order).
3. V2 bundle version check for every new method.
4. Null/unknown method → `PROVIDER_UNAVAILABLE`/`BAD_REQUEST`.
5. Malformed JSON → `INTERNAL`.
6. Deadline path returns `DEADLINE_EXCEEDED`; UI thread remains responsive.
7. Device: status reports `process=com.cortex:engine`; services show `stub`.
