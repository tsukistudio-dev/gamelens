package com.tsukistudio.gamelens
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.LruCache
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

data class TextBlockInfo(val text: String, val box: Rect)

/** Pluggable OCR interface (more engines come in Phase 4). */
interface OcrEngine { suspend fun recognize(bmp: Bitmap): List<TextBlockInfo>; fun close() }

/** ML Kit OCR for one script. Arabic and Devanagari OCR are not available in ML Kit.
 *  Works per LINE (a block often glues unrelated UI elements together), then re-joins only lines that
 *  clearly form one paragraph. A second pass on the colour-inverted frame recovers light text on dark or
 *  saturated buttons that the first pass skips; its lines are added only where nothing was read yet. */
open class MlKitScriptOcr(val script: String, private val rec: TextRecognizer) : OcrEngine {
    private data class Ln(val text: String, val box: Rect, val conf: Float)

    private suspend fun pass(bmp: Bitmap): List<TextBlockInfo> {
        val r = rec.process(InputImage.fromBitmap(bmp, 0)).await()
        val out = ArrayList<TextBlockInfo>()
        for (b in r.textBlocks) {
            val lines = b.lines.mapNotNull { l -> l.boundingBox?.let { Ln(l.text, it, l.confidence) } }
                .filter { it.conf <= 0f || it.conf >= 0.35f }
            for (g in Geometry.groupLines(lines.map { Geometry.L(it.text, it.box) })) {
                if (Geometry.isMeaningful(g.text, g.box.width(), g.box.height())) out.add(TextBlockInfo(g.text, g.box))
            }
        }
        return out
    }

    private fun inverted(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = android.graphics.Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
                -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        }
        android.graphics.Canvas(out).drawBitmap(src, 0f, 0f, p)
        return out
    }

    override suspend fun recognize(bmp: Bitmap): List<TextBlockInfo> {
        val first = pass(bmp)
        val inv = inverted(bmp)
        val second = try { pass(inv) } finally { inv.recycle() }
        val all = ArrayList(first)
        for (c in second) if (all.none { Geometry.overlapFrac(c.box, it.box) > 0.25f }) all.add(c)
        android.util.Log.i("GL", "ocr $script: pass1=${first.size} inverted-extra=${all.size - first.size}")
        return all.sortedWith(compareBy({ it.box.top / 40 }, { it.box.left }))
    }
    override fun close() = rec.close()
}

class MlKitLatinOcr : MlKitScriptOcr("latin", TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS))

/** Picks the recognizer from the source language; on auto it tries all scripts and keeps the one that read the most. */
class MultiScriptOcr : OcrEngine {
    private val latin by lazy { MlKitLatinOcr() }
    private val ja by lazy { MlKitScriptOcr("ja", TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())) }
    private val zh by lazy { MlKitScriptOcr("zh", TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())) }
    private val ko by lazy { MlKitScriptOcr("ko", TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())) }
    var lastScript = ""
    fun forLang(lang: String): List<OcrEngine>? = when (lang) {
        "ja" -> listOf(ja); "zh" -> listOf(zh); "ko" -> listOf(ko)
        "auto" -> listOf(latin, ja, ko, zh)
        "ar", "hi" -> null            // no OCR for these scripts yet
        else -> listOf(latin)
    }
    private fun cjkCount(r: List<TextBlockInfo>) = r.sumOf { b -> b.text.count { it.code in 0x3040..0x30FF || it.code in 0x4E00..0x9FFF || it.code in 0xAC00..0xD7AF } }
    private fun scriptOf(e: OcrEngine) = (e as MlKitScriptOcr).script
    suspend fun recognize(bmp: Bitmap, lang: String): List<TextBlockInfo>? {
        val engines = forLang(lang) ?: return null
        // Auto: try the script that won last time first; accept it when it clearly read real text (saves 3 of 4 OCR passes).
        if (lang == "auto" && lastScript.isNotEmpty()) {
            val first = engines.firstOrNull { scriptOf(it) == lastScript }
            if (first != null) {
                val r = first.recognize(bmp)
                val ok = if (lastScript == "latin") r.sumOf { it.text.length } >= 12 && cjkCount(r) == 0 else cjkCount(r) >= 6
                if (ok) return r
            }
        }
        var best: List<TextBlockInfo> = emptyList(); var bestScore = -1; var bestScript = lastScript
        for (e in engines) {
            val r = e.recognize(bmp)
            // CJK text read as Latin is garbage; weigh real CJK characters heavily so ja/zh/ko beats a noisy Latin read.
            val score = r.sumOf { it.text.length } + cjkCount(r) * 3
            if (score > bestScore + 5) { best = r; bestScore = score; bestScript = scriptOf(e) }
        }
        lastScript = bestScript
        return best
    }
    override suspend fun recognize(bmp: Bitmap) = recognize(bmp, "auto") ?: emptyList()
    override fun close() { latin.close(); ja.close(); zh.close(); ko.close() }
}

/** Offline translation with in-memory LRU cache. */
class Translator2 {
    private val cache = LruCache<String, String>(500)
    private val translators = HashMap<String, Translator>()
    var hits = 0; var misses = 0

    private fun get(src: String, tgt: String) = translators.getOrPut("$src>$tgt") {
        Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(tgt).build())
    }

    suspend fun ensureModels(src: String, tgt: String, wifiOnly: Boolean = false) {
        val c = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        get(src, tgt).downloadModelIfNeeded(c).await()
    }

    suspend fun detect(text: String): String? {
        val tag = LanguageIdentification.getClient().identifyLanguage(text).await()
        return if (tag == "und") null else tag.substringBefore('-')
    }

    suspend fun translate(src: String, tgt: String, text: String): String {
        if (src == tgt) return text
        if (src == "ja" && tgt == "en") Glossary.ja[text.trim()]?.let { return it }
        val key = Geometry.cacheKey(src, tgt, text)
        cache.get(key)?.let { hits++; return it }
        misses++
        val out = get(src, tgt).translate(text).await()
        cache.put(key, out); return out
    }
    fun close() { translators.values.forEach { it.close() }; translators.clear() }
}

/** Fixed translations for very common short Japanese UI/game labels, where offline MT is often wrong. */
object Glossary {
    val ja = mapOf(
        "イベント" to "Event", "閉じる" to "Close", "キャンセル" to "Cancel", "メニュー" to "Menu", "お知らせ" to "Notices",
        "更新情報" to "Update info", "開催情報" to "Event info", "不具合情報" to "Known issues", "開催中" to "Ongoing",
        "データ修復" to "Data repair", "お問い合わせ" to "Contact us", "設定" to "Settings", "はい" to "Yes", "いいえ" to "No",
        "戻る" to "Back", "決定" to "Confirm", "次へ" to "Next", "スキップ" to "Skip", "ログイン" to "Log in",
        "ガチャ" to "Gacha", "クエスト" to "Quest", "ショップ" to "Shop", "ミッション" to "Missions", "フレンド" to "Friends",
        "装備" to "Equipment", "キャラ" to "Characters", "ホーム" to "Home", "ストーリー" to "Story", "バトル" to "Battle",
        "受け取る" to "Claim", "一括受け取り" to "Claim all", "確認" to "Check", "閉じる " to "Close", "タイトルへ" to "To title",
        "まとめてダウンロード" to "Download all", "ダウンロード" to "Download", "アップデート" to "Update", "プロフィール" to "Profile",
        "ランキング" to "Ranking", "プレゼントボックス" to "Gift box", "プレゼント" to "Gifts", "開催決定" to "Event announced"
    )
}
