package com.cortex.engine.api

/**
 * Wire contract between the engine server process and every client process.
 *
 * Every value that crosses a process boundary lives here and nowhere else, so a
 * mismatched stub and core fail loudly on version, instead of silently returning
 * null binder and dying three screens later.
 */
object EngineContract {

    /**
     * Contract identity. Kept at 2: the prototype wire strings below are the
     * compatibility target, not a new schema generation.
     */
    const val VERSION: Int = 2

    // ---------------------------------------------------------------------
    // Prototype wire protocol (recovered from the reference 2.2.6 build).
    // Method names and Bundle keys are byte-identical to the reference; only
    // the package name differs, and every key below is written with that in
    // mind. Do not "improve" these strings: they are the contract.
    // ---------------------------------------------------------------------

    /** Slot provider method: initialise the client process. */
    const val METHOD_INIT_PROCESS: String = "_Engine_|_init_process_"

    /** Server provider method: hand out a service binder by name. */
    const val METHOD_SERVER: String = "VM"

    /** Slot request key: the client config Parcelable. */
    const val KEY_CLIENT_CONFIG: String = "CortexEngine_client_config"

    /** Slot reply key: the client binder. */
    const val KEY_CLIENT_BINDER: String = "_Engine_|_client_"

    /** Server request key: requested service name. */
    const val KEY_SERVER_NAME: String = "_S_|_server_name_"

    /** Server reply key: the resolved binder. */
    const val KEY_SERVER_BINDER: String = "_S_|_server_"

    // Legacy aliases kept so in-process diagnostics keep compiling. They are
    // NOT used on the wire any more.
    const val METHOD_ATTACH: String = METHOD_INIT_PROCESS
    const val METHOD_RESOLVE: String = METHOD_SERVER
    const val KEY_SERVICE_NAME: String = KEY_SERVER_NAME
    const val KEY_SERVICE_BINDER: String = KEY_SERVER_BINDER

    const val KEY_CONTRACT_VERSION: String = "engine.contract.version"
    const val KEY_RESULT_CODE: String = "engine.v1.result_code"

    /**
     * Slot provider authority suffix. Matches the reference scheme
     * `%s.proxy_content_provider_%d`; only the host package differs.
     */
    const val PROXY_AUTHORITY_SUFFIX: String = ".proxy_content_provider_"

    fun proxyAuthority(hostPackage: String, slot: Int): String =
        hostPackage + PROXY_AUTHORITY_SUFFIX + slot

    /**
     * Server provider authority. The reference uses the provider's own class
     * name as the authority, so the Cortex equivalent is the same shape with
     * the Cortex package: `<pkg>.helper.SystemCallProvider`.
     */
    const val SYSTEM_CALL_AUTHORITY_SUFFIX: String = ".helper.SystemCallProvider"

    fun systemCallAuthority(hostPackage: String): String =
        hostPackage + SYSTEM_CALL_AUTHORITY_SUFFIX

    /** Intent extras handed to a stub activity by [GuestLauncher]. */
    const val EXTRA_GUEST_CLASS: String = "engine.extra.guest_class"
    const val EXTRA_GUEST_PACKAGE: String = "engine.extra.guest_package"
    const val EXTRA_GUEST_APK: String = "engine.extra.guest_apk"
    const val EXTRA_GUEST_DATA: String = "engine.extra.guest_data"
    const val EXTRA_GUEST_LIB: String = "engine.extra.guest_lib"
    const val EXTRA_SLOT_ID: String = "engine.extra.slot_id"

    const val RESULT_OK: Int = 0
    const val RESULT_VERSION_MISMATCH: Int = 1
    const val RESULT_SERVICE_NOT_FOUND: Int = 2
    const val RESULT_BAD_REQUEST: Int = 3
    const val RESULT_ATTACH_REJECTED: Int = 4
    const val RESULT_NATIVE_UNAVAILABLE: Int = 5
    const val RESULT_HOOKS_UNAVAILABLE: Int = 6
    const val RESULT_INSTRUMENTATION_UNAVAILABLE: Int = 7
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

    val ALL: List<String> = listOf(
        ACTIVITY_MANAGER,
        PACKAGE_MANAGER,
        STORAGE_MANAGER,
        USER_MANAGER,
        JOB_MANAGER,
        ACCOUNT_MANAGER,
        LOCATION_MANAGER,
        NOTIFICATION_MANAGER,
    )
}
