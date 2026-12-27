package com.vortexion.host.engine

/**
 * Shared VORTEXION contract constants (Master Architecture §9).
 *
 * These values must stay in sync with native/include/vortex/vortex_types.h
 * and lib/features/engine/engine_client.dart; tools/audit.py enforces that.
 */
object VortexProtocol {
    const val PROTOCOL_VERSION = 1
    const val API_VERSION = 1

    /** VORTEX_CAP_ENGINE_LIFECYCLE | VORTEX_CAP_SESSION_LIFECYCLE | VORTEX_CAP_EVENT_CALLBACK */
    const val CAPABILITIES = 0b111
}

/** Error codes of the C ABI v1 (vortex_status_t). Published in docs/contracts. */
object VortexErrorCodes {
    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val INVALID_STATE = 2
    const val NOT_FOUND = 3
    const val ALREADY_EXISTS = 4
    const val CAPACITY_EXCEEDED = 5
    const val VERSION_MISMATCH = 6
    const val INTERNAL = 7
    const val NOT_INITIALIZED = 8

    fun name(code: Int): String = when (code) {
        OK -> "OK"
        INVALID_ARGUMENT -> "INVALID_ARGUMENT"
        INVALID_STATE -> "INVALID_STATE"
        NOT_FOUND -> "NOT_FOUND"
        ALREADY_EXISTS -> "ALREADY_EXISTS"
        CAPACITY_EXCEEDED -> "CAPACITY_EXCEEDED"
        VERSION_MISMATCH -> "VERSION_MISMATCH"
        INTERNAL -> "INTERNAL"
        NOT_INITIALIZED -> "NOT_INITIALIZED"
        else -> "UNKNOWN($code)"
    }
}
