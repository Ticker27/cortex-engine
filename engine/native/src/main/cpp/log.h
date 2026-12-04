#pragma once

#include <android/log.h>

#define SNAKE_TAG "SnakeNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, SNAKE_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, SNAKE_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, SNAKE_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, SNAKE_TAG, __VA_ARGS__)
