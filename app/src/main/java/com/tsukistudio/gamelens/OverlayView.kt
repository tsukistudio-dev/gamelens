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
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 20, 20, 28) }
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    fun setItems(list: List<OverlayItem>) { items = list; invalidate() }
    fun clear() = setItems(emptyList())
    val hasItems get() = items.isNotEmpty()

    override fun onDraw(c: Canvas) {
        val loc = IntArray(2); getLocationOnScreen(loc)  // align screen coords with this window
        for (it in items) {
            val r = Rect(it.box).apply { offset(-loc[0], -loc[1]); inset(-4, -2) }
            val w = r.width().coerceAtLeast(40)
            val layoutFor = { size: Float -> build(it.text, size, w - 12) }
            val size = Geometry.fitTextSize(18f, 200f.coerceAtMost(r.height().toFloat()), r.height() - 6) {
                s -> layoutFor(s).height }
            val lay = layoutFor(size)
            c.drawRoundRect(RectF(r), 8f, 8f, bg)
            c.save(); c.translate(r.left + 6f, r.top + ((r.height() - lay.height) / 2f).coerceAtLeast(0f))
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
