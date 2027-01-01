package app.esenho.ui

import kotlin.math.abs
import kotlin.math.sqrt

/** Converts measured finger contact into brush pressure for one stroke. */
internal class FingerContactPressure {
    private val sizeRange = ContactRange(0.001f, 1f, 0.01f, 0.08f)
    // sqrt(major * minor) is the diameter of a circle of the same contact area.
    // Separate ranges let a device report just one axis without mixing units.
    private val ellipseRange = ContactRange(1f, 512f, 1f, 6f)
    private val majorRange = ContactRange(1f, 512f, 1f, 6f)
    private val minorRange = ContactRange(1f, 512f, 1f, 6f)
    private var pressureMin = Float.POSITIVE_INFINITY
    private var pressureMax = Float.NEGATIVE_INFINITY
    private var lastReportedPressure = MID_PRESSURE

    var sensitivity: Float = DEFAULT_SENSITIVITY
        set(value) {
            field = value.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
        }

    fun reset() {
        sizeRange.reset()
        ellipseRange.reset()
        majorRange.reset()
        minorRange.reset()
        pressureMin = Float.POSITIVE_INFINITY
        pressureMax = Float.NEGATIVE_INFINITY
        lastReportedPressure = MID_PRESSURE
    }

    fun sample(reported: Float, size: Float, major: Float, minor: Float, released: Boolean = false): Float {
        sizeRange.add(size)
        majorRange.add(major)
        minorRange.add(minor)
        // Android can clear the fields on lift. Keep the last measurement for
        // missing fields and use any smaller positive measurements it provides.
        val diameterDelta = if (majorRange.last.isFinite() && minorRange.last.isFinite()) {
            ellipseRange.add(sqrt(majorRange.last * minorRange.last))
            ellipseRange.delta
        } else if (majorRange.last.isFinite()) {
            majorRange.delta
        } else {
            minorRange.delta
        }

        val sizeDelta = sizeRange.delta
        val hasContactVariation = sizeDelta.isFinite() || diameterDelta.isFinite()
        val contactDelta = when {
            sizeDelta.isFinite() && diameterDelta.isFinite() -> (sizeDelta + diameterDelta) * 0.5f
            sizeDelta.isFinite() -> sizeDelta
            diameterDelta.isFinite() -> diameterDelta
            else -> 0f
        }
        val contactPressure = MID_PRESSURE + CONTACT_SWING * contactDelta

        if (reported.isFinite() && reported > MIN_VALID_PRESSURE) {
            val value = reported.coerceAtMost(1f)
            if (!released) {
                pressureMin = minOf(pressureMin, value)
                pressureMax = maxOf(pressureMax, value)
                lastReportedPressure = value
            } else if (pressureMax - pressureMin > PRESSURE_NOISE) {
                lastReportedPressure = value
            }
        }
        // Require variation while in contact before trusting reported pressure.
        val confidence = ((pressureMax - pressureMin - PRESSURE_NOISE) /
            (PRESSURE_FULL_CONFIDENCE - PRESSURE_NOISE)).coerceIn(0f, 1f)
        val weight = confidence * if (hasContactVariation) MAX_REPORTED_WEIGHT_WITH_CONTACT else 1f
        return scalePressure(contactPressure + weight * (lastReportedPressure - contactPressure))
    }

    private fun scalePressure(value: Float): Float {
        if (sensitivity == DEFAULT_SENSITIVITY) return value
        return (MID_PRESSURE + (value - MID_PRESSURE) * sensitivity).coerceIn(0f, 1f)
    }

    private class ContactRange(
        private val lower: Float,
        private val upper: Float,
        private val noise: Float,
        private val minSpan: Float,
    ) {
        private var start = Float.NaN
        private var min = Float.POSITIVE_INFINITY
        private var max = Float.NEGATIVE_INFINITY
        var last = Float.NaN
            private set

        val delta: Float
            get() {
                val range = max - min
                if (range <= noise) return Float.NaN
                // Anchor pressure at the first measurement and scale later
                // changes by the observed span. A minimum span limits the
                // effect of small changes and keeps the onset continuous.
                val span = maxOf(range, minSpan, start * RELATIVE_MIN_SPAN)
                val offset = last - start
                val signal = (abs(offset) - noise).coerceAtLeast(0f)
                return Math.copySign(signal / (span - noise), offset)
            }

        fun add(value: Float) {
            if (!value.isFinite() || value <= 0f) return
            last = value.coerceIn(lower, upper)
            if (start.isNaN()) start = last
            min = minOf(min, last)
            max = maxOf(max, last)
        }

        fun reset() {
            start = Float.NaN
            min = Float.POSITIVE_INFINITY
            max = Float.NEGATIVE_INFINITY
            last = Float.NaN
        }
    }

    companion object {
        const val MIN_SENSITIVITY = 0.25f
        const val MAX_SENSITIVITY = 2.0f
        const val DEFAULT_SENSITIVITY = 1f
        private const val MID_PRESSURE = 0.55f
        private const val CONTACT_SWING = 0.25f
        private const val RELATIVE_MIN_SPAN = 0.25f
        private const val MIN_VALID_PRESSURE = 0.01f
        private const val PRESSURE_NOISE = 0.04f
        private const val PRESSURE_FULL_CONFIDENCE = 0.18f
        private const val MAX_REPORTED_WEIGHT_WITH_CONTACT = 0.75f
    }
}
