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
        // 0.2.0 rendering: opaque box exactly over each source box, text shrunk to fit inside it.
        for (it in items) {
            val r = Rect(it.box).apply { offset(-loc[0], -loc[1]); inset(-4, -2) }
            val w = r.width().coerceAtLeast(40)
            val layoutFor = { size: Float -> build(it.text, size, w - 12) }
            val maxSize = (20f * resources.displayMetrics.scaledDensity).coerceIn(18f, (r.height() - 6).toFloat().coerceAtLeast(18f))
            val size = Geometry.fitTextSize(14f, maxSize, r.height() - 6) { s -> layoutFor(s).height }
            val lay = layoutFor(size)
            c.drawRoundRect(RectF(r), 8f, 8f, bg)
            c.save(); c.clipRect(RectF(r))
            c.translate(r.left + 6f, r.top + ((r.height() - lay.height) / 2f).coerceAtLeast(0f))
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
            .setLineSpacing(0f, 1.05f).setIncludePad(false).build()
    }
}
