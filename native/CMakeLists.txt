cmake_minimum_required(VERSION 3.22.1)
project(cortex_engine LANGUAGES CXX)

# libvcore: the Native Core behind the stable C ABI in include/vortex/.
# Android builds add the JNI adapter (jni/vortex_jni.cpp); host builds add the
# unit-test executable instead. The same core sources compile in both cases.

add_library(vcore SHARED src/core/vortex_core.cpp)
target_include_directories(vcore PUBLIC ${CMAKE_CURRENT_SOURCE_DIR}/include)
target_compile_features(vcore PUBLIC cxx_std_17)
target_compile_options(vcore PRIVATE -Wall -Wextra)

if(ANDROID)
    target_sources(vcore PRIVATE jni/vortex_jni.cpp)
else()
    enable_testing()
    add_executable(vortex_core_tests tests/unit/test_vortex_core.cpp)
    target_link_libraries(vortex_core_tests PRIVATE vcore)
    add_test(NAME vortex_core_tests COMMAND vortex_core_tests)
endif()
