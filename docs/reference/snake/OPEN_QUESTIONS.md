# Snake Reference — Open Questions (do not guess)

Copied from the handoff evidence register §9. Status remains **UNKNOWN** until a repeatable artifact/runtime capture closes it.

| ID | Open question | Current label | Closing evidence needed |
|---|---|---|---|
| OQ-01 | Exact Dart MethodChannel name(s), method names, payload schemas, Java/Kotlin mapping | UNKNOWN | decoded channel setup sites + runtime trace |
| OQ-02 | Semantic purpose of 11 `Native` methods and 2 `flagger` methods | UNKNOWN | call-site context / controlled runtime trace |
| OQ-03 | Complete behavior behind 44 `.init_array` entries | UNKNOWN | constructor analysis or runtime tracing |
| OQ-04 | Logic of runtime-generated RWX stubs and remaining dynamic JNI pointers | UNKNOWN | dump generated code at runtime (authorized) |
| OQ-05 | Full `android:process`/exported/permission attributes for all 51 components | UNKNOWN | complete decoded manifest |
| OQ-06 | Slot allocation, owner identity, generation, release, reuse, crash recovery | UNKNOWN | runtime trace + complete dex/native analysis |
| OQ-07 | Guest data/app paths, redirection rules, install/uninstall, multi-user policy | UNKNOWN | controlled runtime + storage capture |
| OQ-08 | Whether `SystemCallProvider` exposes binder resolution, service management, or another contract | UNKNOWN | decoded method table + authorized call test |
| OQ-09 | `DaemonService`/`ProxyVpnService` actual behavior | UNKNOWN | runtime/service trace |
| OQ-10 | Whether Dart `/proc/self/maps` reader and native inspection imports cooperate | PROBABLE at most | proven call edge or runtime trace |
| OQ-11 | Endpoint purpose (login/telemetry/command/update/licensing) | UNKNOWN | network capture / backend documentation |
| OQ-12 | `flagger` methods: dead, reflective, Dart-triggered, dynamic native | UNKNOWN | call-site recovery / runtime trace |

**Rule:** a proposed Cortex feature that depends on any OQ above is marked BLOCKED until the Architect either closes the question or makes an explicit product decision that does not require prototype fidelity.
