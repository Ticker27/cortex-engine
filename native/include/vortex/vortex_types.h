#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* Cortex Engine C ABI contract v1. See docs/contracts/README.md.
 * Only fixed-width types and opaque handles cross this boundary;
 * no C++ types, STL containers, or exceptions are exposed. */

#define VORTEX_API_VERSION 1u
#define VORTEX_PROTOCOL_VERSION 1u
#define VORTEX_DEFAULT_MAX_SESSIONS 16u

typedef struct vortex_engine vortex_engine_t;
typedef struct vortex_session vortex_session_t;

typedef enum vortex_status {
    VORTEX_OK = 0,
    VORTEX_ERROR_INVALID_ARGUMENT = 1,
    VORTEX_ERROR_INVALID_STATE = 2,
    VORTEX_ERROR_NOT_FOUND = 3,
    VORTEX_ERROR_ALREADY_EXISTS = 4,
    VORTEX_ERROR_CAPACITY_EXCEEDED = 5,
    VORTEX_ERROR_VERSION_MISMATCH = 6,
    VORTEX_ERROR_INTERNAL = 7,
    VORTEX_ERROR_NOT_INITIALIZED = 8
} vortex_status_t;

typedef enum vortex_engine_state {
    VORTEX_ENGINE_UNINITIALIZED = 0,
    VORTEX_ENGINE_INITIALIZING = 1,
    VORTEX_ENGINE_READY = 2,
    VORTEX_ENGINE_STOPPING = 3,
    VORTEX_ENGINE_STOPPED = 4,
    VORTEX_ENGINE_FAILED = 5
} vortex_engine_state_t;

typedef enum vortex_session_state {
    VORTEX_SESSION_CREATED = 0,
    VORTEX_SESSION_STARTING = 1,
    VORTEX_SESSION_RUNNING = 2,
    VORTEX_SESSION_PAUSING = 3,
    VORTEX_SESSION_PAUSED = 4,
    VORTEX_SESSION_RESUMING = 5,
    VORTEX_SESSION_STOPPING = 6,
    VORTEX_SESSION_STOPPED = 7,
    VORTEX_SESSION_FAILED = 8
} vortex_session_state_t;

/* Capability bits returned by vortex_capabilities(). */
#define VORTEX_CAP_ENGINE_LIFECYCLE (1u << 0)
#define VORTEX_CAP_SESSION_LIFECYCLE (1u << 1)
#define VORTEX_CAP_EVENT_CALLBACK (1u << 2)

/* Extensible config: callers must set struct_size = sizeof(...). */
typedef struct vortex_engine_config {
    uint32_t struct_size;
    uint32_t api_version;
    uint32_t max_sessions;          /* 0 selects VORTEX_DEFAULT_MAX_SESSIONS */
    uint64_t storage_quota_bytes;   /* 0 means "not yet enforced" in v1 skeleton */
} vortex_engine_config_t;

#ifdef __cplusplus
} /* extern "C" */
#endif
