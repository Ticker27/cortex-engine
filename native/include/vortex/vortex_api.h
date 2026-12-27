#pragma once

#include "vortex/vortex_types.h"

#ifdef __cplusplus
extern "C" {
#endif

uint32_t vortex_api_version(void);
uint32_t vortex_protocol_version(void);
uint32_t vortex_capabilities(void);

/* Creates an engine in VORTEX_ENGINE_UNINITIALIZED state.
 * On success *out_engine owns the handle until vortex_engine_destroy(). */
vortex_status_t vortex_engine_create(vortex_engine_t** out_engine);

/* Frees the engine and every session it owns. NULL is a no-op. */
void vortex_engine_destroy(vortex_engine_t* engine);

/* UNINITIALIZED/STOPPED/FAILED -> READY. READY -> INVALID_STATE.
 * api_version must equal VORTEX_API_VERSION. */
vortex_status_t vortex_engine_initialize(vortex_engine_t* engine,
                                         const vortex_engine_config_t* config);

/* READY -> STOPPED (all sessions become STOPPED, handles stay valid
 * until destroyed). STOPPED is idempotent OK. UNINITIALIZED is INVALID_STATE. */
vortex_status_t vortex_engine_shutdown(vortex_engine_t* engine);

vortex_status_t vortex_engine_get_state(const vortex_engine_t* engine,
                                        vortex_engine_state_t* out_state);

/* Creates a CREATED session. Requires engine READY.
 * Duplicate id -> ALREADY_EXISTS. At capacity -> CAPACITY_EXCEEDED. */
vortex_status_t vortex_session_create(vortex_engine_t* engine,
                                      const char* session_id,
                                      vortex_session_t** out_session);

/* Removes the session from its engine registry and frees the handle.
 * The caller must not use or re-destroy the handle afterwards. NULL ok. */
void vortex_session_destroy(vortex_session_t* session);

/* Finds a live session handle by id (borrowed; owned by the engine). */
vortex_status_t vortex_session_lookup(vortex_engine_t* engine,
                                      const char* session_id,
                                      vortex_session_t** out_session);

/* Transitions: start CREATED->RUNNING, pause RUNNING->PAUSED,
 * resume PAUSED->RUNNING, stop CREATED/RUNNING/PAUSED->STOPPED.
 * Any other source state returns VORTEX_ERROR_INVALID_STATE. */
vortex_status_t vortex_session_start(vortex_session_t* session);
vortex_status_t vortex_session_pause(vortex_session_t* session);
vortex_status_t vortex_session_resume(vortex_session_t* session);
vortex_status_t vortex_session_stop(vortex_session_t* session);

vortex_status_t vortex_session_get_state(const vortex_session_t* session,
                                         vortex_session_state_t* out_state);

/* Copies the session id. Buffer too small -> INVALID_ARGUMENT. */
vortex_status_t vortex_session_get_id(const vortex_session_t* session,
                                      char* buffer, uint32_t buffer_size);

#ifdef __cplusplus
} /* extern "C" */
#endif
