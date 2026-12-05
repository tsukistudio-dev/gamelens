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
    private var status: String? = null
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 91, 63, 214) }
    fun setStatus(s: String?) { status = s; invalidate() }
    val hasItems get() = items.isNotEmpty()

    private var backdrop: Bitmap? = null
    // The overlay window is drawn at 0.8 alpha (Android 12 caps untrusted overlays there), so 20% of the
    // screen under a box always shows through. Drawing c = 25 - 0.25*under (35 for blue) inside the box
    // gives 0.8*c + 0.2*under = 20 for anything darker than ~100, i.e. the old near-black box, flat.
    private val comp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            -0.25f, 0f, 0f, 0f, 25f,
            0f, -0.25f, 0f, 0f, 25f,
            0f, 0f, -0.25f, 0f, 35f,
            0f, 0f, 0f, 0f, 255f)))
    }

    fun setItems(list: List<OverlayItem>, frame: Bitmap? = null) {
        val old = backdrop; backdrop = frame; items = list; invalidate()
        if (old != null && old !== frame) old.recycle()
    }
    fun clear() = setItems(emptyList())

    override fun onDraw(c: Canvas) {
        status?.let { st ->
            val w = (width * 0.8f).toInt().coerceAtLeast(200)
            val lay = build(st, 15f * resources.displayMetrics.density, w - 32)
            val left = (width - w) / 2f; val top = 48f * resources.displayMetrics.density
            c.drawRoundRect(RectF(left, top, left + w, top + lay.height + 32f), 24f, 24f, pill)
            c.save(); c.translate(left + 16f, top + 16f); lay.draw(c); c.restore()
        }
        val loc = IntArray(2); getLocationOnScreen(loc)  // align screen coords with this window
        val bm = backdrop
        for (it in items) {
            val r = Rect(it.box).apply { offset(-loc[0], -loc[1]); inset(-4, -2) }
            val w = r.width().coerceAtLeast(40)
            val layoutFor = { size: Float -> build(it.text, size, w - 12) }
            // Cap the font near ordinary reading size so long translations stay text-sized instead of filling the block.
            val maxSize = (20f * resources.displayMetrics.scaledDensity).coerceIn(18f, (r.height() - 6).toFloat().coerceAtLeast(18f))
            val size = Geometry.fitTextSize(14f, maxSize, r.height() - 6) {
                s -> layoutFor(s).height }
            val lay = layoutFor(size)
            val rf = RectF(r)
            var drawn = false
            if (bm != null && !bm.isRecycled) {
                val s = Rect(r.left + loc[0], r.top + loc[1], r.right + loc[0], r.bottom + loc[1])
                val clipped = Rect(s)
                if (clipped.intersect(0, 0, bm.width, bm.height) && clipped.width() == s.width() && clipped.height() == s.height()) {
                    val path = Path().apply { addRoundRect(rf, 8f, 8f, Path.Direction.CW) }
                    c.save(); c.clipPath(path); c.drawBitmap(bm, s, rf, comp); c.restore()
                    drawn = true
                }
            }
            if (!drawn) c.drawRoundRect(rf, 8f, 8f, bg)
            c.save(); c.clipRect(rf)  // never spill into neighbouring boxes
            c.translate(r.left + 6f, r.top + ((r.height() - lay.height) / 2f).coerceAtLeast(0f))
            lay.draw(c); c.restore()
        }
    }
    private fun build(text: String, size: Float, width: Int): StaticLayout {
        tp.textSize = size
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, 1.05f).setIncludePad(false).build()
    }
}
