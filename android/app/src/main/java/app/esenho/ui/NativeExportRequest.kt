package app.esenho.ui

import android.graphics.Bitmap

/** Shared payload for every native export path. */
data class NativeExportRequest(
    val format: Format,
    val bitmap: Bitmap? = null,
) {
    enum class Format { PNG, JPEG, WEBP }
}
