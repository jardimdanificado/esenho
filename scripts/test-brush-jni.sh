#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/esenho-android-tools/jdk17}"
cmake -S desktop -B desktop/build/native -DCMAKE_BUILD_TYPE=Release
cmake --build desktop/build/native --target test_native_studio -j4
desktop/build/native/test_native_studio
"$JAVA_HOME/bin/javac" --release 17 -d bin tests/java/BrushJniTest.java
mapfile -t ids < <(node -p "require('./android/app/src/main/res/raw/esenho_native_metadata.json').brushes.map(b => b.id).join('\\n')")
"$JAVA_HOME/bin/java" -ea -Djava.library.path=desktop/build/native -cp bin app.esenho.nativeengine.EsenhoNativeBridge "${ids[@]}"
