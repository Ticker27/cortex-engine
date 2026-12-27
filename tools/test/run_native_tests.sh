#!/usr/bin/env bash
# Builds and runs the host unit tests for the Cortex Engine C ABI core.
# Requires only a C++17 compiler (g++/clang++); no Android SDK, no CMake.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CXX="${CXX:-c++}"
OUT_DIR="${TMPDIR:-/tmp}/cortex-engine-native-tests.$$"
trap 'rm -rf "$OUT_DIR"' EXIT
mkdir -p "$OUT_DIR"

"$CXX" -std=c++17 -Wall -Wextra -Werror \
    -I "$ROOT/native/include" \
    "$ROOT/native/src/core/vortex_core.cpp" \
    "$ROOT/native/tests/unit/test_vortex_core.cpp" \
    -o "$OUT_DIR/vortex_core_tests"

"$OUT_DIR/vortex_core_tests"
