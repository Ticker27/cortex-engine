#pragma once

#include <android/log.h>

#define CORTEX_TAG "CortexNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, CORTEX_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, CORTEX_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, CORTEX_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, CORTEX_TAG, __VA_ARGS__)
