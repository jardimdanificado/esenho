package app.esenho.desktop

import app.esenho.desktop.graphics.Bitmap
import app.esenho.nativeengine.*

/** Render a model/gesture preview without clearing the document's authoritative object log. */
internal fun trajectoryTestPreviewPixels(engine: EsenhoEngine, targets: List<VectorTrajectoryObject>): IntArray {
    engine.syncTrajectoryObjects()
    val layer = engine.activeLayerIndex
    val before = checkNotNull(EsenhoNativeBridge.nativeStrokeObjectsExport(layer))
    val scratch = EsenhoNativeBridge.nativeLayerAdd()
    check(scratch >= 0) { "Trajectory preview fixture: cannot create scratch layer" }
    val bitmap = Bitmap(engine.width, engine.height)
    try {
        EsenhoNativeBridge.nativeLayerSelect(scratch)
        targets.forEach { check(it.renderAppearancePreviewToLayer(engine)) { "Trajectory preview fixture: cannot render ${it.id}" } }
        check(EsenhoNativeBridge.nativeLayerGetBitmap(scratch, bitmap))
        return IntArray(engine.width * engine.height).also {
            bitmap.getPixels(it, 0, engine.width, 0, 0, engine.width, engine.height)
        }
    } finally {
        bitmap.recycle()
        EsenhoNativeBridge.nativeLayerSelect(layer)
        EsenhoNativeBridge.nativeLayerDelete(scratch)
        check(checkNotNull(EsenhoNativeBridge.nativeStrokeObjectsExport(layer)).contentEquals(before)) {
            "Trajectory preview fixture changed the document's object log or material checkpoint"
        }
    }
}
