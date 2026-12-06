#!/usr/bin/env bash
# Host test runner for the NativeHookRuntime (app/src/main/cpp/nativehook/) and
# the desktop Dart hook's host-testable layers.
#
# Compiles and runs host tests outside Android. WeatherBoundedReadsTest needs
# Linux syscall definitions, and DockNativeArm64Test also needs an ARM64 host.
# The page-guard reader uses -DNHK_NO_PROC_MAPS on non-Linux hosts.
#
# Usage:
#   tests/run_host_native_tests.sh [libapp.so ...]
# Any libapp.so arguments are handed to the resolver/contract tests.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CPP="$ROOT/app/src/main/cpp"
OUT="${TMPDIR:-/tmp}/nativehook-host-tests"
mkdir -p "$OUT"

CXX="${CXX:-clang++}"
CXXFLAGS=(-std=c++20 -O2 -Wall -Wextra -Werror)
case "$(uname -s)" in
  Linux) ;;
  *) CXXFLAGS+=(-DNHK_NO_PROC_MAPS) ;;
esac

failures=0
passed=0
skipped=0

skip() {
  printf 'SKIP %s (%s)\n' "$1" "$2"
  skipped=$((skipped + 1))
}

# build <name> <source> [extra sources/compile flags...]
build() {
  local name="$1"; shift
  local source="$1"; shift
  if ! "$CXX" "${CXXFLAGS[@]}" -I"$CPP" "$@" "$source" -o "$OUT/$name" \
      >"$OUT/$name.build.log" 2>&1; then
    printf 'FAIL %s (compile; see %s/%s.build.log)\n' "$name" "$OUT" "$name"
    failures=$((failures + 1))
    return 1
  fi
  return 0
}

# run <name> [program args...]
run() {
  local name="$1"; shift
  if "$OUT/$name" "$@" >"$OUT/$name.log" 2>&1; then
    printf 'PASS %s\n' "$name"
    passed=$((passed + 1))
  else
    printf 'FAIL %s (see %s/%s.log)\n' "$name" "$OUT" "$name"
    failures=$((failures + 1))
  fi
}

# --- NativeHookRuntime core tests (no external fixtures). ---
for test in NativeHookElfTest NativeHookGotTest NativeHookBankTest \
            NativeHookCoreResolverTest NativeHookPageGuardTest NativeHookImageViewTest \
            NativeHookBoundedReadsTest; do
  build "$test" "$ROOT/tests/nativehook/$test.cpp" && run "$test"
done

build SafeModeGateTest "$ROOT/tests/nativehook/SafeModeGateTest.cpp" \
  "$CPP/nativehook/safe_mode.cpp" && run SafeModeGateTest

build NativeLogFacadeTest "$ROOT/tests/nativehook/NativeLogFacadeTest.cpp" \
  "$CPP/nativehook/native_log.cpp" && run NativeLogFacadeTest

# --- Desktop Dart hook layers. ---
build DockNativeRuntimeTest "$ROOT/tests/home-dock-window/DockNativeRuntimeTest.cpp" \
  && run DockNativeRuntimeTest
build DockNativeContainerTest "$ROOT/tests/home-dock-window/DockNativeContainerTest.cpp" \
  && run DockNativeContainerTest

# Resolver has standalone decoder assertions; the other two suites need an image.
if build DockNativeResolverTest "$ROOT/tests/home-dock-window/DockNativeResolverTest.cpp"; then
  run DockNativeResolverTest "$@"
  if [[ $# -eq 0 ]]; then skip 'DockNativeResolverTest image checks' 'no libapp.so fixture given'; fi
fi
if build NativeHookDartContractTest "$ROOT/tests/nativehook/NativeHookDartContractTest.cpp"; then
  if [[ $# -gt 0 ]]; then run NativeHookDartContractTest "$@"
  else skip NativeHookDartContractTest 'no libapp.so fixture given'; fi
fi
if build NativeHookFlutterImageTest "$ROOT/tests/nativehook/NativeHookFlutterImageTest.cpp"; then
  if [[ -n "${NHK_FLUTTER_LIB:-}" ]]; then run NativeHookFlutterImageTest "$NHK_FLUTTER_LIB"
  else skip NativeHookFlutterImageTest 'NHK_FLUTTER_LIB not set'; fi
fi

HOST_OS="$(uname -s)"
if [[ "$HOST_OS" == "Linux" ]]; then
  build WeatherBoundedReadsTest "$ROOT/tests/nativehook/WeatherBoundedReadsTest.cpp" \
    && run WeatherBoundedReadsTest
else
  skip WeatherBoundedReadsTest "needs Linux syscall definitions; host is $HOST_OS"
fi

# --- Assembly harness: needs Linux *and* an aarch64 host. ---
# The harness executes ARM64 instructions, so it cannot run under an x86_64
# runner: the OS check alone was not enough (ubuntu-latest is x86_64).
HOST_ARCH="$(uname -m)"
if [[ "$HOST_OS" == "Linux" && "$HOST_ARCH" == "aarch64" ]]; then
  build DockNativeArm64Test "$ROOT/tests/home-dock-window/DockNativeArm64Test.cpp" \
    "$ROOT/tests/home-dock-window/DockNativeArm64Harness.S" \
    "$ROOT/app/src/main/cpp/targets/home/dock_native_motion_arm64.S" \
    && run DockNativeArm64Test
else
  skip DockNativeArm64Test "needs Linux + aarch64; host is $HOST_OS/$HOST_ARCH"
fi

printf '\nHost native checks: %d passed, %d skipped, %d failed.\n' "$passed" "$skipped" "$failures"
exit "$failures"
