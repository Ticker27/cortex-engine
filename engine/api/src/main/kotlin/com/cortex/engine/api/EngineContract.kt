package com.cortex.engine.api

/**
 * Wire contract between the engine server process and every client process.
 *
 * Every value that crosses a process boundary lives here and nowhere else, so a
 * mismatched stub and core fail loudly on version, instead of silently returning
 * null binder and dying three screens later.
 */
object EngineContract {

    /** Bumped whenever a key name or payload layout changes. */
    const val VERSION: Int = 2

    /** Provider method: attach a freshly spawned client process to the engine. */
    const val METHOD_ATTACH: String = "engine.v1.attach"

    /** Provider method: resolve a service binder by name. */
    const val METHOD_RESOLVE: String = "engine.v1.resolve"

    /** Provider method: handshake / liveness probe. */
    const val METHOD_PING: String = "engine.v1.ping"

    const val KEY_CONTRACT_VERSION: String = "engine.contract.version"
    const val KEY_CLIENT_CONFIG: String = "engine.v1.client_config"
    const val KEY_CLIENT_BINDER: String = "engine.v1.client_binder"
    const val KEY_SERVICE_NAME: String = "engine.v1.service_name"
    const val KEY_SERVICE_BINDER: String = "engine.v1.service_binder"
    const val KEY_RESULT_CODE: String = "engine.v1.result_code"

    /**
     * Authority suffix of the per-slot provider that receives the attach payload.
     * Prefixed with the host applicationId so the engine can coexist with any
     * other app that used the same scheme (the reference app does).
     */
    const val PROXY_AUTHORITY_SUFFIX: String = ".proxy_provider_"

    fun proxyAuthority(hostPackage: String, slot: Int): String =
        hostPackage + PROXY_AUTHORITY_SUFFIX + slot

    const val SYSTEM_CALL_AUTHORITY_SUFFIX: String = ".engine.systemcall"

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
