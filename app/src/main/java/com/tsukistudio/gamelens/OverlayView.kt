package com.tsukistudio.gamelens
import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.View

data class OverlayItem(val box: Rect, val text: String)

/** Non-interactive full-screen layer drawing translated text over the original boxes. */
class OverlayView(ctx: Context) : View(ctx) {
    private var items: List<OverlayItem> = emptyList()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 20, 28) }  // opaque paint; the overlay window itself is capped at 0.8 alpha
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    fun clear() = setItems(emptyList())
    private var status: String? = null
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 91, 63, 214) }
    fun setStatus(s: String?) { status = s; invalidate() }
    val hasItems get() = items.isNotEmpty()

    private var backdrop: Bitmap? = null
    // The window is drawn at alpha 0.8 (Android 12 untrusted-touch rule), so 20% of the screen underneath
    // always shows through. We hold the captured frame and paint c = T/0.8 - 0.25*under inside each box,
    // so that 0.8*c + 0.2*under = T: a flat panel, whatever the source text looked like.
    private val comp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            -0.25f, 0f, 0f, 0f, 75f,
            0f, -0.25f, 0f, 0f, 75f,
            0f, 0f, -0.25f, 0f, 90f,
            0f, 0f, 0f, 0f, 255f)))
    }
    private val flat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(60, 60, 72) }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.argb(90, 255, 255, 255) }

    fun setItems(list: List<OverlayItem>, frame: Bitmap? = null) {
        val old = backdrop; backdrop = frame; items = list; invalidate()
        if (old != null && old !== frame) old.recycle()
    }

    override fun onDraw(c: Canvas) {
        status?.let { st ->
            val w = (width * 0.8f).toInt().coerceAtLeast(200)
            val lay = build(st, 15f * resources.displayMetrics.density, w - 32)
            val left = (width - w) / 2f; val top = 48f * resources.displayMetrics.density
            c.drawRoundRect(RectF(left, top, left + w, top + lay.height + 32f), 24f, 24f, pill)
            c.save(); c.translate(left + 16f, top + 16f); lay.draw(c); c.restore()
        }
        val loc = IntArray(2); getLocationOnScreen(loc)  // align screen coords with this window
        val d = resources.displayMetrics.density
        val pad = (8 * d).toInt()
        val placed = ArrayList<Rect>()
        val draws = ArrayList<Triple<Rect, Rect, StaticLayout>>()  // cover, text box, layout
        val size = (18f * resources.displayMetrics.scaledDensity).coerceAtLeast(16f)
        for (it in items.sortedBy { it.box.top }) {
            val src = Rect(it.box).apply { offset(-loc[0], -loc[1]) }
            // Readable size first; grow the panel to fit the text rather than shrinking it into a clipped box.
            var pw = (src.width() + 2 * pad).coerceAtMost(width - 2 * pad)
            var lay = build(it.text, size, pw - 2 * pad)
            if (lay.height > src.height() * 1.4f + 2 * pad && pw < width * 0.9f) {  // narrow source, long translation: widen
                pw = (width * 0.9f).toInt(); lay = build(it.text, size, pw - 2 * pad)
            }
            val ph = maxOf(src.height() + pad, lay.height + 2 * pad)
            var l = if (pw >= width * 0.9f) (width - pw) / 2 else src.left - pad
            l = l.coerceIn(pad / 2, (width - pw - pad / 2).coerceAtLeast(pad / 2))
            var t = src.centerY() - ph / 2
            // Never stack on a panel already placed: push down past it.
            for (q in placed) if (l < q.right && l + pw > q.left && t < q.bottom + 4 && t + ph > q.top) t = q.bottom + 6
            t = t.coerceIn(0, (height - ph).coerceAtLeast(0))
            val r = Rect(l, t, l + pw, t + ph); placed.add(r)
            // Also paint the source box the text was read from. When the panel has been grown or pushed
            // aside, the original glyphs sit outside it and would otherwise stay visible; the captured
            // frame cancels exactly those pixels, so covering them is what removes the ghost.
            draws.add(Triple(Rect(r).apply { union(src) }, r, lay))
        }
        for (p in draws) drawPanel(c, p.first, RectF(p.first), loc)  // all backgrounds first
        for (p in draws) {                                          // then every text, so no panel erases one
            val box = p.second; val lay = p.third
            c.save(); c.clipRect(RectF(box))
            c.translate(box.left + pad.toFloat(), box.top + ((box.height() - lay.height) / 2f).coerceAtLeast(0f))
            lay.draw(c); c.restore()
        }
    }
    private fun drawPanel(c: Canvas, r: Rect, rf: RectF, loc: IntArray) {
        val bm = backdrop
        val radius = 10f * resources.displayMetrics.density
        if (bm != null && !bm.isRecycled) {
            val s = Rect(r.left + loc[0], r.top + loc[1], r.right + loc[0], r.bottom + loc[1])
            val clipped = Rect(s); 
            if (clipped.intersect(0, 0, bm.width, bm.height) && clipped.width() == s.width() && clipped.height() == s.height()) {
                val path = Path().apply { addRoundRect(rf, radius, radius, Path.Direction.CW) }
                c.save(); c.clipPath(path); c.drawBitmap(bm, s, rf, comp); c.restore()
                c.drawRoundRect(rf, radius, radius, rim)
                return
            }
        }
        c.drawRoundRect(rf, radius, radius, flat)
        c.drawRoundRect(rf, radius, radius, rim)
    }
    private fun build(text: String, size: Float, width: Int): StaticLayout {
        tp.textSize = size
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, 1.25f).setIncludePad(false).build()
    }
}
