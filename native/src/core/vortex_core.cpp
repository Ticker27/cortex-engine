// Cortex Engine Native Core v1 skeleton (Master Architecture §8, Phase 04/05).
// Implements the C ABI in native/include/vortex/ with explicit state machines.
// Every invalid transition returns a deterministic error code; nothing fails
// silently and no success is faked.

#include "vortex/vortex_api.h"
#include "vortex/vortex_events.h"

#include <cstdint>
#include <cstring>
#include <map>
#include <mutex>
#include <string>

struct vortex_session {
    vortex_engine* owner = nullptr;
    std::string id;
    vortex_session_state_t state = VORTEX_SESSION_CREATED;
};

struct vortex_engine {
    std::mutex mutex;
    vortex_engine_state_t state = VORTEX_ENGINE_UNINITIALIZED;
    vortex_engine_config_t config{};
    std::map<std::string, vortex_session*> sessions;
    uint64_t next_sequence = 1;
    vortex_event_callback_t callback = nullptr;
    void* callback_user_data = nullptr;
};

namespace {

void emitLocked(vortex_engine* engine, uint32_t type, int32_t engine_state,
                int32_t session_state, const std::string& session_id) {
    if (engine->callback == nullptr) {
        return;
    }
    vortex_event_t event{};
    event.struct_size = static_cast<uint32_t>(sizeof(event));
    event.protocol_version = VORTEX_PROTOCOL_VERSION;
    event.sequence = engine->next_sequence++;
    event.request_id = 0;
    event.event_type = type;
    event.engine_state = engine_state;
    event.session_state = session_state;
    const size_t copy = session_id.size() < sizeof(event.session_id) - 1
                            ? session_id.size()
                            : sizeof(event.session_id) - 1;
    std::memcpy(event.session_id, session_id.data(), copy);
    event.session_id[copy] = '\0';
    engine->callback(&event, engine->callback_user_data);
}

vortex_status_t transitionSession(vortex_session* session,
                                  vortex_session_state_t from_a,
                                  vortex_session_state_t from_b,
                                  vortex_session_state_t to) {
    if (session == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    vortex_engine* engine = session->owner;
    std::lock_guard<std::mutex> lock(engine->mutex);
    if (session->state != from_a && session->state != from_b &&
        from_b != VORTEX_SESSION_FAILED) {
        return VORTEX_ERROR_INVALID_STATE;
    }
    // For single-source transitions from_b is passed equal to from_a.
    if (session->state != from_a && session->state != from_b) {
        return VORTEX_ERROR_INVALID_STATE;
    }
    session->state = to;
    emitLocked(engine, VORTEX_EVENT_SESSION_STATE_CHANGED,
               static_cast<int32_t>(engine->state),
               static_cast<int32_t>(to), session->id);
    return VORTEX_OK;
}

}  // namespace

uint32_t vortex_api_version(void) { return VORTEX_API_VERSION; }
uint32_t vortex_protocol_version(void) { return VORTEX_PROTOCOL_VERSION; }
uint32_t vortex_capabilities(void) {
    return VORTEX_CAP_ENGINE_LIFECYCLE | VORTEX_CAP_SESSION_LIFECYCLE |
           VORTEX_CAP_EVENT_CALLBACK;
}

vortex_status_t vortex_engine_create(vortex_engine_t** out_engine) {
    if (out_engine == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    *out_engine = new vortex_engine();
    return VORTEX_OK;
}

void vortex_engine_destroy(vortex_engine_t* engine) {
    if (engine == nullptr) {
        return;
    }
    for (auto& entry : engine->sessions) {
        delete entry.second;
    }
    delete engine;
}

vortex_status_t vortex_engine_initialize(vortex_engine_t* engine,
                                         const vortex_engine_config_t* config) {
    if (engine == nullptr || config == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    if (config->struct_size < sizeof(vortex_engine_config_t)) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    if (config->api_version != VORTEX_API_VERSION) {
        return VORTEX_ERROR_VERSION_MISMATCH;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    if (engine->state == VORTEX_ENGINE_READY ||
        engine->state == VORTEX_ENGINE_INITIALIZING) {
        return VORTEX_ERROR_INVALID_STATE;
    }
    engine->config = *config;
    if (engine->config.max_sessions == 0) {
        engine->config.max_sessions = VORTEX_DEFAULT_MAX_SESSIONS;
    }
    engine->state = VORTEX_ENGINE_INITIALIZING;
    engine->state = VORTEX_ENGINE_READY;
    emitLocked(engine, VORTEX_EVENT_ENGINE_STATE_CHANGED,
               static_cast<int32_t>(VORTEX_ENGINE_READY), -1, "");
    return VORTEX_OK;
}

vortex_status_t vortex_engine_shutdown(vortex_engine_t* engine) {
    if (engine == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    if (engine->state == VORTEX_ENGINE_STOPPED) {
        return VORTEX_OK;  // idempotent
    }
    if (engine->state != VORTEX_ENGINE_READY) {
        return VORTEX_ERROR_INVALID_STATE;
    }
    engine->state = VORTEX_ENGINE_STOPPING;
    for (auto& entry : engine->sessions) {
        entry.second->state = VORTEX_SESSION_STOPPED;
        emitLocked(engine, VORTEX_EVENT_SESSION_STATE_CHANGED,
                   static_cast<int32_t>(VORTEX_ENGINE_STOPPING),
                   static_cast<int32_t>(VORTEX_SESSION_STOPPED), entry.first);
    }
    engine->state = VORTEX_ENGINE_STOPPED;
    emitLocked(engine, VORTEX_EVENT_ENGINE_STATE_CHANGED,
               static_cast<int32_t>(VORTEX_ENGINE_STOPPED), -1, "");
    return VORTEX_OK;
}

vortex_status_t vortex_engine_get_state(const vortex_engine_t* engine,
                                        vortex_engine_state_t* out_state) {
    if (engine == nullptr || out_state == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    // mutex is mutable-by-convention here: engine is logically const but the
    // lock is not part of the observable state.
    auto* mutable_engine = const_cast<vortex_engine*>(engine);
    std::lock_guard<std::mutex> lock(mutable_engine->mutex);
    *out_state = engine->state;
    return VORTEX_OK;
}

vortex_status_t vortex_session_create(vortex_engine_t* engine,
                                      const char* session_id,
                                      vortex_session_t** out_session) {
    if (engine == nullptr || session_id == nullptr || out_session == nullptr ||
        session_id[0] == '\0') {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    *out_session = nullptr;
    std::lock_guard<std::mutex> lock(engine->mutex);
    if (engine->state == VORTEX_ENGINE_UNINITIALIZED ||
        engine->state == VORTEX_ENGINE_STOPPED) {
        return VORTEX_ERROR_NOT_INITIALIZED;
    }
    if (engine->state != VORTEX_ENGINE_READY) {
        return VORTEX_ERROR_INVALID_STATE;
    }
    const std::string id(session_id);
    if (engine->sessions.find(id) != engine->sessions.end()) {
        return VORTEX_ERROR_ALREADY_EXISTS;
    }
    if (engine->sessions.size() >= engine->config.max_sessions) {
        return VORTEX_ERROR_CAPACITY_EXCEEDED;
    }
    auto* session = new vortex_session();
    session->owner = engine;
    session->id = id;
    session->state = VORTEX_SESSION_CREATED;
    engine->sessions[id] = session;
    *out_session = session;
    emitLocked(engine, VORTEX_EVENT_SESSION_STATE_CHANGED,
               static_cast<int32_t>(engine->state),
               static_cast<int32_t>(VORTEX_SESSION_CREATED), id);
    return VORTEX_OK;
}

void vortex_session_destroy(vortex_session_t* session) {
    if (session == nullptr) {
        return;
    }
    vortex_engine* engine = session->owner;
    {
        std::lock_guard<std::mutex> lock(engine->mutex);
        engine->sessions.erase(session->id);
    }
    delete session;
}

vortex_status_t vortex_session_lookup(vortex_engine_t* engine,
                                      const char* session_id,
                                      vortex_session_t** out_session) {
    if (engine == nullptr || session_id == nullptr || out_session == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    auto it = engine->sessions.find(session_id);
    if (it == engine->sessions.end()) {
        return VORTEX_ERROR_NOT_FOUND;
    }
    *out_session = it->second;
    return VORTEX_OK;
}

vortex_status_t vortex_session_start(vortex_session_t* session) {
    return transitionSession(session, VORTEX_SESSION_CREATED,
                             VORTEX_SESSION_CREATED, VORTEX_SESSION_RUNNING);
}

vortex_status_t vortex_session_pause(vortex_session_t* session) {
    return transitionSession(session, VORTEX_SESSION_RUNNING,
                             VORTEX_SESSION_RUNNING, VORTEX_SESSION_PAUSED);
}

vortex_status_t vortex_session_resume(vortex_session_t* session) {
    return transitionSession(session, VORTEX_SESSION_PAUSED,
                             VORTEX_SESSION_PAUSED, VORTEX_SESSION_RUNNING);
}

vortex_status_t vortex_session_stop(vortex_session_t* session) {
    if (session == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    vortex_engine* engine = session->owner;
    std::lock_guard<std::mutex> lock(engine->mutex);
    if (session->state != VORTEX_SESSION_CREATED &&
        session->state != VORTEX_SESSION_RUNNING &&
        session->state != VORTEX_SESSION_PAUSED) {
        return VORTEX_ERROR_INVALID_STATE;
    }
    session->state = VORTEX_SESSION_STOPPED;
    emitLocked(engine, VORTEX_EVENT_SESSION_STATE_CHANGED,
               static_cast<int32_t>(engine->state),
               static_cast<int32_t>(VORTEX_SESSION_STOPPED), session->id);
    return VORTEX_OK;
}

vortex_status_t vortex_session_get_state(const vortex_session_t* session,
                                         vortex_session_state_t* out_state) {
    if (session == nullptr || out_state == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    vortex_engine* engine = session->owner;
    std::lock_guard<std::mutex> lock(engine->mutex);
    *out_state = session->state;
    return VORTEX_OK;
}

vortex_status_t vortex_session_get_id(const vortex_session_t* session,
                                      char* buffer, uint32_t buffer_size) {
    if (session == nullptr || buffer == nullptr || buffer_size == 0) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    vortex_engine* engine = session->owner;
    std::lock_guard<std::mutex> lock(engine->mutex);
    if (session->id.size() + 1 > buffer_size) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    std::memcpy(buffer, session->id.c_str(), session->id.size() + 1);
    return VORTEX_OK;
}

vortex_status_t vortex_engine_set_event_callback(
    vortex_engine_t* engine, vortex_event_callback_t callback, void* user_data) {
    if (engine == nullptr) {
        return VORTEX_ERROR_INVALID_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    engine->callback = callback;
    engine->callback_user_data = user_data;
    return VORTEX_OK;
}
