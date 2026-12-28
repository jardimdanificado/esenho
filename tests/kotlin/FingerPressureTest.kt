package app.esenho.ui

import kotlin.math.abs

private class Trace(density: Float = 1f, size: Float = .2f, major: Float = 20f) : FingerPressure.Sink {
    val stroke = FingerPressure(density, 0f, 0f, 0L, size, major)
    val pressures = mutableListOf<Float>()
    val times = mutableListOf<Long>()

    override fun move(x: Float, y: Float, time: Long, pressure: Float, tilt: Int) {
        check(pressure.isFinite() && pressure in 0f..1f)
        pressures += pressure
        times += time
    }

    fun sample(time: Long, x: Float, raw: Float = 1f, size: Float = .2f, major: Float = 20f) {
        stroke.move(x, 0f, time, raw, size, major, 0, this)
    }
}

private fun line(speed: Float, density: Float = 1f, step: Int = 8, raw: Float = 1f,
                 size: Float = .2f, major: Float = 20f): List<Float> {
    val trace = Trace(density, size, major)
    for (t in step..240 step step) trace.sample(t.toLong(), t * speed * density, raw, size, major)
    trace.stroke.finish(240 * speed * density, 0f, 250L, trace, includeUp = true)
    return trace.pressures
}

fun main() {
    val normal = line(.5f)
    check(normal.size == 30)
    check(normal.first() in .08f..0.22f && normal.take(6).zipWithNext().all { (a, b) -> b > a })
    check(normal[5] in .70f..0.85f)
    check(normal.last() in FingerPressure.TIP..0.20f)
    check(line(.1f)[20] > normal[20] + .1f)
    check(line(2f)[20] < normal[20] - .3f)
    check(normal == line(.5f, density = 3f))
    check(normal == line(.5f, raw = .35f, size = .7f, major = 60f))
    check(normal == line(.5f, raw = Float.NaN, size = 0f, major = Float.NaN))
    val slowerRate = line(.5f, step = 16)
    for (i in 0 until slowerRate.lastIndex) check(abs(slowerRate[i] - normal[2 * i + 1]) < .001f)

    val varying = Trace()
    val noisy = Trace()
    val sizeOnly = Trace()
    val majorOnly = Trace()
    for (i in 1..30) {
        val time = i * 8L
        val x = i * 4f
        varying.sample(time, x, if (i in 8..16) .22f else .92f)
        noisy.sample(time, x, if (i % 2 == 0) .98f else 1f, size = .21f)
        sizeOnly.sample(time, x, size = if (i < 8) .2f else .3f)
        majorOnly.sample(time, x, major = if (i < 8) 20f else 10f)
    }
    check(varying.pressures[14] < .35f && varying.pressures[24] > .85f)
    check(noisy.pressures == normal.dropLast(1))
    check(sizeOnly.pressures.last() - normal[28] in .05f..0.101f)
    check(normal[28] - majorOnly.pressures.last() in .05f..0.101f)

    val abrupt = Trace()
    for (i in 1..12) abrupt.sample(i * 8L, i * 4f)
    abrupt.sample(104L, 72f)
    abrupt.sample(112L, 96f)
    check(abrupt.pressures[11] - abrupt.pressures[12] in .05f..0.18f)
    abrupt.sample(112L, 97f, Float.NaN)
    abrupt.stroke.finish(100f, 0f, 120L, abrupt, includeUp = true)
    check(abrupt.times.takeLast(3) == listOf(112L, 112L, 120L))
    check(abrupt.pressures.last() == FingerPressure.TIP)

    val guide = Trace()
    guide.sample(16L, 4f)
    check(guide.times.isEmpty())
    guide.stroke.finish(8f, 0f, 32L, guide, includeUp = false)
    check(guide.times == listOf(16L) && guide.pressures.single() > FingerPressure.TIP)
    val tap = Trace()
    tap.stroke.finish(0f, 0f, 16L, tap, includeUp = true)
    check(tap.times.isEmpty())
    println("Finger pressure tests passed")
}
