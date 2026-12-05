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
import android.util.Log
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
            val rowPx = p.rowStride / p.pixelStride
            val full = Bitmap.createBitmap(rowPx, img.height, Bitmap.Config.ARGB_8888)
            return try {
                val buf = p.buffer
                // On a timeout we hand back the frame we already used. Its buffer position is at the end
                // by then, and copyPixelsFromBuffer would throw "Buffer not large enough for pixels".
                buf.rewind()
                val need = rowPx.toLong() * img.height * 4
                if (buf.remaining().toLong() < need) {
                    Log.w("GL", "grab: short frame buffer ${buf.remaining()} < $need"); full.recycle(); null
                } else {
                    full.copyPixelsFromBuffer(buf)
                    if (rowPx == img.width) full else {
                        val cropped = Bitmap.createBitmap(full, 0, 0, img.width, img.height)
                        full.recycle(); cropped
                    }
                }
            } catch (e: Exception) {
                Log.w("GL", "grab failed: ${e.javaClass.simpleName} ${e.message}"); runCatching { full.recycle() }; null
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
