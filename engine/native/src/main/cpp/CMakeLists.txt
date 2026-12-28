cmake_minimum_required(VERSION 3.22)
project(cortex CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(cortex SHARED
        jni_bridge.cpp
        io_policy.cpp
        inline_hook.cpp
        syscall_hooks.cpp
        vcore_abi.cpp)

target_include_directories(cortex PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

find_library(log-lib log)
target_link_libraries(cortex ${log-lib} dl)
