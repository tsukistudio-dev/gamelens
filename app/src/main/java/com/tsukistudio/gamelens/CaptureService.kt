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
        UiGlossary.load(this)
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
        // Translation layer: its own window, not touchable and not focusable, and fully opaque so the
        // Japanese under each box cannot show through. The 0.8 opacity cap only applies to windows that
        // can take touches; this one never does, so taps go straight through to the game below.
        val ov = OverlayView(this)
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply {
            alpha = 1f
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        wm.addView(ov, lp); overlay = ov
        // Diagnostic marker: proves which build is running and what the window alpha actually is.
        Log.i("GL", "overlay window added: alpha=${lp.alpha} notTouchable=${(lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0} marker=opaque-boxes-1")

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
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = blp.x; oy = blp.y; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                        if (Math.abs(dx) + Math.abs(dy) > 12) moved = true
                        if (moved) { blp.x = ox + dx; blp.y = oy + dy; wm.updateViewLayout(b, blp) }
                    }
                    MotionEvent.ACTION_UP -> if (moved) snapToEdge(blp) else onBubbleTap()
                }
                return true
            }
        })
        wm.addView(b, blp); bubble = b; bubbleLp = blp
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
                    val small = smallFrame(bmp); bmp.recycle()
                    val ratio = changedRatio(prev, small)
                    val changed = ratio > 0.015
                    val bigChange = ratio > 0.50     // most of the screen replaced: a scene change or a new page
                    prev = small
                    val now = SystemClock.elapsedRealtime()
                    val periodic = now - lastHiddenCheck > 8000   // catch changes hiding under our overlay boxes
                    if ((changed || periodic) && now - lastOcrAt > 2500) {
                        lastOcrAt = now; lastHiddenCheck = now
                        Log.i("GL", "auto: change detected ($ratio), re-capturing")
                        // Only a large change means the old boxes are certainly wrong (scene change, new page).
                        // A scroll or a small change keeps them up while the new text is being read.
                        if (bigChange) { overlay?.clear(); lastSig = "" }
                        val translated = translateNow(quiet = true, changed = changed)
                        // A changed screen that still reads as the old text means the page had not painted yet:
                        // give it one short retry instead of leaving the old boxes over the new page.
                        if (!translated && changed) { delay(500); translateNow(quiet = true, changed = true) }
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

    /** Fraction of the small frame that changed, 0.0 to 1.0. */
    private fun changedRatio(a: IntArray?, b: IntArray): Double {
        if (a == null || a.size != b.size) return 1.0
        var diff = 0
        for (i in a.indices) {
            val d = Math.abs((a[i] and 0xFF) - (b[i] and 0xFF)) +
                    Math.abs((a[i] shr 8 and 0xFF) - (b[i] shr 8 and 0xFF)) +
                    Math.abs((a[i] shr 16 and 0xFF) - (b[i] shr 16 and 0xFF))
            if (d > 48) diff++
        }
        return diff.toDouble() / a.size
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

    /** Returns true when this call produced new boxes, false when it skipped or failed. */
    private suspend fun translateNow(quiet: Boolean, changed: Boolean = false): Boolean {
        return transMutex.withLock { translateNowLocked(quiet, changed) }
    }

    private suspend fun translateNowLocked(quiet: Boolean, changed: Boolean = false): Boolean {
        val ov = overlay ?: return false; val cap = capturer ?: return false
        Log.i("GL", "overlay alpha=${(ov.layoutParams as? WindowManager.LayoutParams)?.alpha} marker=diag-red")
        var clearJob: Job? = null
        fun say(msg: String, keepMs: Long = 4000, force: Boolean = false) {
            Log.i("GL", "status: $msg")
            // In auto mode the user did not ask for anything: no status pill on every silent re-capture.
            if (quiet && !force) return
            ov.setStatus(msg)
            clearJob?.cancel(); if (keepMs > 0) clearJob = scope.launch { delay(keepMs); ov.setStatus(null) }
        }
        val toast = { id: Int -> say(getString(id)); if (!quiet) Toast.makeText(this, id, Toast.LENGTH_SHORT).show() }
        try {
            // Hide-and-capture so OCR never reads our own layers.
            bubble?.visibility = View.INVISIBLE; ov.visibility = View.INVISIBLE
            val t0 = SystemClock.elapsedRealtime()
            delay(80)
            val bmp = withContext(Dispatchers.Default) { cap.grab(after = t0) }
            Log.i("GL", "grab: ${bmp?.width}x${bmp?.height} in ${SystemClock.elapsedRealtime() - t0} ms")
            bubble?.visibility = View.VISIBLE; ov.visibility = View.VISIBLE
            if (bmp == null) { toast(R.string.capture_failed); return false }
            if (isBlank(bmp).also { Log.i("GL", "blank=$it") }) { bmp.recycle(); toast(R.string.capture_blank); return false }
            val blocks = withContext(Dispatchers.Default) { ocr.recognize(bmp, prefs.source) }
            bmp.recycle()
            Log.i("GL", "ocr: source=${prefs.source} script=${ocr.lastScript} blocks=${blocks?.size}")
            if (blocks == null) { toast(R.string.ocr_unsupported); return false }
            if (blocks.isEmpty()) {
                if (quiet) { Log.i("GL", "auto: no text"); if (changed) { ov.clear(); lastSig = "" }; return false }
                toast(R.string.no_text); return false
            }
            val sig = blocks.joinToString("|") { it.text }
            if (quiet && sig == lastSig && ov.hasItems) { Log.i("GL", "auto: text unchanged, skipping"); return false }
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
                say(getString(R.string.lang_unsupported, src), 6000); Toast.makeText(this, getString(R.string.lang_unsupported, src), Toast.LENGTH_LONG).show(); return false
            }
            if (!quiet) Toast.makeText(this, "${blocks.size} · ${Languages.name(src)} → ${Languages.name(tgt)}", Toast.LENGTH_SHORT).show()
            if (src == tgt) { if (!quiet) Toast.makeText(this, "Source = target (${Languages.name(src)})", Toast.LENGTH_SHORT).show(); return false }
            Log.i("GL", "ensureModels start")
            if (!tr.modelsReady(src, tgt)) say(getString(R.string.models_first_time), 0)
            tr.ensureModels(src, tgt)
            say(getString(R.string.translating), 0)
            Log.i("GL", "ensureModels done")
            val useGlossary = src == "ja" && tgt == "en"
            val items = withContext(Dispatchers.Default) {
                blocks.map { b ->
                    val curated = if (useGlossary) UiGlossary.lookup(b.text) else null
                    OverlayItem(b.box, curated ?: tr.translate(src, tgt, b.text))
                }
            }
            Log.i("GL", (if (quiet) "auto: translated " else "translated ") + items.size + ": " + items.joinToString(" | ") { it.text.take(40) })
            lastSig = sig
            ov.setStatus(null); ov.setItems(items)
            return true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.e("GL", "translate failed", e)
            val m = getString(R.string.error_generic, e.javaClass.simpleName + " " + (e.message ?: "").take(80)); say(m, 8000, force = true); Toast.makeText(this, m, Toast.LENGTH_LONG).show()
            return false
        } finally {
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
        capturer?.release(); capturer = null
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() {
        scope.cancel(); ocr.close(); tr.close()
        if (capturer != null || overlay != null) shutdown()
        super.onDestroy()
    }
}
