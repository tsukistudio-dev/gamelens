package com.tsukistudio.gamelens
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View

/** Full-screen drag-to-select layer. Short drag (under 80 px) clears the region. */
class RegionPicker(ctx: Context, private val hint: String, private val onDone: (Rect?) -> Unit) : View(ctx) {
    private var a: PointF? = null; private var b: PointF? = null
    private val dim = Paint().apply { color = Color.argb(120, 0, 0, 0) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(140, 110, 255); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 44f; textAlign = Paint.Align.CENTER }
    private fun rect(): RectF? { val p = a ?: return null; val q = b ?: return null
        return RectF(minOf(p.x, q.x), minOf(p.y, q.y), maxOf(p.x, q.x), maxOf(p.y, q.y)) }
    override fun onDraw(c: Canvas) {
        c.drawPaint(dim)
        val r = rect()
        if (r != null) { c.drawRect(r, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }); c.drawRect(r, line) }
        else c.drawText(hint, width / 2f, height / 2f, txt)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val loc = IntArray(2); getLocationOnScreen(loc)
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { a = PointF(e.x, e.y); b = a; invalidate() }
            MotionEvent.ACTION_MOVE -> { b = PointF(e.x, e.y); invalidate() }
            MotionEvent.ACTION_UP -> { b = PointF(e.x, e.y); val r = rect()
                if (r == null || r.width() < 80 || r.height() < 80) onDone(null)
                else onDone(Rect(r.left.toInt() + loc[0], r.top.toInt() + loc[1], r.right.toInt() + loc[0], r.bottom.toInt() + loc[1])) }
        }
        return true
    }
    init { setLayerType(LAYER_TYPE_HARDWARE, null) }
}
