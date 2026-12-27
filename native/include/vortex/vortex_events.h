#pragma once

#include <stdint.h>

#include "vortex/vortex_types.h"

#ifdef __cplusplus
extern "C" {
#endif

/* Event envelope v1 (Master Architecture §10). Delivered synchronously on the
 * thread performing the transition; callback must not destroy the engine. */
typedef enum vortex_event_type {
    VORTEX_EVENT_ENGINE_STATE_CHANGED = 1,
    VORTEX_EVENT_SESSION_STATE_CHANGED = 2
} vortex_event_type_t;

typedef struct vortex_event {
    uint32_t struct_size;
    uint32_t protocol_version;
    uint64_t sequence;                 /* monotonic per engine, starts at 1 */
    uint64_t request_id;               /* 0 when not request-correlated */
    uint32_t event_type;               /* vortex_event_type_t */
    int32_t engine_state;              /* vortex_engine_state_t, -1 if n/a */
    int32_t session_state;             /* vortex_session_state_t, -1 if n/a */
    char session_id[64];               /* empty for engine events */
} vortex_event_t;

typedef void (*vortex_event_callback_t)(const vortex_event_t* event,
                                        void* user_data);

/* Passing NULL callback clears the current callback. */
vortex_status_t vortex_engine_set_event_callback(
    vortex_engine_t* engine, vortex_event_callback_t callback, void* user_data);

#ifdef __cplusplus
} /* extern "C" */
#endif
