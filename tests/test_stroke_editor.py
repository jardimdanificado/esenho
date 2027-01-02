#!/usr/bin/env python3
"""Compile/run the shared production stroke editor on the JVM without Compose.

Uses the same desktop graphics/platform adapters as the desktop app. Kotlin and
org.json are resolved from the project's existing Gradle/Android Studio caches.
If org.json is unavailable, a test-only facade uses cached Gson for JSON parsing;
this is announced explicitly. No editor, geometry, persistence or replay code is
substituted. This runner never downloads dependencies.
Each suite gets a fresh JVM, native engine, preferences, and project directory.
"""
import argparse
from contextlib import nullcontext
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parent.parent
TESTS = ROOT / "desktop/src/main/kotlin/app/esenho/desktop"
SUITES = {
    "selected-brush": ("SelectedBrushEditTest.kt", "selectedBrushEditTest(engine)"),
    "replay-export": ("ReplayExportTest.kt", "replayExportTest(engine)"),
    "project-pixels": ("ProjectPixelsTest.kt", "projectPixelsTest(engine)"),
    "models": ("StrokeModelFeaturesTest.kt", "strokeModelFeaturesTest()"),
    "migration": ("StrokeMigrationTest.kt", "strokeMigrationTest(engine)"),
    "stroke-objects": ("StrokeObjectsTest.kt", "strokeObjectsTest(engine)"),
    "behavior-presets": ("StrokeBehaviorPresetTest.kt", "strokeBehaviorPresetTest(engine)"),
    "brush-restore": ("StrokeBrushRestoreTest.kt", "strokeBrushRestoreTest(engine)"),
    "daily-commands": ("StrokeDailyActionsTest.kt", "strokeDailyActionsTest(engine)"),
    "dynamics": ("StrokeInputDynamicsTest.kt", "strokeInputDynamicsTest(engine)"),
    "editing": ("StrokeEditingPaintTest.kt", "strokeEditingPaintTest(engine)"),
    "picking": ("StrokePickingTest.kt", "strokePickingTest(engine)"),
    "push": ("StrokePushTest.kt", "strokePushTest(engine)"),
    "redraw": ("StrokeRedrawTest.kt", "strokeRedrawTest(engine)"),
    "refinement": ("StrokeRefinementTest.kt", "strokeRefinementTest(engine)"),
    "segment-drag": ("StrokeSegmentDragTest.kt", "strokeSegmentDragTest(engine)"),
    "selection": ("StrokeSelectionAppearanceTest.kt", "strokeSelectionAppearanceTest(engine)"),
    "stroke-fitting": ("StrokeSourceTest.kt", "strokeSourceTest(engine)"),
    "topology": ("StrokeTopologyTest.kt", "strokeTopologyTest(engine)"),
    "width": ("StrokeWidthTest.kt", "strokeWidthTest(engine)"),
    "brush-coverage": ("StrokeAllBrushesTest.kt", "strokeAllBrushesTest(engine)"),
}


def run(command, **kwargs):
    return subprocess.run(list(map(str, command)), cwd=ROOT, check=True, **kwargs)


def adapt(source):
    text = source.read_text()
    text = text.replace('System.loadLibrary("esenho_core")', 'app.esenho.desktop.NativeLibraries.load("esenho_core")')
    text = text.replace('System.loadLibrary("esenho_script")', 'app.esenho.desktop.NativeLibraries.load("esenho_script")')
    text = text.replace('path.startsWith("content://")', '(path.startsWith("content://") || path.startsWith("file:"))')
    text = text.replace("VectorFont.", "app.esenho.desktop.graphics.VectorFont.")
    for namespace in ("graphics", "content", "net", "os", "util", "widget", "view"):
        replacement = "graphics" if namespace == "graphics" else "platform"
        text = text.replace("android." + namespace, "app.esenho.desktop." + replacement)
    return text.replace("import androidx.annotation.Keep", "import app.esenho.desktop.platform.Keep")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--suite", action="append", choices=SUITES)
    parser.add_argument("--compile-only", action="store_true")
    parser.add_argument("--build-dir", type=Path, help="Keep compiler output for iterative local verification")
    parser.add_argument("--run-only", action="store_true", help="Use an existing --build-dir without recompiling")
    args = parser.parse_args()
    home = Path.home()
    cache = Path(os.environ.get("GRADLE_USER_HOME", home / ".gradle")) / "caches/modules-2/files-2.1"
    java_home = Path(os.environ["JAVA_HOME"]) if os.environ.get("JAVA_HOME") else next((p for p in (
        home / ".local/share/esenho-android-tools/jdk17", home / ".local/share/android-studio/jbr"
    ) if (p / "bin/javac").exists()), None)
    if java_home is None:
        javac = shutil.which("javac")
        if not javac:
            raise SystemExit("Stroke editor tests require JDK 17 (set JAVA_HOME).")
        java_home = Path(javac).resolve().parent.parent
    compiler = []
    for dep in ("org.jetbrains.kotlin/kotlin-compiler-embeddable/1.9.24", "org.jetbrains.kotlin/kotlin-stdlib/1.9.24",
                "org.jetbrains.kotlin/kotlin-script-runtime/1.9.24", "org.jetbrains.kotlin/kotlin-reflect/1.6.10",
                "org.jetbrains.intellij.deps/trove4j", "org.jetbrains/annotations/13.0"):
        jars = sorted((cache / dep).rglob("*.jar"))
        if not jars:
            raise SystemExit("Missing cached Kotlin compiler dependency: " + dep + "; run the desktop Gradle dependency setup first.")
        compiler.extend(jars)
    json_jars = sorted((cache / "org.json/json").rglob("*.jar"))
    json_jar = json_jars[-1] if json_jars else home / ".local/share/android-studio/plugins/design-tools/lib/layoutlib.jar"
    json_adapter = not json_jar.exists()
    if json_adapter:
        gson_jars = sorted((cache / "com.google.code.gson/gson").rglob("*.jar"))
        if not gson_jars:
            raise SystemExit("Missing org.json/Gson runtime; resolve the desktop Gradle dependencies first.")
        json_jar = gson_jars[-1]
        print("Using test-only org.json API adapter backed by Gson; production Kotlin/C sources are unchanged", flush=True)
    if args.run_only and not args.build_dir:
        parser.error("--run-only requires --build-dir")
    if args.build_dir: args.build_dir.mkdir(parents=True,exist_ok=True)
    with nullcontext(str(args.build_dir)) if args.build_dir else tempfile.TemporaryDirectory(prefix="esenho-stroke-editor-") as temp:
        output = Path(temp); src = output / "src"; src.mkdir(exist_ok=True); classes = output / "classes"; classes.mkdir(exist_ok=True)
        for source in (ROOT / "android/app/src/main/java/app/esenho/nativeengine").iterdir():
            if source.suffix in (".kt", ".java") and source.name != "VectorFont.kt":
                (src / source.name).write_text(adapt(source))
        for source in (ROOT / "android/app/src/main/java/app/esenho/scripting").iterdir():
            if source.suffix in (".kt", ".java"):
                (src / source.name).write_text(adapt(source))
        for source in (TESTS / "graphics").glob("*.kt"):
            text = source.read_text()
            if source.name == "Bitmap.kt":
                text = text.replace("import androidx.compose.ui.graphics.toComposeImageBitmap", "")
                text = text.replace("fun Bitmap.asImageBitmap() = toImage().toComposeImageBitmap()", "")
            if source.name == "Geometry.kt": text = text[:text.index("fun Path.asComposePath()")]
            if source.name == "Canvas.kt": text = text[:text.index("fun drawComposeText(")]
            (src / source.name).write_text(text)
        text = (TESTS / "platform/Platform.kt").read_text()
        text = text[:text.index("class Toast private")].replace("import androidx.compose.runtime.*", "")
        (src / "Platform.kt").write_text(text)
        shutil.copy(TESTS / "NativeLibraries.kt", src / "NativeLibraries.kt")
        resource_stub = ROOT / "desktop/src/main/kotlin/app/esenho/R.kt"
        shutil.copy(resource_stub, src / "R.kt")
        for file, _ in SUITES.values(): shutil.copy(TESTS / file, src / file)
        shutil.copy(TESTS / "StrokeTestSupport.kt", src / "StrokeTestSupport.kt")
        version = json.loads((ROOT / "package.json").read_text())["version"]
        branches = "\n".join('        "' + name + '" -> ' + call for name, (_, call) in SUITES.items())
        (src / "Main.kt").write_text('''package app.esenho.desktop
object BuildVersion { const val VERSION = "''' + version + '''" }
fun main(args: Array<String>) {
    val suite = args.single()
    try {
        val engine=app.esenho.nativeengine.EsenhoEngine(app.esenho.desktop.platform.Context(), 128, 96)
        engine.initEngine(128,96)
        when(suite) {
''' + branches + '''
            else -> error("Unknown stroke suite: $suite")
        }
    } catch (failure: Throwable) {
        val test = failure.stackTrace.firstOrNull { it.fileName?.endsWith("Test.kt") == true }
        throw AssertionError("Stroke editor suite '$suite' failed at ${test ?: "initialization"}: ${failure.message}", failure)
    }
}
''')
        classpath = os.pathsep.join(map(str, [classes, json_jar, *compiler]))
        adapter_sources = list((ROOT / "tests/java/org/json").glob("*.java")) if json_adapter else []
        if not args.run_only:
            run([java_home / "bin/javac", "-encoding", "UTF-8", "-classpath", classpath, "-d", classes, *src.glob("*.java"), *adapter_sources])
            print("Compiling shared stroke editor and model/controller integration tests", flush=True)
            run([java_home / "bin/java", "-Xmx1g", "-cp", os.pathsep.join(map(str, compiler)),
                 "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-nowarn", "-jvm-target", "17", "-no-stdlib", "-no-reflect",
                 "-classpath", classpath, "-d", classes, *src.glob("*.kt")])
        if args.compile_only: return
        for name in args.suite or SUITES:
            file, call = SUITES[name]
            print(f"Stroke editor suite: {name} ({file}: {call})", flush=True)
            with tempfile.TemporaryDirectory(prefix=name + "-", dir=output) as state:
                env = os.environ | {"XDG_DATA_HOME": str(Path(state) / "data"), "XDG_CACHE_HOME": str(Path(state) / "cache")}
                try:
                    run([java_home / "bin/java", "-ea", "-Xmx768m", "-Djava.awt.headless=true",
                         "-Djava.library.path=" + str(ROOT / "desktop/build/native"), "-cp",
                         classpath + os.pathsep + str(ROOT / "android/app/src/main/res/raw"),
                         "app.esenho.desktop.MainKt", name], env=env, timeout=240)
                except subprocess.CalledProcessError as error:
                    raise SystemExit(f"FAILED stroke editor suite: {name} ({file}: {call}): exit {error.returncode}") from error
                except subprocess.TimeoutExpired as error:
                    raise SystemExit(f"FAILED stroke editor suite: {name} ({file}: {call}): timed out after {error.timeout}s") from error
        print("Shared stroke editor tests passed", flush=True)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(error.returncode)
