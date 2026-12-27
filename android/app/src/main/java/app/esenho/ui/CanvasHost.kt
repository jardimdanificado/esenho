package app.esenho.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Rect
import android.util.AttributeSet
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView

/**
 * Hosts the editor on its own buffer.
 *
 * Every frame used to go through the window surface: Compose recomposed and the
 * compositor re-uploaded the whole document texture whenever a stroke sample
 * changed one pixel. A SurfaceView keeps the document out of that path, so a
 * stroke only repaints this surface. Content comes from [drawContent] and is
 * painted at most once per display frame, even when touch samples arrive faster.
 *
 * Brush strokes that only changed a small document rectangle can also request a
 * partial frame. The surface lock, clip and compositor damage stay inside the
 * dirty region instead of posting the whole screen buffer every sample.
 */
open class CanvasHost @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : SurfaceView(context, attrs, defStyleAttr), SurfaceHolder.Callback {

    /** Paints the whole surface. Must fill the clip with an opaque colour. */
    var drawContent: ((Canvas) -> Unit)? = null

    /**
     * When true, full redraws (camera motion) try the hardware-accelerated
     * canvas first. Partial stroke frames and all rest frames stay on the
     * software canvas, so the settled image is unchanged.
     */
    var useHardwareCanvasForFullFrames: Boolean = false

    private var surfaceReady = false
    private var frameScheduled = false
    private var detached = false
    private var lastFrameHardware = false
    private var hardwareUnavailable = false

    // A pending normal invalidate always wins over a partial one so overlay
    // changes, transform changes and surface resets never miss pixels.
    private var pendingFull = true
    private var hasPendingDirty = false
    private var dirtyLeft = 0
    private var dirtyTop = 0
    private var dirtyRight = 0
    private var dirtyBottom = 0
    private val lockDirty = Rect()

    private val frameCallback = Choreographer.FrameCallback {
        frameScheduled = false
        drawFrame()
    }

    init {
        holder.addCallback(this)
        // The canvas workspace paints its own opaque background, so no blending
        // with the window is needed.
        holder.setFormat(PixelFormat.OPAQUE)
    }

    override fun invalidate() {
        requestFull()
    }

    override fun postInvalidateOnAnimation() {
        requestFull()
    }

    private val scheduleFrameRunnable = Runnable { requestFull() }

    override fun postInvalidateDelayed(delayMillis: Long) {
        if (delayMillis <= 0L) requestFull()
        else postDelayed(scheduleFrameRunnable, delayMillis)
    }

    private fun requestFull() {
        pendingFull = true
        hasPendingDirty = false
        scheduleFrame()
    }

    /** Schedules a frame that only needs to repaint [left]..[right] x [top]..[bottom]. */
    fun invalidateDirty(left: Int, top: Int, right: Int, bottom: Int) {
        if (right <= left || bottom <= top) return
        if (pendingFull) {
            scheduleFrame()
            return
        }
        if (hasPendingDirty) {
            if (left < dirtyLeft) dirtyLeft = left
            if (top < dirtyTop) dirtyTop = top
            if (right > dirtyRight) dirtyRight = right
            if (bottom > dirtyBottom) dirtyBottom = bottom
        } else {
            dirtyLeft = left
            dirtyTop = top
            dirtyRight = right
            dirtyBottom = bottom
            hasPendingDirty = true
        }
        scheduleFrame()
    }

    private fun scheduleFrame() {
        if (frameScheduled || detached || !surfaceReady) return
        frameScheduled = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun drawFrame() {
        if (detached || !surfaceReady) return
        val content = drawContent ?: return
        var full = pendingFull || !hasPendingDirty
        // A software partial frame relies on the previous software pixels
        // outside the clip, so refresh the whole surface once after a
        // hardware frame before returning to partial updates.
        if (!full && lastFrameHardware) full = true
        if (full) {
            pendingFull = false
            hasPendingDirty = false
        } else {
            lockDirty.set(dirtyLeft, dirtyTop, dirtyRight, dirtyBottom)
            pendingFull = false
            hasPendingDirty = false
        }
        var hardware = false
        var canvas: Canvas? = null
        if (full && useHardwareCanvasForFullFrames && !hardwareUnavailable) {
            try {
                canvas = holder.lockHardwareCanvas()
                hardware = canvas != null
                if (canvas == null) hardwareUnavailable = true
            } catch (_: Exception) {
                canvas = null
                hardwareUnavailable = true
            }
        }
        if (canvas == null) {
            canvas =
                try {
                    if (full) holder.lockCanvas() else holder.lockCanvas(lockDirty)
                } catch (_: IllegalArgumentException) {
                    null
                } catch (_: IllegalStateException) {
                    null
                } catch (_: Surface.OutOfResourcesException) {
                    null
                }
        }
        val frameCanvas = canvas
        if (frameCanvas == null) {
            if (!full) pendingFull = true
            return
        }
        lastFrameHardware = hardware
        try {
            if (full) {
                content(frameCanvas)
            } else {
                frameCanvas.save()
                frameCanvas.clipRect(lockDirty)
                content(frameCanvas)
                frameCanvas.restore()
            }
        } finally {
            try {
                holder.unlockCanvasAndPost(frameCanvas)
            } catch (_: IllegalArgumentException) {
            } catch (_: IllegalStateException) {
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        pendingFull = true
        scheduleFrame()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // A resized surface starts from a fresh buffer, so repaint all of it.
        surfaceReady = width > 0 && height > 0
        pendingFull = true
        scheduleFrame()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        detached = false
        pendingFull = true
    }

    override fun onDetachedFromWindow() {
        detached = true
        frameScheduled = false
        removeCallbacks(scheduleFrameRunnable)
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        super.onDetachedFromWindow()
    }
}
