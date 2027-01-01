package app.esenho.desktop

import app.esenho.nativeengine.EsenhoEngine
import app.esenho.desktop.platform.Context

/** Shared desktop/headless entry point for the recovered production tool suites. */
internal fun strokeRecoveredToolsTest(context: Context) {
    strokeModelFeaturesTest()
    val suites: List<Pair<String, (EsenhoEngine) -> Unit>> = listOf(
        "behavior presets" to ::strokeBehaviorPresetTest,
        "brush restore" to ::strokeBrushRestoreTest,
        "daily commands" to ::strokeDailyActionsTest,
        "dynamics" to ::strokeInputDynamicsTest,
        "editing appearance" to ::strokeEditingPaintTest,
        "picking" to ::strokePickingTest,
        "push" to ::strokePushTest,
        "redraw" to ::strokeRedrawTest,
        "refinement" to ::strokeRefinementTest,
        "segment drag" to ::strokeSegmentDragTest,
        "selection appearance" to ::strokeSelectionAppearanceTest,
        "stroke fitting" to ::strokeSourceTest,
        "topology" to ::strokeTopologyTest,
        "width profiles" to ::strokeWidthTest,
        "brush coverage" to ::strokeAllBrushesTest,
    )
    for ((name, suite) in suites) {
        println("Stroke suite: $name")
        val engine = EsenhoEngine(context)
        engine.initEngine(128,96)
        suite(engine)
    }
}
