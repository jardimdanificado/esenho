package app.esenho.nativeengine

/** Pass a current reduced divisor only during camera motion. */
internal fun displayDivisor(viewScale: Float, maxSide: Int, cachedDivisor: Int = 0): Int {
    if (!viewScale.isFinite() || viewScale <= 0f || viewScale >= 0.5f) return 1
    // A small dead band around reduced-to-reduced transitions prevents pinch
    // jitter from repeatedly evicting and rebuilding the single preview.
    if (cachedDivisor > 1 && viewScale * cachedDivisor in 0.45f..1.1f) return cachedDivisor

    var divisor = 1
    while (viewScale * divisor < 0.5f && divisor < maxSide) divisor *= 2
    return divisor
}
