package com.tsukistudio.gamelens
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.WindowManager
import kotlinx.coroutines.delay

/** One MediaProjection, one VirtualDisplay (Android 14+ allows a single one per consent). */
class ScreenCapturer(private val ctx: Context, private val projection: MediaProjection, private val onStopped: () -> Unit) {
    private val thread = HandlerThread("capture").apply { start() }
    private val handler = Handler(thread.looper)
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var latest: Image? = null
    @Volatile private var latestAt = 0L
    private var w = 0; private var h = 0; private var dpi = 0
    private val lock = Any()

    private val cb = object : MediaProjection.Callback() {
        override fun onStop() { release(); onStopped() }
    }

    private fun size(): Triple<Int, Int, Int> {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val b = wm.maximumWindowMetrics.bounds
        return Triple(b.width(), b.height(), ctx.resources.displayMetrics.densityDpi)
    }

    fun start() {
        projection.registerCallback(cb, handler)
        val (sw, sh, sd) = size(); w = sw; h = sh; dpi = sd
        reader = newReader()
        vd = projection.createVirtualDisplay("GameLens", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler)
    }

    private fun newReader(): ImageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2).also { r ->
        r.setOnImageAvailableListener({ rd ->
            val img = try { rd.acquireLatestImage() } catch (e: Exception) { null } ?: return@setOnImageAvailableListener
            synchronized(lock) { latest?.close(); latest = img; latestAt = SystemClock.elapsedRealtime() }
        }, handler)
    }

    /** Call after rotation/fold. Resizes the existing virtual display. */
    fun onConfigurationChanged() {
        val v = vd ?: return
        val (sw, sh, sd) = size()
        if (sw == w && sh == h) return
        w = sw; h = sh; dpi = sd
        val old = reader
        synchronized(lock) { latest?.close(); latest = null }
        reader = newReader()
        v.resize(w, h, dpi); v.surface = reader!!.surface
        old?.close()
    }

    /** Returns a frame captured after [after] (elapsedRealtime), or the newest available on timeout. */
    suspend fun grab(after: Long, timeoutMs: Long = 600): Bitmap? {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (latestAt < after && SystemClock.elapsedRealtime() < end) delay(30)
        synchronized(lock) {
            val img = latest ?: return null
            val p = img.planes[0]
            // copyPixelsFromBuffer advances the buffer's position, and the same image is re-read
            // whenever the screen is static (no new frame), so never touch p.buffer directly:
            // duplicate it and rewind, otherwise the second grab throws "Buffer not large enough".
            val src = p.buffer.duplicate().apply { rewind() }
            val rowPx = p.rowStride / p.pixelStride
            return try {
                if (rowPx == img.width && src.remaining() >= img.width * img.height * 4) {
                    Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
                        .also { it.copyPixelsFromBuffer(src) }
                } else {
                    // Row-padded (or short) plane: copy row by row into a tight buffer.
                    val rowBytes = img.width * 4
                    val out = ByteArray(rowBytes * img.height)
                    for (y in 0 until img.height) {
                        src.position(y * p.rowStride)
                        src.get(out, y * rowBytes, rowBytes)
                    }
                    Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
                        .also { it.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(out)) }
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    fun release() {
        try { vd?.release() } catch (_: Exception) {}
        vd = null
        synchronized(lock) { latest?.close(); latest = null }
        try { reader?.close() } catch (_: Exception) {}
        reader = null
        try { projection.unregisterCallback(cb) } catch (_: Exception) {}
        try { projection.stop() } catch (_: Exception) {}
        thread.quitSafely()
    }
}
