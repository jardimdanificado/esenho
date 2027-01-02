package app.esenho.nativeengine

import android.graphics.Bitmap

/**
 * Direct JNI bindings for the C Quadro drawing, layers, filters, and procedural brushes.
 */
object EsenhoNativeBridge {
    init {
        System.loadLibrary("esenho_core")
    }

    external fun nativeInit(width: Int, height: Int)
    external fun nativeSetSurface(surface: Int)
    external fun nativeResize(width: Int, height: Int)
    external fun nativeBeginLayerUpdate()
    external fun nativeEndLayerUpdate()
    external fun nativeSetStrokeReplay(enabled: Boolean)
    external fun nativeStrokeRecordingIdentity(identity: String?)
    external fun nativeStrokeObjectsExport(layer: Int): ByteArray?
    external fun nativeStrokeMigrationDefaults(color: Int)
    external fun nativeStrokeObjectsImport(layer: Int, data: ByteArray): Boolean
    external fun nativeStrokeObjectsEnable(enabled: Boolean)
    external fun nativeStrokeObjectsOverflowed(): Boolean
    external fun nativeStrokeObjectsList(layer: Int): String
    external fun nativeStrokeObjectModify(index: Int, action: Int, a: Float, b: Float, color: Int): Int
    external fun nativeStrokeObjectEdit(index: Int, remove: Boolean, dx: Float, dy: Float): Boolean
    external fun nativeStrokeObjectSamples(index: Int): FloatArray?
    external fun nativeStrokePathAdd(layer: Int, path: FloatArray, replaceIndex: Int, times: FloatArray?, color: Int): Int
    external fun nativeStrokeLegacyData(index: Int): String?
    external fun nativeStrokeObjectVisibleSet(index: Int, visible: Boolean): Boolean
    external fun nativeStrokeObjectAppearance(index: Int): String?
    external fun nativeStrokeObjectMetadata(index: Int): String?
    external fun nativeStrokeObjectMetadataSet(index: Int, id: String, json: String): Boolean
    external fun nativeStrokeRegionSet(index: Int, points: FloatArray, ends: IntArray, evenOdd: Boolean,
        operation: Int, color: Int, filterId: String?, p1: Int, p2: Int): Boolean
    external fun nativeStrokePathSet(index: Int, path: FloatArray): Boolean
    external fun nativeStrokePaintSet(index: Int, points: FloatArray, changes: IntArray, color: Int,
        seed: Int, surface: Int, eraser: Boolean): Boolean

    external fun nativeReplayExportCount(): Int
    external fun nativeReplayExportFrame(bitmap: Bitmap, percent: Int, prefix: Int): Boolean
    external fun nativeStrokeReplayMillis(): Double
    external fun nativeStrokeExt(
        state: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        color: Int,
        eraser: Int,
        pressure: Int,
        tiltX: Int,
        tiltY: Int
    )

    // Native C Memory Undo / Redo
    external fun nativeSetHistoryLimits(steps: Int, maxBytes: Long): Int
    external fun nativePushUndo(): Long
    external fun nativePeekUndoToken(): Long
    external fun nativePeekRedoToken(): Long
    external fun nativeUndo(): Long
    external fun nativeRedo(): Long
    external fun nativeCanUndo(): Boolean
    external fun nativeCanRedo(): Boolean
    external fun nativeCancelStroke()
    external fun nativeCompactUndoToRect(token: Long, x0: Int, y0: Int, x1: Int, y1: Int): Boolean
    external fun nativeStrokeDirtyRect(): IntArray?

    external fun nativeStrokeAsset(key: String, texture: Boolean): Int
    external fun nativeStrokeRender(bitmap: Bitmap, color: Int, seed: Int, surface: Int,
        brushId: String, jsSource: String?, jsParams: String?, jsSpacing: Float, jsParamNames: Array<String>,
        points: FloatArray, changes: IntArray, applyX: Int, applyY: Int, clip: Boolean,
        replace: Boolean, clipMask: Bitmap?, eraser: Boolean, brushType: Int): Boolean
    external fun nativeApplyStrokeFill(bitmap: Bitmap, color: Int, x: Int, y: Int): Boolean

    // Brush Selection & Dynamic Parameters
    external fun nativeGetBrushCount(): Int
    external fun nativeBrushPreview(color: Int): IntArray?
    external fun nativeJsBrushBegin(source: ByteArray, params: ByteArray, spacing: Float): ByteArray?
    external fun nativeJsBrushSegment(phase: Int, x: Float, y: Float, pressure: Float, tiltX: Int, tiltY: Int,
        color: Int, eraser: Boolean): ByteArray?
    external fun nativeJsBrushCancel()
    external fun nativeJsBrushSetParam(name: String?, value: Int)
    external fun nativeJsBrushPreview(source: ByteArray, params: ByteArray, pixels: IntArray): ByteArray?
    external fun nativeGetBrushInfo(idx: Int): String
    external fun nativeSelectBrush(brushId: String?): Boolean
    external fun nativeSetBrushParam(paramIdx: Int, value: Int)
    external fun nativeBrushSetSize(size: Float)
    external fun nativeBrushSetPressureMap(min: Int, max: Int, curve: Int, gamma: Float)
    external fun nativeBrushSetProceduralSpacing(spacing: Float)
    external fun nativeBrushSetProceduralOpacity(opacity: Float)
    external fun nativeBrushSetSymmetry(mode: Int)

    // Classic brush params
    external fun nativeBrushSetParam(paramId: Int, value: Int)
    external fun nativeBrushSetType(type: Int)
    external fun nativeBrushSetShape(shape: Int)
    external fun nativeSelectShape(shapeName: String?): Int
    external fun nativeSelectTexture(textureName: String?): Int
    external fun nativeCreateBrushAsset(bitmap: Bitmap): Int
    external fun nativeBrushReset()

    // Filters Suite
    external fun nativeGetFilterCount(): Int
    external fun nativeGetFilterInfo(idx: Int): String
    external fun nativeApplyFilter(filterId: String, p1: Int, p2: Int): Boolean
    external fun nativeLayerAdjustHsv(layerIdx: Int, hue: Int, saturationPercent: Int, valuePercent: Int)

    // Eyedropper
    external fun nativePickColor(x: Int, y: Int, sampleComposite: Int): Int

    // Layer Operations (Full Stack)
    external fun nativeLayerAdd(): Int
    external fun nativeLayerRestoreSlot(idx: Int, width: Int, height: Int, visible: Int, orderPosition: Int): Int
    external fun nativeLayerDuplicate(idx: Int): Int
    external fun nativeLayerSelect(idx: Int)
    external fun nativeLayerGetActive(): Int
    external fun nativeLayerClear(idx: Int)
    external fun nativeLayerDelete(idx: Int)
    external fun nativeLayerSetOpacity(idx: Int, opacity: Int)
    external fun nativeLayerGetOpacity(idx: Int): Int
    external fun nativeLayerSetVisible(idx: Int, visible: Int)
    external fun nativeLayerGetVisible(idx: Int): Int
    external fun nativeLayerSetBlendMode(idx: Int, mode: Int)
    external fun nativeLayerGetBlendMode(idx: Int): Int
    external fun nativeLayerSetAlphaLock(idx: Int, lock: Int)
    external fun nativeLayerGetAlphaLock(idx: Int): Int
    external fun nativeLayerSetClipping(idx: Int, clip: Int)
    external fun nativeLayerGetClipping(idx: Int): Int
    external fun nativeLayerMoveUp(idx: Int): Int
    external fun nativeLayerMoveDown(idx: Int): Int
    external fun nativeLayerMergeDown(idx: Int): Int
    external fun nativeLayerResize(idx: Int, width: Int, height: Int, resample: Int): Int
    external fun nativeLayerGetWidth(idx: Int): Int
    external fun nativeLayerGetHeight(idx: Int): Int
    external fun nativeLayerGetCount(): Int
    external fun nativeLayerGetOrder(pos: Int): Int

    // Shapes & Buffers
    external fun nativeRenderToBitmap(bitmap: Bitmap): Boolean
    external fun nativeDisplayVersion(): Long
    external fun nativeRenderDisplayBitmap(bitmap: Bitmap, previousVersion: Long): Boolean
    external fun nativeLayerGetBitmap(layerIdx: Int, bitmap: Bitmap): Boolean
    /** Row-major straight RGBA bytes, independent of Bitmap premultiplication. */
    external fun nativeLayerGetRgba(layerIdx: Int): ByteArray?
    external fun nativeLayerSetRgba(layerIdx: Int, rgba: ByteArray): Boolean
    external fun nativeLayerGetBitmapRegion(layerIdx: Int, bitmap: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Boolean
    external fun nativeDrawLine(x0: Int, y0: Int, x1: Int, y1: Int, color: Int)
    external fun nativeDrawRect(x: Int, y: Int, w: Int, h: Int, color: Int)
    external fun nativeDrawAffineShape(x0: Float, y0: Float, x1: Float, y1: Float,
        matrix: FloatArray, ellipse: Boolean, erase: Boolean, color: Int)
    external fun nativeDrawCircle(cx: Int, cy: Int, r: Int, color: Int)
    external fun nativeDrawEllipse(cx: Int, cy: Int, rx: Int, ry: Int, color: Int)
    external fun nativeEraseRect(x: Int, y: Int, w: Int, h: Int)
    external fun nativeEraseEllipse(cx: Int, cy: Int, rx: Int, ry: Int)
    external fun nativeDrawGrid(step: Int, color: Int)

    external fun nativeHasDirtyRect(): Int
    external fun nativeGetDirtyRect(out: IntArray): Boolean
    external fun nativeClearDirtyBounds()

    // Selection
    external fun nativeSelectRect(x: Int, y: Int, w: Int, h: Int, opMode: Int)
    external fun nativeSelectEllipse(centerX: Int, centerY: Int, radiusX: Int, radiusY: Int, opMode: Int)
    external fun nativeSelectLasso(pointsXy: IntArray, pointCount: Int, opMode: Int)
    external fun nativeSelectBrushMask(pointsXy: IntArray, pointCount: Int, radius: Int, opMode: Int)
    external fun nativeSelectApplyMask(mask: ByteArray, x: Int, y: Int, width: Int, height: Int, opMode: Int)
    external fun nativeGetSelectionScratchLayer(): Int
    external fun nativeSelectWand(layerIdx: Int, seedX: Int, seedY: Int, tolerance: Int, contiguous: Int, opMode: Int): Int
    external fun nativeSelectAll(opMode: Int)
    external fun nativeSelectClear()
    external fun nativeSelectInvert()
    external fun nativeSelectFeather(radius: Int)
    external fun nativeSelectGetInfo(outWords: IntArray): Boolean
    external fun nativeSelectGetMask(outBuffer: ByteArray): Boolean
    external fun nativeClearSelectedPixels()

    // Flip & Transform
    external fun nativeLayerFlipH(layerIdx: Int)
    external fun nativeLayerFlipV(layerIdx: Int)
    external fun nativeCanvasFlipH()
    external fun nativeCanvasFlipV()
    external fun nativeLayerDrawBitmap(layerIdx: Int, bitmap: Bitmap, dstX: Int, dstY: Int, dstW: Int, dstH: Int)
    external fun nativeMergeCelBitmaps(
        out: Bitmap,
        destination: Bitmap?,
        source: Bitmap?,
        sourceOpacity: Int,
        blendMode: Int,
        clipToDestination: Boolean
    )

    // Wet-media paint physics
    external fun nativeDryAllWater()
    external fun nativeStepWaterDiffusion(steps: Int)

    // Embedded wasm3 plugins (brushes, filters & stroke fill patterns)
    external fun nativeWasmHasBackend(): Boolean
    external fun nativeWasmFilterInspect(wasmBytes: ByteArray): ByteArray
    external fun nativeWasmFilterApply(wasmBytes: ByteArray, p1: Int, p2: Int): ByteArray?
    external fun nativeWasmBrushInspect(wasmBytes: ByteArray): ByteArray
    external fun nativeWasmBrushBegin(wasmBytes: ByteArray, spacing: Float, paramValues: IntArray?): ByteArray?
    external fun nativeWasmBrushSetParam(paramIdx: Int, value: Int)
    external fun nativeWasmBrushSegment(
        phase: Int, x: Float, y: Float, pressure: Float, tiltX: Int, tiltY: Int,
        color: Int, eraser: Boolean
    ): ByteArray?
    external fun nativeWasmBrushCancel()
    external fun nativeWasmBrushPreview(
        wasmBytes: ByteArray, color: Int, spacing: Float, paramValues: IntArray?
    ): IntArray?
    external fun nativeWasmPatternInspect(wasmBytes: ByteArray): ByteArray
    external fun nativeWasmPatternEvaluate(
        wasmBytes: ByteArray,
        left: Float, top: Float, right: Float, bottom: Float,
        spacing: Float, angleDeg: Float, jitter: Float, seed: Int, maxPoints: Int
    ): ByteArray
}
