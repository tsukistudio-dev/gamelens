package com.tsukistudio.gamelens

import android.content.Context
import android.util.Log

/**
 * Small built-in dictionary for game-menu terms.
 *
 * The offline engine reads short katakana loanwords as romaji ("ロード" -> "Road"), which is wrong on
 * every game menu. This fixes the common terms without touching the engine: a block is replaced only
 * when it is short and matches an entry exactly after normalisation, so dialogue can never be affected.
 */
object UiGlossary {
    private val map = HashMap<String, String>()
    private const val MAX_KEY_CHARS = 12

    fun load(ctx: Context) {
        if (map.isNotEmpty()) return
        try {
            ctx.assets.open("ui_glossary.tsv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val l = line.trim()
                    if (l.isEmpty() || l.startsWith("#")) return@forEach
                    val parts = l.split('\t')
                    if (parts.size >= 2) map[normalize(parts[0])] = parts[1].trim()
                }
            }
            Log.i("GL", "glossary loaded: ${map.size} terms")
        } catch (e: Exception) {
            Log.w("GL", "glossary load failed: ${e.message}")
        }
    }

    /** Returns the curated English for an exact short menu term, or null to use the engine. */
    fun lookup(text: String): String? {
        val k = normalize(text)
        if (k.isEmpty() || k.length > MAX_KEY_CHARS) return null
        return map[k]
    }

    private fun normalize(s: String): String =
        s.replace(Regex("[\\s\\u3000。、，．！？!?「」『』（）()・…‥~〜\\-ー]"), "")
}
