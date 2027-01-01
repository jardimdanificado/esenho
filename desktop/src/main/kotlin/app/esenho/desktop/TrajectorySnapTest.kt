package app.esenho.desktop

import app.esenho.desktop.platform.Context
import app.esenho.ui.EsenhoCanvasView
import kotlin.math.abs

/** Same projection used by all pointer sources, including batched stylus history. */
internal fun trajectorySnapTest(context: Context) {
    val view = EsenhoCanvasView(context)
    val horizontal = floatArrayOf(10f, 20f, .5f, 0f, 110f, 20f, 1f, 8f)
    val vertical = floatArrayOf(50f, 60f, 1f, 0f, 50f, 90f, 1f, 8f)
    val point = floatArrayOf(35f, 24f)
    check(view.snapToTrajectory(point, listOf(horizontal), 18f))
    check(point.contentEquals(floatArrayOf(35f, 20f)))
    point[0] = 6f; point[1] = 23f
    check(view.snapToTrajectory(point, listOf(horizontal), 5f))
    check(point.contentEquals(floatArrayOf(10f, 20f)))
    point[0] = 35f; point[1] = 39f
    check(!view.snapToTrajectory(point, listOf(horizontal), 18f))
    check(point.contentEquals(floatArrayOf(35f, 39f)))
    point[0] = 53f; point[1] = 72f
    check(view.snapToTrajectory(point, listOf(horizontal, vertical), 18f))
    check(point.contentEquals(floatArrayOf(50f, 72f)))
    point[0] = 53f; point[1] = 72f
    check(!view.snapToTrajectory(point, listOf(horizontal, vertical), 18f / 10f))
    val diagonal = floatArrayOf(0f, 0f, 1f, 0f, 20f, 20f, 1f, 8f)
    point[0] = 8f; point[1] = 12f
    check(view.snapToTrajectory(point, listOf(diagonal), 18f))
    check(abs(point[0] - 10f) < .0001f && abs(point[1] - 10f) < .0001f)
    check(!view.snapToTrajectory(point, emptyList(), 18f))
    println("Trajectory snap: segments, endpoints, nearest path, zoom tolerance and empty layers OK")
}
