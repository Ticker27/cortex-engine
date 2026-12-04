package com.cortex.engine.api

/**
 * Which side of the sandbox the current process is running as.
 *
 * MAIN    — host UI process. Owns the Flutter surface, never runs guest code.
 * SERVER  — `:<engineProcessSuffix>` process. Owns every manager and the binder
 *           registry; the only place guest state is authoritative.
 * CLIENT  — `:<slotPrefix>N` process. One guest app at a time, driven by a
 *           [ClientConfig] handed over at attach time.
 */
enum class EngineRole {
    MAIN,
    SERVER,
    CLIENT,
}
