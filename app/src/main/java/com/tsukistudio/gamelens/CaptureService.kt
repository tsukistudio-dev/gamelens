package com.tsukistudio.gamelens
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CaptureService : Service() {
    companion object {
        const val ACTION_START = "start"; const val ACTION_STOP = "stop"
        const val EXTRA_CODE = "code"; const val EXTRA_DATA = "data"
        @Volatile var running = false
        @Volatile var instance: CaptureService? = null   // used by debug-only test hooks
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private var capturer: ScreenCapturer? = null
    private var overlay: OverlayView? = null
    private var bubble: TextView? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var autoJob: Job? = null
    private val transMutex = Mutex()
    @Volatile private var lastSig = ""
    @Volatile private var autoWindowStart = 0L   // free tier: 10 min of Auto per window, tap resumes
    @Volatile private var autoPausedNotified = false
    private val ocr = MultiScriptOcr()
    private val tr = Translator2()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { shutdown(); return START_NOT_STICKY }
        if (intent?.action != ACTION_START) return START_NOT_STICKY
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        startFg()
        val code = intent.getIntExtra(EXTRA_CODE, 0)
        @Suppress("DEPRECATION") val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null) { shutdown(); return START_NOT_STICKY }
        val mp = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code, data)
        capturer = ScreenCapturer(this, mp) {
            scope.launch { Toast.makeText(this@CaptureService, R.string.session_ended, Toast.LENGTH_LONG).show(); shutdown() }
        }.also { it.start() }
        addOverlayAndBubble()
        running = true
        instance = this
        Log.i("GL", "service started, capture active")
        autoWindowStart = SystemClock.elapsedRealtime()
        startAutoLoop()
        return START_NOT_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("capture", getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "capture")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(getString(R.string.notif_title)).setContentText(getString(R.string.notif_text))
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.notif_stop), stop).build()).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun addOverlayAndBubble() {
        // Translation layer: not touchable, not focusable, <=0.8 alpha so touches may pass (Android 12+ rule).
        val ov = OverlayView(this)
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply {
            alpha = 0.8f
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        wm.addView(ov, lp); overlay = ov

        val b = TextView(this).apply {
            text = "文A"; setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(230, 91, 63, 214)) }
            contentDescription = "GameLens translate"
        }
        val size = (56 * resources.displayMetrics.density).toInt()
        val blp = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = prefs.bubbleX; y = prefs.bubbleY }
        b.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false; var longFired = false
            val lpHandler = android.os.Handler(android.os.Looper.getMainLooper())
            val lpRun = Runnable { if (!moved) { longFired = true; showRegionPicker() } }
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = blp.x; oy = blp.y; moved = false; longFired = false
                        lpHandler.postDelayed(lpRun, 700) }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                        if (Math.abs(dx) + Math.abs(dy) > 12) { moved = true; lpHandler.removeCallbacks(lpRun) }
                        if (moved) { blp.x = ox + dx; blp.y = oy + dy; wm.updateViewLayout(b, blp) }
                    }
                    MotionEvent.ACTION_UP -> { lpHandler.removeCallbacks(lpRun); if (moved) snapToEdge(blp) else if (!longFired) onBubbleTap() }
                    MotionEvent.ACTION_CANCEL -> lpHandler.removeCallbacks(lpRun)
                }
                return true
            }
        })
        wm.addView(b, blp); bubble = b; bubbleLp = blp
    }

    private var picker: RegionPicker? = null
    /** Long-press the bubble: drag a rectangle to translate only that area (tiny drag = back to full screen). */
    private fun showRegionPicker() {
        if (picker != null) return
        overlay?.clear(); lastSig = ""
        val pk = RegionPicker(this, getString(R.string.region_hint)) { r ->
            picker?.let { runCatching { wm.removeView(it) } }; picker = null
            prefs.regionStr = if (r == null) "" else "${r.left},${r.top},${r.right},${r.bottom}"
            Log.i("GL", "region: " + (r?.toShortString() ?: "full screen"))
            overlay?.setStatus(getString(if (r == null) R.string.region_cleared else R.string.region_set)); 
            scope.launch { delay(2500); overlay?.setStatus(null) }
            autoWindowStart = SystemClock.elapsedRealtime(); autoPausedNotified = false
        }
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        wm.addView(pk, lp); picker = pk
    }

    /** Crops [b] to the saved region; returns the crop and its (left, top) offset. Caller recycles [b] if a new bitmap is returned. */
    private fun cropToRegion(b: Bitmap): Triple<Bitmap, Int, Int> {
        val r = prefs.region ?: return Triple(b, 0, 0)
        val l = r.left.coerceIn(0, b.width - 1); val t = r.top.coerceIn(0, b.height - 1)
        val w = (r.right.coerceAtMost(b.width) - l).coerceAtLeast(1); val h = (r.bottom.coerceAtMost(b.height) - t).coerceAtLeast(1)
        return Triple(Bitmap.createBitmap(b, l, t, w, h), l, t)
    }

    private fun snapToEdge(lp: WindowManager.LayoutParams) {
        val sw = resources.displayMetrics.widthPixels
        val size = lp.width
        lp.x = if (lp.x + size / 2 < sw / 2) 0 else sw - size
        bubble?.let { wm.updateViewLayout(it, lp) }
        prefs.bubbleX = lp.x; prefs.bubbleY = lp.y
    }

    /** Debug/test hook: same path as a bubble tap. */
    fun testCapture() { if (running) onBubbleTap() }
    /** Debug/test hook: drop whatever the overlay currently shows. */
    fun testClear() { job?.cancel(); overlay?.clear(); lastSig = "" }

    private fun onBubbleTap() {
        val ov = overlay ?: return
        if (ov.hasItems && !prefs.autoMode) { job?.cancel(); ov.clear(); lastSig = ""; return }   // manual mode: tap again = dismiss
        if (ov.hasItems) { ov.clear(); lastSig = "" }                                            // auto mode: tap = refresh now
        autoWindowStart = SystemClock.elapsedRealtime(); autoPausedNotified = false              // tap also resumes a paused free window
        job?.cancel()
        job = scope.launch { translateNow(quiet = false) }
    }

    /** Auto mode: watch the screen, re-translate only when the content actually changes. */
    private fun startAutoLoop() {
        autoJob?.cancel()
        autoJob = scope.launch {
            var prev: IntArray? = null
            var lastOcrAt = 0L
            var lastHiddenCheck = 0L
            while (isActive && running) {
                delay(1500)
                if (!prefs.autoMode) { prev = null; continue }
                val cap = capturer ?: continue
                if (!License.isPro(prefs) && SystemClock.elapsedRealtime() - autoWindowStart > 10 * 60_000L) {
                    if (!autoPausedNotified) {
                        autoPausedNotified = true
                        Log.i("GL", "auto: free 10-minute limit reached, paused")
                        overlay?.setStatus(getString(R.string.auto_paused_free))
                    }
                    continue
                }
                try {
                    val t0 = SystemClock.elapsedRealtime()
                    val bmp = withContext(Dispatchers.Default) { cap.grab(after = t0) } ?: continue
                    val (cropped, _, _) = cropToRegion(bmp)
                    val small = smallFrame(cropped); if (cropped !== bmp) cropped.recycle(); bmp.recycle()
                    val changed = changedEnough(prev, small)
                    prev = small
                    val now = SystemClock.elapsedRealtime()
                    val periodic = now - lastHiddenCheck > 8000   // catch changes hiding under our overlay boxes
                    if ((changed || periodic) && now - lastOcrAt > 2500) {
                        lastOcrAt = now; lastHiddenCheck = now
                        Log.i("GL", "auto: change detected, re-capturing")
                        translateNow(quiet = true)
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { Log.e("GL", "auto loop error", e); delay(2000) }
            }
        }
    }

    private fun smallFrame(b: Bitmap): IntArray {
        val s = Bitmap.createScaledBitmap(b, 64, 36, true)
        val a = IntArray(64 * 36); s.getPixels(a, 0, 64, 0, 0, 64, 36); s.recycle(); return a
    }

    private fun changedEnough(a: IntArray?, b: IntArray): Boolean {
        if (a == null || a.size != b.size) return true
        var diff = 0
        for (i in a.indices) {
            val d = Math.abs((a[i] and 0xFF) - (b[i] and 0xFF)) +
                    Math.abs((a[i] shr 8 and 0xFF) - (b[i] shr 8 and 0xFF)) +
                    Math.abs((a[i] shr 16 and 0xFF) - (b[i] shr 16 and 0xFF))
            if (d > 48) diff++
        }
        return diff > a.size * 0.015
    }

    /** A frame that is almost all black usually means protected content (FLAG_SECURE) or no frame yet. */
    private fun isBlank(b: android.graphics.Bitmap): Boolean {
        var dark = 0; var n = 0
        val sx = b.width / 24 + 1; val sy = b.height / 24 + 1
        var y = 0
        while (y < b.height) { var x = 0
            while (x < b.width) { val c = b.getPixel(x, y); n++
                if (android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) < 12) dark++
                x += sx }
            y += sy }
        return n > 0 && dark == n
    }

    private suspend fun translateNow(quiet: Boolean) {
        transMutex.withLock { translateNowLocked(quiet) }
    }

    private suspend fun translateNowLocked(quiet: Boolean) {
        val ov = overlay ?: return; val cap = capturer ?: return
        var clearJob: Job? = null
        fun say(msg: String, keepMs: Long = 4000) {
            Log.i("GL", "status: $msg"); ov.setStatus(msg)
            clearJob?.cancel(); if (keepMs > 0) clearJob = scope.launch { delay(keepMs); ov.setStatus(null) }
        }
        val toast = { id: Int -> say(getString(id)); if (!quiet) Toast.makeText(this, id, Toast.LENGTH_SHORT).show() }
        var keep = false; var frame: Bitmap? = null
        try {
            // Hide-and-capture so OCR never reads our own layers.
            bubble?.visibility = View.INVISIBLE; ov.visibility = View.INVISIBLE
            val t0 = SystemClock.elapsedRealtime()
            delay(80)
            val bmp = withContext(Dispatchers.Default) { cap.grab(after = t0) }
            Log.i("GL", "grab: ${bmp?.width}x${bmp?.height} in ${SystemClock.elapsedRealtime() - t0} ms")
            bubble?.visibility = View.VISIBLE; ov.visibility = View.VISIBLE
            if (bmp == null) { toast(R.string.capture_failed); return }
            frame = bmp
            if (isBlank(bmp).also { Log.i("GL", "blank=$it") }) { bmp.recycle(); toast(R.string.capture_blank); return }
            val (crop, ox, oy) = cropToRegion(bmp)
            val blocks = withContext(Dispatchers.Default) { ocr.recognize(crop, prefs.source) }
            blocks?.forEach { it.box.offset(ox, oy) }
            if (crop !== bmp) crop.recycle()
            Log.i("GL", "ocr: source=${prefs.source} script=${ocr.lastScript} blocks=${blocks?.size}")
            if (blocks == null) { bmp.recycle(); toast(R.string.ocr_unsupported); return }
            if (blocks.isEmpty()) { bmp.recycle(); if (quiet) { Log.i("GL", "auto: no text"); return }; toast(R.string.no_text); return }
            val sig = blocks.joinToString("|") { it.text }
            if (quiet && sig == lastSig && ov.hasItems) { Log.i("GL", "auto: text unchanged, skipping"); return }
            say(getString(R.string.translating), 0)
            val tgt = prefs.target
            var src = prefs.source
            if (src == "auto") {
                val det = tr.detect(blocks.joinToString(". ") { it.text })
                src = det ?: when (ocr.lastScript) { "ja", "zh", "ko" -> ocr.lastScript; else -> "en" }
                if (ocr.lastScript in listOf("ja", "zh", "ko") && src !in listOf("ja", "zh", "ko")) src = ocr.lastScript
            }
            Log.i("GL", "src=$src tgt=$tgt")
            if (Languages.translatable.none { it.first == src }) {
                say(getString(R.string.lang_unsupported, src), 6000); Toast.makeText(this, getString(R.string.lang_unsupported, src), Toast.LENGTH_LONG).show(); return
            }
            if (!quiet) Toast.makeText(this, "${blocks.size} · ${Languages.name(src)} → ${Languages.name(tgt)}", Toast.LENGTH_SHORT).show()
            if (src == tgt) { if (!quiet) Toast.makeText(this, "Source = target (${Languages.name(src)})", Toast.LENGTH_SHORT).show(); return }
            Log.i("GL", "ensureModels start")
            say(getString(R.string.models_first_time), 0)
            tr.ensureModels(src, tgt)
            say(getString(R.string.translating), 0)
            Log.i("GL", "ensureModels done")
            val items = withContext(Dispatchers.Default) {
                blocks.mapNotNull { b -> val t = tr.translate(src, tgt, b.text); if (Geometry.plausibleTranslation(b.text, t)) OverlayItem(b.box, t) else { Log.i("GL", "dropped noisy translation: " + b.text.take(30) + " -> " + t.take(40)); null } }
            }
            Log.i("GL", (if (quiet) "auto: translated " else "translated ") + items.size + ": " + items.joinToString(" | ") { it.text.take(40) })
            lastSig = sig
            ov.setStatus(null); ov.setItems(items, bmp); keep = true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.e("GL", "translate failed", e)
            val m = getString(R.string.error_generic, e.javaClass.simpleName + " " + (e.message ?: "").take(80)); say(m, 8000); Toast.makeText(this, m, Toast.LENGTH_LONG).show()
        } finally {
            if (!keep) frame?.recycle()
            bubble?.visibility = View.VISIBLE; overlay?.visibility = View.VISIBLE
        }
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        overlay?.clear()  // stale boxes are wrong after rotation
        capturer?.onConfigurationChanged()
        bubbleLp?.let { lp -> bubble?.let { wm.updateViewLayout(it, lp) } }
    }

    private fun shutdown() {
        running = false
        instance = null
        autoJob?.cancel(); autoJob = null
        job?.cancel()
        runCatching { overlay?.let { wm.removeView(it) } }; overlay = null
        runCatching { bubble?.let { wm.removeView(it) } }; bubble = null
        runCatching { picker?.let { wm.removeView(it) } }; picker = null
        capturer?.release(); capturer = null
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() {
        scope.cancel(); ocr.close(); tr.close()
        if (capturer != null || overlay != null) shutdown()
        super.onDestroy()
    }
}
