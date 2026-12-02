package com.tsukistudio.gamelens

/** Pure helpers (JVM-testable). */
object Geometry {
    /** Returns true when a block box is worth translating (not tiny noise). */
    fun isMeaningful(text: String, w: Int, h: Int): Boolean {
        val t = text.trim()
        if (t.length < 2 || w < 8 || h < 8) return false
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
