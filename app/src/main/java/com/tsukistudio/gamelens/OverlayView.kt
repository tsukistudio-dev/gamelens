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
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 20, 28) }  // opaque: window alpha (0.8) still applies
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
        val pad = (4 * d).toInt()
        val dn = resources.displayMetrics.scaledDensity
        val minSp = 10f * dn; val maxSp = 18f * dn
        val placed = ArrayList<Rect>()
        for (it in items) {
            val src = Rect(it.box).apply { offset(-loc[0], -loc[1]) }
            val w0 = src.width() + 2 * pad
            val wMax = minOf((src.width() * 1.3f).toInt() + 2 * pad, width - pad)
            val single = src.height() < 2.4f * minSp
            // Biggest font whose text fits the source box: one line for a one-line source, else the box height.
            var size = maxSp; var lay = build(it.text, size, wMax - 2 * pad)
            fun fits(l: android.text.StaticLayout) = if (single) l.lineCount == 1 else l.height <= src.height() + pad
            while (size > minSp && !fits(lay)) { size -= dn * 0.5f; lay = build(it.text, size, wMax - 2 * pad) }
            val natural = (0 until lay.lineCount).maxOf { i -> lay.getLineWidth(i) }.let { w -> kotlin.math.ceil(w).toInt() + 3 } + 2 * pad
            val pw = natural.coerceIn(minOf(w0, wMax), wMax)
            lay = build(it.text, size, pw - 2 * pad)
            val ph = minOf(maxOf(src.height(), lay.height + pad), (src.height() * 1.8f).toInt() + pad)
            val l = (src.centerX() - pw / 2).coerceIn(0, (width - pw).coerceAtLeast(0))
            val t = (src.centerY() - ph / 2).coerceIn(0, (height - ph).coerceAtLeast(0))
            val r = Rect(l, t, l + pw, t + ph)
            android.util.Log.i("GL", "panel src=${src.width()}x${src.height()} size=${size.toInt()}px single=$single lines=${lay.lineCount} pw=$pw ph=$ph text=${it.text.take(20)}")
            // A box we cannot place without covering a neighbour is skipped rather than drawn in the wrong place.
            if (placed.any { o -> Geometry.overlapFrac(r, o) > 0.3f }) continue
            placed.add(r)
            val rf = RectF(r)
            drawPanel(c, r, rf, loc)
            c.save(); c.clipRect(rf)
            c.translate(r.left + pad.toFloat(), r.top + ((ph - lay.height) / 2f).coerceAtLeast(0f))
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
        val p = TextPaint(tp).apply { textSize = size }
        return StaticLayout.Builder.obtain(text, 0, text.length, p, width.coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, 1.25f).setIncludePad(false).build()
    }
}
