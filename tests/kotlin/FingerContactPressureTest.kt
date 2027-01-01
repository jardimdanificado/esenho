package app.esenho.ui

import kotlin.math.abs

private fun near(actual: Float, expected: Float) {
    check(abs(actual - expected) < 0.0001f) { "Expected ${expected}, got ${actual}" }
}

fun main() {
    val finger = FingerContactPressure()

    // Constant pressure and contact, including drivers that clear on lift.
    repeat(10) { near(finger.sample(1f, 0.12f, 40f, 36f), 0.55f) }
    near(finger.sample(0f, 0f, 0f, 0f, released = true), 0.55f)
    // A pressure change seen only on ACTION_UP is insufficient.
    near(finger.sample(0.2f, 0.12f, 40f, 36f, released = true), 0.55f)

    // A fixed size axis does not hide meaningful changes in the touch ellipse.
    finger.reset()
    val landing = finger.sample(1f, 0.12f, 32f, 24f)
    val firm = finger.sample(1f, 0.12f, 52f, 36f)
    val lifting = finger.sample(1f, 0.12f, 28f, 19f, released = true)
    near(landing, 0.55f)
    near(firm, 0.8f)
    check(lifting in 0.3f..<landing)
    near(finger.sample(0f, 0f, 0f, 0f, released = true), lifting)

    // A fixed ellipse does not hide meaningful changes in the size axis.
    finger.reset()
    near(finger.sample(1f, 0.12f, 40f, 36f), 0.55f)
    near(finger.sample(1f, 0.25f, 40f, 36f), 0.8f)
    near(finger.sample(1f, 0.12f, 40f, 36f, released = true), 0.55f)

    // A single diameter is usable, including when the other axis clears on lift.
    finger.reset()
    near(finger.sample(1f, 0f, 40f, 0f), 0.55f)
    near(finger.sample(1f, 0f, 60f, 0f), 0.8f)
    near(finger.sample(0f, 0f, 0f, 0f, released = true), 0.8f)
    finger.reset()
    finger.sample(1f, 0f, 40f, 30f)
    finger.sample(1f, 0f, 60f, 45f)
    val partialLift = finger.sample(0f, 0f, 40f, 0f, released = true)
    check(partialLift in 0.55f..<0.8f)

    // Credible reported pressure takes precedence. A cleared value preserves it.
    finger.reset()
    near(finger.sample(0.3f, 0f, 0f, 0f), 0.55f)
    near(finger.sample(0.8f, 0f, 0f, 0f), 0.8f)
    near(finger.sample(0.3f, 0f, 0f, 0f), 0.3f)
    near(finger.sample(0f, 0f, 0f, 0f, released = true), 0.3f)

    // When both vary, reported pressure and contact both influence the result.
    finger.reset()
    finger.sample(0.3f, 0.12f, 40f, 36f)
    near(finger.sample(0.6f, 0.25f, 40f, 36f), 0.65f)

    finger.reset()
    near(finger.sample(1f, 0.20f, 40f, 36f), 0.55f)
    near(finger.sample(0.98f, 0.205f, 40.4f, 35.9f), 0.55f)
    finger.reset()
    near(finger.sample(Float.NaN, -1f, Float.POSITIVE_INFINITY, 0f), 0.55f)
    near(finger.sample(1f, 0.2f, 40f, 36f), 0.55f)
    near(finger.sample(1f, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE), 0.8f)

    // Sensitivity scales variation around the neutral level; default is identity.
    finger.reset()
    finger.sensitivity = FingerContactPressure.DEFAULT_SENSITIVITY
    near(finger.sample(1f, 0.12f, 40f, 36f), 0.55f)
    check(finger.sample(1f, 0.25f, 40f, 36f) == 0.8f)

    finger.reset()
    finger.sensitivity = 0.25f
    near(finger.sample(1f, 0.12f, 40f, 36f), 0.55f)
    near(finger.sample(1f, 0.25f, 40f, 36f), 0.6125f)

    finger.reset()
    finger.sensitivity = 2.0f
    near(finger.sample(1f, 0.12f, 40f, 36f), 0.55f)
    near(finger.sample(1f, 0.25f, 40f, 36f), 1.0f)

    // Negative variation is scaled and clamped to 0..1.
    finger.reset()
    finger.sensitivity = 2.0f
    near(finger.sample(0.8f, 0f, 0f, 0f), 0.55f)
    near(finger.sample(0.1f, 0f, 0f, 0f), 0f)
    finger.reset()
    finger.sensitivity = 0.25f
    near(finger.sample(0.8f, 0f, 0f, 0f), 0.55f)
    near(finger.sample(0.1f, 0f, 0f, 0f), 0.4375f)

    // Sensitivity is clamped to the supported range.
    finger.sensitivity = 5f
    near(finger.sensitivity, 2.0f)
    finger.sensitivity = 0f
    near(finger.sensitivity, 0.25f)

    println("Finger contact pressure tests passed")
}
