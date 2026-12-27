// Host unit tests for the Cortex Engine C ABI v1 core.
// No test framework: CHECK records failures and main() returns nonzero if any
// expectation fails, so tools/test/run_native_tests.sh has a reliable exit code.

#include "vortex/vortex_api.h"
#include "vortex/vortex_events.h"

#include <cstdint>
#include <cstdio>
#include <cstring>
#include <vector>

namespace {
int failures = 0;
int checks = 0;

#define CHECK(cond, msg)                                        \
    do {                                                        \
        ++checks;                                               \
        if (!(cond)) {                                          \
            ++failures;                                         \
            std::fprintf(stderr, "FAIL %s:%d: %s (%s)\n",       \
                         __FILE__, __LINE__, msg, #cond);       \
        }                                                       \
    } while (0)

std::vector<uint64_t> sequences;
std::vector<uint32_t> event_types;

void onEvent(const vortex_event_t* event, void* /*user_data*/) {
    sequences.push_back(event->sequence);
    event_types.push_back(event->event_type);
}

vortex_engine_config_t goodConfig(uint32_t max_sessions) {
    vortex_engine_config_t config{};
    config.struct_size = static_cast<uint32_t>(sizeof(config));
    config.api_version = VORTEX_API_VERSION;
    config.max_sessions = max_sessions;
    config.storage_quota_bytes = 0;
    return config;
}
}  // namespace

int main() {
    CHECK(vortex_api_version() == 1, "api version is 1");
    CHECK(vortex_protocol_version() == 1, "protocol version is 1");
    CHECK((vortex_capabilities() & VORTEX_CAP_ENGINE_LIFECYCLE) != 0,
          "engine lifecycle capability");
    CHECK(vortex_engine_create(nullptr) == VORTEX_ERROR_INVALID_ARGUMENT,
          "create with null out");
    vortex_engine_destroy(nullptr);  // must be a safe no-op

    vortex_engine_t* engine = nullptr;
    CHECK(vortex_engine_create(&engine) == VORTEX_OK && engine != nullptr,
          "engine create");
    vortex_engine_state_t engine_state = VORTEX_ENGINE_READY;
    CHECK(vortex_engine_get_state(engine, &engine_state) == VORTEX_OK,
          "get engine state");
    CHECK(engine_state == VORTEX_ENGINE_UNINITIALIZED, "starts UNINITIALIZED");

    vortex_session_t* early = nullptr;
    CHECK(vortex_session_create(engine, "early", &early) ==
              VORTEX_ERROR_NOT_INITIALIZED,
          "session before initialize is NOT_INITIALIZED");

    auto bad_version = goodConfig(16);
    bad_version.api_version = 99;
    CHECK(vortex_engine_initialize(engine, &bad_version) ==
              VORTEX_ERROR_VERSION_MISMATCH,
          "api version mismatch");
    auto bad_size = goodConfig(16);
    bad_size.struct_size = 1;
    CHECK(vortex_engine_initialize(engine, &bad_size) ==
              VORTEX_ERROR_INVALID_ARGUMENT,
          "config struct too small");
    CHECK(vortex_engine_initialize(engine, nullptr) ==
              VORTEX_ERROR_INVALID_ARGUMENT,
          "null config");

    CHECK(vortex_engine_set_event_callback(engine, onEvent, nullptr) == VORTEX_OK,
          "set event callback");
    auto config = goodConfig(2);  // small capacity to test the limit
    CHECK(vortex_engine_initialize(engine, &config) == VORTEX_OK, "initialize");
    CHECK(vortex_engine_get_state(engine, &engine_state) == VORTEX_OK &&
              engine_state == VORTEX_ENGINE_READY,
          "READY after initialize");
    CHECK(vortex_engine_initialize(engine, &config) ==
              VORTEX_ERROR_INVALID_STATE,
          "double initialize rejected");

    vortex_session_t* session = nullptr;
    CHECK(vortex_session_create(engine, "", &session) ==
              VORTEX_ERROR_INVALID_ARGUMENT,
          "empty session id rejected");
    CHECK(vortex_session_create(engine, "demo", &session) == VORTEX_OK &&
              session != nullptr,
          "session create");
    vortex_session_t* duplicate = nullptr;
    CHECK(vortex_session_create(engine, "demo", &duplicate) ==
              VORTEX_ERROR_ALREADY_EXISTS,
          "duplicate session id rejected");
    vortex_session_t* second = nullptr;
    CHECK(vortex_session_create(engine, "second", &second) == VORTEX_OK,
          "second session create");
    vortex_session_t* third = nullptr;
    CHECK(vortex_session_create(engine, "third", &third) ==
              VORTEX_ERROR_CAPACITY_EXCEEDED,
          "capacity limit enforced (max_sessions=2)");
    vortex_session_destroy(second);

    vortex_session_t* found = nullptr;
    CHECK(vortex_session_lookup(engine, "demo", &found) == VORTEX_OK &&
              found == session,
          "lookup returns the same handle");
    CHECK(vortex_session_lookup(engine, "missing", &found) ==
              VORTEX_ERROR_NOT_FOUND,
          "lookup missing id");

    char id_buffer[4];  // "demo" + NUL needs 5 bytes: too small on purpose
    CHECK(vortex_session_get_id(session, id_buffer, sizeof(id_buffer)) ==
              VORTEX_ERROR_INVALID_ARGUMENT,
          "id buffer too small rejected");
    char id_ok[16];
    CHECK(vortex_session_get_id(session, id_ok, sizeof(id_ok)) == VORTEX_OK &&
              std::strcmp(id_ok, "demo") == 0,
          "session id round-trips");

    vortex_session_state_t state = VORTEX_SESSION_FAILED;
    CHECK(vortex_session_get_state(session, &state) == VORTEX_OK &&
              state == VORTEX_SESSION_CREATED,
          "session starts CREATED");
    CHECK(vortex_session_pause(session) == VORTEX_ERROR_INVALID_STATE,
          "pause from CREATED rejected");
    CHECK(vortex_session_resume(session) == VORTEX_ERROR_INVALID_STATE,
          "resume from CREATED rejected");
    CHECK(vortex_session_start(session) == VORTEX_OK, "start");
    CHECK(vortex_session_get_state(session, &state) == VORTEX_OK &&
              state == VORTEX_SESSION_RUNNING,
          "RUNNING after start");
    CHECK(vortex_session_start(session) == VORTEX_ERROR_INVALID_STATE,
          "double start rejected");
    CHECK(vortex_session_resume(session) == VORTEX_ERROR_INVALID_STATE,
          "resume from RUNNING rejected");
    CHECK(vortex_session_pause(session) == VORTEX_OK, "pause");
    CHECK(vortex_session_get_state(session, &state) == VORTEX_OK &&
              state == VORTEX_SESSION_PAUSED,
          "PAUSED after pause");
    CHECK(vortex_session_resume(session) == VORTEX_OK, "resume");
    CHECK(vortex_session_stop(session) == VORTEX_OK, "stop");
    CHECK(vortex_session_get_state(session, &state) == VORTEX_OK &&
              state == VORTEX_SESSION_STOPPED,
          "STOPPED after stop");
    CHECK(vortex_session_stop(session) == VORTEX_ERROR_INVALID_STATE,
          "double stop rejected");
    CHECK(vortex_session_start(session) == VORTEX_ERROR_INVALID_STATE,
          "start from STOPPED rejected (destroy and recreate)");

    bool monotonic = !sequences.empty();
    for (size_t i = 1; i < sequences.size(); ++i) {
        monotonic = monotonic && sequences[i] > sequences[i - 1];
    }
    CHECK(monotonic, "event sequences strictly monotonic");
    CHECK(!event_types.empty() &&
              event_types[0] == VORTEX_EVENT_ENGINE_STATE_CHANGED,
          "first event is engine READY");

    vortex_session_destroy(session);
    vortex_session_destroy(nullptr);  // safe no-op
    CHECK(vortex_session_lookup(engine, "demo", &found) ==
              VORTEX_ERROR_NOT_FOUND,
          "destroyed session no longer found");

    CHECK(vortex_engine_shutdown(engine) == VORTEX_OK, "shutdown");
    CHECK(vortex_engine_get_state(engine, &engine_state) == VORTEX_OK &&
              engine_state == VORTEX_ENGINE_STOPPED,
          "STOPPED after shutdown");
    CHECK(vortex_engine_shutdown(engine) == VORTEX_OK, "shutdown idempotent");
    CHECK(vortex_session_create(engine, "late", &found) ==
              VORTEX_ERROR_NOT_INITIALIZED,
          "session after shutdown rejected");
    CHECK(vortex_engine_initialize(engine, &config) == VORTEX_OK,
          "re-initialize after shutdown");
    vortex_engine_destroy(engine);

    std::printf("vortex_core_tests: %d checks, %d failures\n", checks, failures);
    return failures == 0 ? 0 : 1;
}
