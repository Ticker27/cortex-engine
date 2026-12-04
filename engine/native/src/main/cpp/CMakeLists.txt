cmake_minimum_required(VERSION 3.22)
project(snake_engine CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(snake_engine SHARED
        jni_bridge.cpp
        io_policy.cpp
        inline_hook.cpp)

target_include_directories(snake_engine PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

find_library(log-lib log)
target_link_libraries(snake_engine ${log-lib} dl)
