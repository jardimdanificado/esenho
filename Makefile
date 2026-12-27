all: native

bin/quadro-svg bin/test_native_svg bin/test_dynamic_dirty bin/test_display_cache bin/test_symmetry_dirty bin/libesenho_brush.so bin/test_portable_brush_abi bin/test_brush_context bin/benchmark-rendering: src/plugins/brushes/parametric.c

# =========================================================================
# Native C Standalone Targets (Zero Browser Dependency)
# =========================================================================
NATIVE_CC ?= gcc
NATIVE_CFLAGS ?= -O3 -Wall -Wextra -Wno-missing-field-initializers -Wno-unused-parameter -Isrc/include -pthread -lm

bin/quadro-svg: src/quadro_svg_cli.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ src/quadro_svg_cli.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c -lm

bin/test_native_svg: tests/test_native_svg.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ tests/test_native_svg.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c -lm

bin/test_brush_dynamics: tests/test_brush_dynamics.c src/quadro_brush_dynamics.c src/include/quadro_brush_dynamics.h src/include/quadro_brush_realism.h
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ tests/test_brush_dynamics.c src/quadro_brush_dynamics.c -lm

bin/test_brush_realism: tests/test_brush_realism_state.c src/include/quadro_brush_realism.h
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ tests/test_brush_realism_state.c -lm

bin/test_brush_coverage: tests/test_brush_coverage.c src/include/quadro_brush_coverage.h
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ tests/test_brush_coverage.c

native: bin/quadro-svg bin/test_brush_dynamics bin/test_native_svg

bin/test_display_cache: tests/test_display_cache.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ $< src/quadro.c -lm

bin/test_dynamic_dirty: tests/test_dynamic_dirty.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ tests/test_dynamic_dirty.c src/quadro.c -lm

bin/test_symmetry_dirty: tests/test_symmetry_dirty.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ $< src/quadro.c -lm

bin/test_composite_parity: tests/test_composite_parity.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ tests/test_composite_parity.c src/quadro.c -lm

bin/libesenho_brush.so: src/esenho_brush_abi.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) -fPIC -shared $(NATIVE_CFLAGS) -o $@ src/esenho_brush_abi.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c -lm

bin/test_portable_brush_abi: tests/test_portable_brush_abi.c android/app/src/main/cpp/gen/brushes/brush_bristle_oil.c src/esenho_brush_abi.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -Isrc/plugins/brushes -o $@ tests/test_portable_brush_abi.c android/app/src/main/cpp/gen/brushes/brush_bristle_oil.c src/esenho_brush_abi.c src/svg/quadro_svg.c src/svg/quadro_font.c src/quadro.c -lm

bin/test_brush_context: tests/test_brush_context.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ $< src/quadro.c -lm

test-native: bin/test_display_cache bin/test_brush_context bin/test_dynamic_dirty bin/test_brush_dynamics bin/test_brush_coverage bin/test_brush_realism bin/test_native_svg bin/test_viewport_filter bin/test_tip_footprint bin/test_symmetry_dirty bin/test_portable_brush_abi bin/test_composite_parity
	./bin/test_brush_context
	./bin/test_viewport_filter
	./bin/test_tip_footprint
	./bin/test_display_cache
	./bin/test_dynamic_dirty
	./bin/test_symmetry_dirty
	./bin/test_composite_parity
	./bin/test_brush_dynamics
	./bin/test_brush_coverage
	./bin/test_brush_realism
	./bin/test_native_svg
	./bin/test_portable_brush_abi

bin/test_parametric_catalog: tests/test_parametric_catalog.c src/quadro.c src/plugins/brushes/parametric.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -DESENHO_NATIVE_MATERIALS -DESENHO_EXTERNAL_PARAMETRIC -Isrc/plugins/brushes -o $@ $< src/quadro.c android/app/src/main/cpp/gen/brushes/brush_parametric.c -lm

test-parametric: bin/test_parametric_catalog
	node tests/test_parametric_catalog.js

test-brush-jni:
	bash scripts/test-brush-jni.sh

test-brush-curves:
	bash scripts/test-brush-curves.sh
	node tests/test_saved_brush_curves.js

test-brush-dyn: bin/test_brush_dynamics
	./bin/test_brush_dynamics

# The Android app compiles its C core and brush/filter plugins through CMake.
# Gradle's preBuild already generates the native registry and metadata.
# Keep the daemon and Kotlin incremental compilation on for fast rebuilds;
# override APK_GRADLE_ARGS if a clean one-shot build is ever needed.
APK_GRADLE_ARGS :=

apk:
	@TOOLS_DIR="$$HOME/.local/share/esenho-android-tools"; \
	if [ -d "$$TOOLS_DIR/jdk17" ]; then export JAVA_HOME="$$TOOLS_DIR/jdk17"; fi; \
	if [ -d "$$TOOLS_DIR/android-sdk" ]; then export ANDROID_HOME="$$TOOLS_DIR/android-sdk"; export ANDROID_SDK_ROOT="$$ANDROID_HOME"; fi; \
	if [ -f "$$TOOLS_DIR/esenho-release.keystore" ] && [ -z "$$ANDROID_KEYSTORE_PATH" ]; then \
		export ANDROID_KEYSTORE_PATH="$$TOOLS_DIR/esenho-release.keystore"; \
		export ANDROID_KEYSTORE_PASSWORD="esenho123"; \
		export ANDROID_KEY_ALIAS="esenho"; \
		export ANDROID_KEY_PASSWORD="esenho123"; \
	fi; \
	export PATH="$$JAVA_HOME/bin:$$PATH"; \
	./android/gradlew -p android assembleRelease $(APK_GRADLE_ARGS) && \
	VERSION=$$(node -p "require('./package.json').version") && \
	cp android/app/build/outputs/apk/release/app-release.apk "esenho-v$${VERSION}.apk" && \
	echo "Built signed APK: esenho-v$${VERSION}.apk"

# Fast iteration build: debug (no R8) and arm64-v8a only.
# Use `make apk` for the full release with all ABIs.
apk-dev:
	@TOOLS_DIR="$$HOME/.local/share/esenho-android-tools"; \
	if [ -d "$$TOOLS_DIR/jdk17" ]; then export JAVA_HOME="$$TOOLS_DIR/jdk17"; fi; \
	if [ -d "$$TOOLS_DIR/android-sdk" ]; then export ANDROID_HOME="$$TOOLS_DIR/android-sdk"; export ANDROID_SDK_ROOT="$$ANDROID_HOME"; fi; \
	export PATH="$$JAVA_HOME/bin:$$PATH"; \
	./android/gradlew -p android assembleDebug -PesenhoAbis=arm64-v8a $(APK_GRADLE_ARGS) && \
	VERSION=$$(node -p "require('./package.json').version") && \
	cp android/app/build/outputs/apk/debug/app-debug.apk "esenho-v$${VERSION}-debug.apk" && \
	echo "Built debug APK: esenho-v$${VERSION}-debug.apk"

# Personal release: signed + R8 like `make apk`, but arm64-v8a only.
apk-meu:
	@TOOLS_DIR="$$HOME/.local/share/esenho-android-tools"; \
	if [ -d "$$TOOLS_DIR/jdk17" ]; then export JAVA_HOME="$$TOOLS_DIR/jdk17"; fi; \
	if [ -d "$$TOOLS_DIR/android-sdk" ]; then export ANDROID_HOME="$$TOOLS_DIR/android-sdk"; export ANDROID_SDK_ROOT="$$ANDROID_HOME"; fi; \
	if [ -f "$$TOOLS_DIR/esenho-release.keystore" ] && [ -z "$$ANDROID_KEYSTORE_PATH" ]; then \
		export ANDROID_KEYSTORE_PATH="$$TOOLS_DIR/esenho-release.keystore"; \
		export ANDROID_KEYSTORE_PASSWORD="esenho123"; \
		export ANDROID_KEY_ALIAS="esenho"; \
		export ANDROID_KEY_PASSWORD="esenho123"; \
	fi; \
	export PATH="$$JAVA_HOME/bin:$$PATH"; \
	./android/gradlew -p android assembleRelease -PesenhoAbis=arm64-v8a $(APK_GRADLE_ARGS) && \
	VERSION=$$(node -p "require('./package.json').version") && \
	cp android/app/build/outputs/apk/release/app-release.apk "esenho-v$${VERSION}-arm64.apk" && \
	echo "Built signed APK (arm64 only): esenho-v$${VERSION}-arm64.apk"

wasm-plugins:
	node scripts/build-wasm-plugins.js

linux:
	./desktop/package.sh

linux-bare:
	ESENHO_BUILTIN_PLUGINS=OFF ESENHO_WASM3=ON ./desktop/package.sh

apk-bare:
	@TOOLS_DIR="$$HOME/.local/share/esenho-android-tools"; \
	if [ -d "$$TOOLS_DIR/jdk17" ]; then export JAVA_HOME="$$TOOLS_DIR/jdk17"; fi; \
	if [ -d "$$TOOLS_DIR/android-sdk" ]; then export ANDROID_HOME="$$TOOLS_DIR/android-sdk"; export ANDROID_SDK_ROOT="$$ANDROID_HOME"; fi; \
	if [ -f "$$TOOLS_DIR/esenho-release.keystore" ] && [ -z "$$ANDROID_KEYSTORE_PATH" ]; then \
		export ANDROID_KEYSTORE_PATH="$$TOOLS_DIR/esenho-release.keystore"; \
		export ANDROID_KEYSTORE_PASSWORD="esenho123"; \
		export ANDROID_KEY_ALIAS="esenho"; \
		export ANDROID_KEY_PASSWORD="esenho123"; \
	fi; \
	export PATH="$$JAVA_HOME/bin:$$PATH"; \
	./android/gradlew -p android assembleRelease -PesenhoBuiltinPlugins=false -PesenhoWasm3=true $(APK_GRADLE_ARGS)

clean:
	rm -rf bin android/.gradle android/build android/app/build android/app/src/main/assets

.PHONY: all clean native test-native test-brush-dyn test-brush-curves test-brush-jni test-parametric apk apk-dev apk-meu apk-bare linux linux-bare wasm-plugins

bin/test_viewport_filter: tests/test_viewport_filter.c src/include/quadro_viewport_filter.h
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ $<

bin/test_tip_footprint: tests/test_tip_footprint.c src/include/quadro_brush_footprint.h
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ $< -lm

bin/benchmark-rendering: scripts/benchmark-rendering.c src/quadro.c $(wildcard src/include/*.h)
	mkdir -p bin
	$(NATIVE_CC) $(NATIVE_CFLAGS) -o $@ scripts/benchmark-rendering.c src/quadro.c -lm

benchmark-rendering: bin/benchmark-rendering
	./bin/benchmark-rendering

.PHONY: benchmark-rendering
