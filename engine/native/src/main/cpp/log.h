#pragma once

// Minimal logging shim. The engine does not pull in any logging framework;
// these map directly onto android/util/Log so the same build target works on
// device without extra dependencies.

#ifdef __cplusplus
extern "C" {
#endif

#define LOG_TAG "Cortex.Native"

// log.h is included by every translation unit; keep the macros self-contained.
#include <android/log.h>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#ifdef __cplusplus
}
#endif
