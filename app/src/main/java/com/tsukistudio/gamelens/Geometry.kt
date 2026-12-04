package com.tsukistudio.gamelens

/** Pure helpers (JVM-testable). */
object Geometry {
    class L(val text: String, val box: android.graphics.Rect)

    /** Fraction of [a]'s area that lies inside [b]. */
    fun overlapFrac(a: android.graphics.Rect, b: android.graphics.Rect): Float {
        val i = android.graphics.Rect(a)
        if (!i.intersect(b)) return 0f
        val area = (a.width().toLong() * a.height()).coerceAtLeast(1)
        return i.width().toLong().times(i.height()).toFloat() / area
    }

    /** Joins consecutive lines into one paragraph only when they are stacked, same size and left/centre aligned; otherwise keeps them apart. */
    fun groupLines(lines: List<L>): List<L> {
        val out = ArrayList<L>()
        var cur: L? = null
        for (l in lines) {
            val c = cur
            if (c != null) {
                val lh = l.box.height().toFloat(); val ch = lastH
                val gap = l.box.top - c.box.bottom
                val sameSize = lh / ch in 0.75f..1.33f
                val leftAligned = kotlin.math.abs(l.box.left - c.box.left) <= ch * 0.8f
                val centred = kotlin.math.abs(l.box.centerX() - c.box.centerX()) <= ch * 0.8f
                if (gap in -2..(ch * 0.7f).toInt() && sameSize && (leftAligned || centred)) {
                    val r = android.graphics.Rect(c.box); r.union(l.box)
                    cur = L(c.text + " " + l.text, r); lastH = lh; continue
                }
                out.add(c)
            }
            cur = l; lastH = l.box.height().toFloat()
        }
        cur?.let { out.add(it) }
        return out
    }
    private var lastH = 1f

    /** Drops translations that are obviously noise: empty, wildly longer than the source, or a repeated word run. */
    fun plausibleTranslation(src: String, out: String): Boolean {
        val o = out.trim(); if (o.isEmpty()) return false
        val cjk = src.count { it.code in 0x3040..0x30FF || it.code in 0x4E00..0x9FFF || it.code in 0xAC00..0xD7AF }
        if (cjk > 0 && o.length > cjk * 7 + 12) return false
        val w = o.lowercase().split(Regex("\\s+"))
        for (i in 0 until w.size - 2) if (w[i] == w[i + 1] && w[i + 1] == w[i + 2]) return false
        return true
    }

    /** Returns true when a block box is worth translating (not tiny noise). */
    fun isMeaningful(text: String, w: Int, h: Int): Boolean {
        val t = text.trim()
        if (w < 8 || h < 8) return false
        val cjk = t.count { it.code in 0x3040..0x30FF || it.code in 0x4E00..0x9FFF || it.code in 0xAC00..0xD7AF }
        if (cjk == 0 && t.length < 3) return false          // lone Latin glyphs are noise
        if (t.length < 2 && cjk == 0) return false
        return t.any { it.isLetter() }
    }

    /** Largest font size in [min,max] for which [heightFor] fits in maxH (binary search). */
    fun fitTextSize(min: Float, max: Float, maxH: Int, heightFor: (Float) -> Int): Float {
        var lo = min; var hi = max; var best = min
        repeat(8) {
            val mid = (lo + hi) / 2f
            if (heightFor(mid) <= maxH) { best = mid; lo = mid } else hi = mid
        }
        return best
    }

    /** Clamp rect into [0,W]x[0,H]; returns l,t,r,b. */
    fun clamp(l: Int, t: Int, r: Int, b: Int, w: Int, h: Int): IntArray =
        intArrayOf(l.coerceIn(0, w), t.coerceIn(0, h), r.coerceIn(0, w), b.coerceIn(0, h))

    fun cacheKey(src: String, tgt: String, text: String) = "$src>$tgt>" + text.trim().replace(Regex("\\s+"), " ")
}
