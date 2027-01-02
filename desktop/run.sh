#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ "${1:-}" == "--benchmark" ]]; then exec ./desktop/benchmark.sh "$@"; fi
if [[ -z "${JAVA_HOME:-}" ]]; then
  if [[ -d "$HOME/.local/share/esenho-android-tools/jdk17" ]]; then
    JAVA_HOME="$HOME/.local/share/esenho-android-tools/jdk17"
  else
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
  fi
fi
export JAVA_HOME
gradle_args=()
java_args=()
java_runner=()
for arg in "$@"; do
  case "$arg" in
    --smoke-test|--headless-ui-test|--ui-smoke-test|--stroke-ui-test|--shelf-test|--compact-bars-test|--stroke-menu-test|--node-insertion-test|--stroke-drag-benchmark)
      mkdir -p desktop/build
      exec 9>desktop/build/test-run.lock
      if ! flock -n 9; then
        printf '%s\n' 'A desktop test is already running in this checkout.' >&2
        exit 1
      fi
      gradle_args=(--no-daemon -Pkotlin.compiler.execution.strategy=in-process)
      java_args=(-Xmx1g -XX:+ExitOnOutOfMemoryError)
      java_runner=(timeout --signal=TERM --kill-after=10s 15m)
      break
      ;;
  esac
done
./android/gradlew -p desktop installDist --quiet "${gradle_args[@]}"
exec "${java_runner[@]}" "$JAVA_HOME/bin/java" "${java_args[@]}" -Djava.library.path=desktop/build/native -Desenho.version="$(node -p "require('./package.json').version")" -cp 'desktop/build/install/esenho-desktop/lib/*' app.esenho.desktop.MainKt "$@"
