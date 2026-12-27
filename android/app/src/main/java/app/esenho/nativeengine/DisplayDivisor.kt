package app.esenho.nativeengine

/** Pass a current reduced divisor only during camera motion. */
internal fun displayDivisor(
    viewScale: Float,
    maxSide: Int,
    cachedDivisor: Int = 0,
    moving: Boolean = false,
): Int {
    // Large documents get a lighter preview while the camera moves, then
    // settle back to the 2x supersampled rest divisor, which is unchanged.
    val threshold = if (moving && maxSide >= 2048) 1.0f else 0.5f
    if (!viewScale.isFinite() || viewScale <= 0f || viewScale >= threshold) return 1
    // A small dead band around reduced-to-reduced transitions prevents pinch
    // jitter from repeatedly evicting and rebuilding the single preview.
    if (cachedDivisor > 1 && viewScale * cachedDivisor in threshold * 0.9f..threshold * 2.2f) return cachedDivisor

    var divisor = 1
    while (viewScale * divisor < threshold && divisor < maxSide) divisor *= 2
    return divisor
}
