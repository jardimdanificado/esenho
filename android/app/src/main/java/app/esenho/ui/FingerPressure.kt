package app.esenho.ui

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** One direct-touch stroke. Use screen coordinates so zoom and snapping cannot change the speed. */
internal class FingerPressure(
    private val density: Float,
    private var x: Float,
    private var y: Float,
    private val start: Long,
    private var initialSize: Float,
    private var initialMajor: Float,
) {
    fun interface Sink {
        fun move(x: Float, y: Float, time: Long, pressure: Float, tilt: Int)
    }

    companion object {
        const val TIP = .05f
        private const val ENTRY_MS = 48f
        private const val HALF_SPEED = .85f // dp/ms at the midpoint of the pressure range
    }

    private var time = start
    private var filtered = .76f
    private var low = 1f
    private var high = 0f
    private var moves = 0
    private var lastPressure = TIP
    private var lastTilt = 0

    // DOWN and UP can report different defaults even on constant-pressure hardware.
    // Only use movement samples to decide whether the device senses pressure.
    private fun observePressure(value: Float) {
        if (!value.isFinite() || value <= .01f) return
        low = minOf(low, value)
        high = maxOf(high, value.coerceAtMost(1f))
    }

    // Size and touch major use different units. Compare each with its own baseline,
    // ignore small fluctuations, and never count the same contact change twice.
    private fun contactChange(value: Float, initial: Float): Float {
        if (!value.isFinite() || value <= 0f || !initial.isFinite() || initial <= 0f) return 0f
        val delta = value / initial - 1f
        return (delta - delta.coerceIn(-.06f, .06f)).coerceIn(-.25f, .25f)
    }

    /**
     * Hold one move so even a stationary UP can taper a segment with real length.
     * Never retain a MotionEvent or allocate a sample in the input loop.
     */
    fun move(
        nextX: Float, nextY: Float, nextTime: Long, pressure: Float, size: Float, major: Float,
        tilt: Int, sink: Sink,
    ) {
        if (moves > 0) sink.move(x, y, time, lastPressure, lastTilt)
        val dt = (nextTime - time).coerceAtLeast(0L)
        val speed = hypot(nextX - x, nextY - y) / density / dt.coerceAtLeast(1L)
        val ratio = speed / HALF_SPEED
        val velocityPressure = .26f + .70f / (1f + ratio * ratio)

        if (!initialSize.isFinite() || initialSize <= 0f) initialSize = size
        if (!initialMajor.isFinite() || initialMajor <= 0f) initialMajor = major
        val area = contactChange(size, initialSize)
        val axis = contactChange(major, initialMajor)
        val contact = if (abs(area) >= abs(axis)) area else axis
        val simulated = (velocityPressure + .4f * contact).coerceIn(TIP, 1f)

        // Constant readings (including 1.0) and sensor noise carry no weight.
        // Cross-fade to mostly real pressure once the observed span reaches .10.
        observePressure(pressure)
        val real = if (pressure.isFinite() && pressure > .01f) pressure.coerceAtMost(1f) else simulated
        val weight = .85f * ((high - low - .03f) / .07f).coerceIn(0f, 1f)
        val target = simulated + weight * (real - simulated)
        // Time-based smoothing stays consistent across touch sampling rates.
        // Respond faster to measured pressure than to velocity jitter.
        val tauMs = 26f - 18f * weight
        filtered += (target - filtered) * (1f - exp(-dt / tauMs))

        x = nextX
        y = nextY
        time = maxOf(time, nextTime)
        val entry = ((time - start) / ENTRY_MS).coerceIn(0f, 1f)
        lastPressure = TIP + entry * (filtered - TIP)
        lastTilt = tilt
        moves++
    }

    fun finish(upX: Float, upY: Float, upTime: Long, sink: Sink, includeUp: Boolean) {
        if (moves == 0) return
        // Keep the middle of a three-point stroke. Otherwise leave more pressure
        // at the last move if there's still room to taper on the way to UP.
        val remaining = hypot(upX - x, upY - y) / density
        val fraction = if (moves == 1) 1f else (.15f + remaining / 10f).coerceAtMost(1f)
        sink.move(x, y, time, TIP + (lastPressure - TIP) * fraction, lastTilt)
        if (includeUp && remaining > 0f) sink.move(upX, upY, upTime, TIP, lastTilt)
    }
}
