package app.esenho.ui

/** Only actual viewport changes arm a preview. A stationary hold must also settle. */
internal class CameraMotion {
    var active = false
        private set
    private var settleAtMs = 0L
    private var slowFilteredDraw = false

    fun moved(nowMs: Long) {
        active = true
        settleAtMs = nowMs + SETTLE_MS
    }

    fun remainingMs(nowMs: Long): Long = (settleAtMs - nowMs).coerceAtLeast(0L)

    fun finish() {
        active = false
        settleAtMs = 0L
        slowFilteredDraw = false
    }

    fun filterBitmap(scale: Float, rotated: Boolean): Boolean =
        scale < 1f && !(rotated && slowFilteredDraw)

    fun recordBitmapDraw(rotated: Boolean, filtered: Boolean, elapsedNs: Long) {
        // A filtered draw alone took about half a 60 Hz frame. Latch until
        // settle, otherwise fast and slow samples would alternate each frame.
        if (active && rotated && filtered && elapsedNs >= 8_000_000L) slowFilteredDraw = true
    }

    companion object {
        const val SETTLE_MS = 90L
    }
}
