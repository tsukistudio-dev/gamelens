package com.tsukistudio.gamelens
import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("gamelens", Context.MODE_PRIVATE)
    var source: String get() = sp.getString("src", "auto")!!; set(v) = sp.edit().putString("src", v).apply()
    var target: String get() = sp.getString("tgt", "ar")!!; set(v) = sp.edit().putString("tgt", v).apply()
    var bubbleX: Int get() = sp.getInt("bx", 0); set(v) = sp.edit().putInt("bx", v).apply()
    var bubbleY: Int get() = sp.getInt("by", 300); set(v) = sp.edit().putInt("by", v).apply()
    var proKey: String get() = sp.getString("prokey", "")!!; set(v) = sp.edit().putString("prokey", v).apply()
    var proOkUntil: Long get() = sp.getLong("prook", 0L); set(v) = sp.edit().putLong("prook", v).apply()
    /** Translate only this screen rectangle ("l,t,r,b"); empty = whole screen. */
    var regionStr: String get() = sp.getString("region", "")!!; set(v) = sp.edit().putString("region", v).apply()
    val region: android.graphics.Rect? get() = regionStr.split(",").mapNotNull { it.toIntOrNull() }.let {
        if (it.size == 4 && it[2] - it[0] >= 80 && it[3] - it[1] >= 80) android.graphics.Rect(it[0], it[1], it[2], it[3]) else null }
    var autoMode: Boolean get() = sp.getBoolean("auto", true); set(v) = sp.edit().putBoolean("auto", v).apply()
}
