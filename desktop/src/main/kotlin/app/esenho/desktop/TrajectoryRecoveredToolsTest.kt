package app.esenho.desktop

import app.esenho.nativeengine.EsenhoEngine
import app.esenho.desktop.platform.Context

/** Shared desktop/headless entry point for the recovered production tool suites. */
internal fun trajectoryRecoveredToolsTest(context: Context) {
    trajectoryModelFeaturesTest()
    val suites: List<Pair<String, (EsenhoEngine) -> Unit>> = listOf(
        "behavior presets" to ::trajectoryBehaviorPresetTest,
        "brush restore" to ::trajectoryBrushRestoreTest,
        "daily commands" to ::trajectoryDailyActionsTest,
        "dynamics" to ::trajectoryDynamicsTest,
        "editing appearance" to ::trajectoryEditingPaintTest,
        "picking" to ::trajectoryPickingTest,
        "push" to ::trajectoryPushTest,
        "redraw" to ::trajectoryRedrawTest,
        "refinement" to ::trajectoryRefinementTest,
        "segment drag" to ::trajectorySegmentDragTest,
        "selection appearance" to ::trajectorySelectionAppearanceTest,
        "stroke fitting" to ::trajectoryStrokeTest,
        "topology" to ::trajectoryTopologyTest,
        "width profiles" to ::trajectoryWidthTest,
        "brush coverage" to ::trajectoryAllBrushesTest,
    )
    for ((name, suite) in suites) {
        println("Trajectory suite: $name")
        val engine = EsenhoEngine(context)
        engine.initEngine(128,96)
        suite(engine)
    }
}
