package com.cortex.engine.api

/**
 * Wire contract between the engine server process and every client process.
 *
 * Every value that crosses a process boundary lives here and nowhere else, so a
 * mismatched stub and core fail loudly on version instead of silently returning
 * a null binder and dying three screens later.
 *
 * Two rules keep the contract honest:
 *  1. [VERSION] is bumped whenever a key name, a payload layout or a transaction
 *     code changes. It is written into every bundle.
 *  2. `Parcel` payloads are written and read in the exact order documented on
 *     each transaction. Never reorder an existing field; append instead.
 */
object EngineContract {

    /** Bumped whenever a key name or payload layout changes. */
    const val VERSION: Int = 4

    // --- provider methods ---------------------------------------------------

    /** Provider method: attach a freshly spawned client process to the engine. */
    const val METHOD_ATTACH: String = "engine.v1.attach"

    /** Provider method: resolve a service binder by name. */
    const val METHOD_RESOLVE: String = "engine.v1.resolve"

    /** Provider method: handshake / liveness probe. */
    const val METHOD_PING: String = "engine.v1.ping"

    /** Provider method: the engine stopped a slot and the client must tear down. */
    const val METHOD_SLOT_STOP: String = "engine.v1.slot_stop"

    // --- bundle keys --------------------------------------------------------

    const val KEY_CONTRACT_VERSION: String = "engine.contract.version"
    const val KEY_CLIENT_CONFIG: String = "engine.v1.client_config"
    const val KEY_CLIENT_BINDER: String = "engine.v1.client_binder"
    const val KEY_SERVICE_NAME: String = "engine.v1.service_name"
    const val KEY_SERVICE_BINDER: String = "engine.v1.service_binder"
    const val KEY_RESULT_CODE: String = "engine.v1.result_code"

    // --- slot control plane ------------------------------------------------

    const val KEY_SLOT_ID: String = "engine.v1.slot_id"
    const val KEY_SLOT_PACKAGE: String = "engine.v1.slot_package"
    const val KEY_SLOT_STATE: String = "engine.v1.slot_state"
    const val KEY_SLOT_STATES: String = "engine.v1.slot_states"
    const val KEY_SLOT_RESULT: String = "engine.v1.slot_result"

    /**
     * Opaque bearer token for a slot. `acquire` mints it; `release` and `stop`
     * must present it. Without it any process that can reach the control binder
     * could free or kill a slot it does not own.
     */
    const val KEY_SLOT_TOKEN: String = "engine.v1.slot_token"

    /**
     * Authority suffix of the per-slot provider that receives the attach payload.
     * Prefixed with the host applicationId so the engine can coexist with any
     * other app that used the same scheme.
     */
    const val PROXY_AUTHORITY_SUFFIX: String = ".proxy_provider_"

    fun proxyAuthority(hostPackage: String, slot: Int): String =
        hostPackage + PROXY_AUTHORITY_SUFFIX + slot

    const val SYSTEM_CALL_AUTHORITY_SUFFIX: String = ".engine.systemcall"

    // --- intent extras -----------------------------------------------------

    const val EXTRA_GUEST_CLASS: String = "engine.extra.guest_class"
    const val EXTRA_GUEST_PACKAGE: String = "engine.extra.guest_package"
    const val EXTRA_GUEST_APK: String = "engine.extra.guest_apk"
    const val EXTRA_GUEST_DATA: String = "engine.extra.guest_data"
    const val EXTRA_GUEST_LIB: String = "engine.extra.guest_lib"
    const val EXTRA_SLOT_ID: String = "engine.extra.slot_id"
    const val EXTRA_SLOT_TOKEN: String = "engine.extra.slot_token"

    // --- result codes ------------------------------------------------------

    const val RESULT_OK: Int = 0
    const val RESULT_VERSION_MISMATCH: Int = 1
    const val RESULT_SERVICE_NOT_FOUND: Int = 2
    const val RESULT_BAD_REQUEST: Int = 3
    const val RESULT_SLOT_BUSY: Int = 4
    const val RESULT_SLOT_INVALID: Int = 5

    /** The caller did not present the token that the slot was acquired with. */
    const val RESULT_SLOT_NOT_OWNER: Int = 6

    /** The policy table refused the operation. */
    const val RESULT_FORBIDDEN: Int = 7

    // --- slot manager transactions ----------------------------------------
    //
    // The server answers `onTransact` directly (no AIDL). Codes start at
    // FIRST_CALL_TRANSACTION so the kernel's own codes stay untouched.

    const val CODE_SLOT_ACQUIRE: Int = 0x01
    const val CODE_SLOT_RELEASE: Int = 0x02
    const val CODE_SLOT_STOP: Int = 0x03
    const val CODE_SLOT_LIST: Int = 0x04

    /**
     * Payload layouts — single source of truth for both ends.
     *
     * acquire:  data = package(String), requestedSlot(Int), token(Long, 0 = mint)
     *           reply = code(Int), slotId(Int), package(String), generation(Long), token(Long)
     *           (slotId/package/generation/token only when code == RESULT_OK)
     * release:  data = slotId(Int), token(Long)          reply = code(Int)
     * stop:     data = slotId(Int), token(Long)          reply = code(Int)
     * list:     data = (empty)                           reply = count(Int),
     *           then count × { slotId(Int), package(String|null), generation(Long) }
     */
    const val REQUESTED_SLOT_ANY: Int = -1
}

/** Canonical service names. Adding one requires no AIDL change. */
object EngineServices {
    const val ACTIVITY_MANAGER = "activity_manager"
    const val PACKAGE_MANAGER = "package_manager"
    const val STORAGE_MANAGER = "storage_manager"
    const val USER_MANAGER = "user_manager"
    const val JOB_MANAGER = "job_manager"
    const val ACCOUNT_MANAGER = "account_manager"
    const val LOCATION_MANAGER = "location_manager"
    const val NOTIFICATION_MANAGER = "notification_manager"

    /**
     * Slot control-plane: the engine process is the single authority for slot
     * acquire/release/stop/list. Registered as a real binder, not a ping stub,
     * by `EngineServer`.
     */
    const val SLOT_MANAGER = "slot_manager"

    val ALL: List<String> = listOf(
        ACTIVITY_MANAGER,
        PACKAGE_MANAGER,
        STORAGE_MANAGER,
        USER_MANAGER,
        JOB_MANAGER,
        ACCOUNT_MANAGER,
        LOCATION_MANAGER,
        NOTIFICATION_MANAGER,
        SLOT_MANAGER,
    )
}
