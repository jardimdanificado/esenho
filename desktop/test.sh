#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -z "${JAVA_HOME:-}" ]]; then
  if [[ -d "$HOME/.local/share/esenho-android-tools/jdk17" ]]; then
    JAVA_HOME="$HOME/.local/share/esenho-android-tools/jdk17"
  else
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
  fi
fi
export JAVA_HOME
TABLET_TEST="$(mktemp /tmp/esenho-tablet-test-XXXXXX)"
trap 'rm -f "$TABLET_TEST"' EXIT
cc -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" desktop/native/test_tablet_input.c -o "$TABLET_TEST" -lXi -lX11 -lpthread -lm
"$TABLET_TEST"
rm -f "$TABLET_TEST"
TEST_DIR="$(mktemp -d /tmp/esenho-desktop-test-XXXXXX)"
trap 'rm -rf "$TEST_DIR"' EXIT
export XDG_DATA_HOME="$TEST_DIR/data"
export XDG_CACHE_HOME="$TEST_DIR/cache"
JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Djava.awt.headless=true" ./desktop/run.sh --smoke-test
if [[ "${1:-}" == "--ui" ]]; then
  ./desktop/run.sh --ui-smoke-test
elif [[ "${1:-}" == "--headless-ui" ]]; then
  ./desktop/run.sh --headless-ui-test
elif [[ "${1:-}" == "--strokes" ]]; then
  ./desktop/run.sh --stroke-ui-test
fi
