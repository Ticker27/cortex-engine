# NEXT_IMPLEMENTATION_PROPOSAL

**Directive:** ARCH-MINIS-DEVICE-TRIAGE-002 (deliverable G)  
**Status:** PROPOSAL ONLY — **no source changed, no approval implied**  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`

> Every item below is scoped per call point. None may be implemented until the Architect approves the *expected behavior* and the *scope*. Items marked BLOCKED need a decision, not code.

---

## D-01 — CP-LAUNCH-001 launch result truthfulness

| Field | Content |
|---|---|
| Expected behavior (proposed) | `LaunchResult.success = true` only when an Activity instance was actually created; otherwise a typed failure |
| Evidence basis | No prototype launch-result contract recovered → the *success definition* is a Cortex contract decision, not a parity claim |
| Minimal change (not applied) | Return a launch session token from `attach`; verify creation via an instrumentation callback or `ActivityThread` hook; map "not created" to a failure code |
| Alternative (no new state) | Keep synchronous launch but add a bounded post-launch verification in the caller; if unverified → `LAUNCH_UNVERIFIED` |
| Acceptance tests | (1) Foreground launch → success only after `Cortex.Instr` instantiation; (2) background BAL-block → failure with `LAUNCH_BLOCKED_BACKGROUND`; (3) no crash; (4) existing `LaunchResult(true)` consumers updated |
| Risk | `MainActivity`/`TestReceiver` currently treat `true` as "started"; changing semantics affects both |
| Blocked by | Architect decision on success semantics + ADR for result codes |

## D-01c — BAL-eligible launch path (parity gap)

| Field | Content |
|---|---|
| Expected behavior | UNKNOWN — prototype has `ProxyPendingActivity$P0..P3` but the mechanism is unrecovered |
| Investigation first | Recover whether `ProxyPendingActivity` is used for slot launch (dex call sites for `PendingIntent.getActivity`, `FLAG_UPDATE_CURRENT`) |
| Change (only after evidence) | Route slot launch through a `PendingIntent` created by a foreground-visible component, or require a visible window |
| Acceptance tests | Background → launch succeeds **only** through the evidenced path; no BAL bypass hacks; no `SYSTEM_ALERT_WINDOW` acquisition |
| Risk | Security/UX; could mask the truthful-failure work in D-01 |
| Blocked by | OQ-01/OQ-08-adjacent evidence recovery |

## D-02 — CP-CTRL-001 ping surface

| Field | Content |
|---|---|
| Expected behavior | UNKNOWN at prototype level. Choose one: (A) ping is slot-provider-only, (B) engine provider also answers ping |
| Option A (documentation only) | Record in `EngineContract` docs that `METHOD_PING` is served by `proxy_provider_<n>`; no code change |
| Option B (code, needs approval) | Add `METHOD_PING` branch to `SystemCallProvider`, returning `RESULT_OK` + `process`/`role`, additive under V2 |
| Acceptance tests | (A) slot-provider ping returns Bundle in `:pN`; (B) engine-provider ping returns Bundle with `process=com.cortex:engine`; unknown method still null or typed per D-03 decision |
| Risk | B expands the engine provider surface without prototype evidence |
| Blocked by | Architect decision A vs B |

## D-03 — CP-CTRL-001 unknown-method semantics

| Field | Content |
|---|---|
| Expected behavior | UNKNOWN at prototype level; Cortex internal pattern is typed errors |
| Option A | Keep null; document it as the contract; add `W` log for diagnosability |
| Option B | Return `RESULT_BAD_REQUEST` bundle for unknown methods on `SystemCallProvider` |
| Acceptance tests | Unknown method → consistent result across providers; no crash; caller can distinguish unknown vs empty |
| Risk | B asserts a semantic the prototype does not evidence |
| Blocked by | Architect decision + ADR for engine-provider error contract |

## D-04 — CP-SERVICE-001 manager stubs

| Field | Content |
|---|---|
| Expected behavior | Managers must not be reported as implemented; resolution of a stub must be distinguishable |
| Minimal change (not applied) | Include `state=stub` in the resolve Bundle (additive key) and in any future status payload |
| Acceptance tests | Resolve returns binder + `state=stub`; UI/status never labels them running |
| Risk | Low; additive only |
| Blocked by | V2 additive approval (ADR-006) — currently not approved |

## D-05 — CP-SLOT-001 allocator wiring

| Field | Content |
|---|---|
| Expected behavior | UNKNOWN for prototype slot semantics (OQ-06) |
| Prerequisite | Recover prototype slot acquire/release/generation evidence |
| Proposed (later phase) | Server-owned `acquire` before launch; reject caller-chosen slot or validate it |
| Acceptance tests | Four slots reserve→launch→stop→reuse; generation increments; stale attach rejected |
| Blocked by | OQ-06 recovery + Phase 2 authorization |

---

## Cross-cutting prerequisites (no code)

| # | Prerequisite | Why |
|---|---|---|
| 1 | ADR-006 formal approval | any contract addition depends on it |
| 2 | Result-code semantics decision (`LAUNCH_*`, provider errors) | D-01/D-02/D-03 all need it |
| 3 | Test surfaces: `io_rule`, `remove` ops | unblocks deny-rule and remove-flow tests (currently BLOCKED) |
| 4 | Prototype recovery tasks: OQ-01, OQ-06, OQ-08 | prevents inventing parity |

## Ordering recommendation

```text
1. Architect decides D-01 success semantics  → smallest truthful fix
2. Architect decides D-02/D-03 surface      → contract clarity
3. Additive test surfaces (io_rule/remove)   → unblocks 2 BLOCKED test areas
4. Prototype recovery (OQ-01/06/08)          → then D-01c / D-05
5. No change to D-04 beyond truthful labeling
```

## Explicit constraints restated

- No source, workflow, gradle, or audit change was made in this directive.
- No stub/placeholder was added to make a test pass.
- No BAL bypass attempted.
- Every proposal above is conditional on Architect approval of expected behavior.
