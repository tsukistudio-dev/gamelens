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
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

data class TextBlockInfo(val text: String, val box: Rect)

/** Pluggable OCR interface (more engines come in Phase 4). */
interface OcrEngine { suspend fun recognize(bmp: Bitmap): List<TextBlockInfo>; fun close() }

/** ML Kit Latin-script OCR. Does NOT read Arabic/CJK/Devanagari; those need other recognizers. */
class MlKitLatinOcr : OcrEngine {
    private val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    override suspend fun recognize(bmp: Bitmap): List<TextBlockInfo> {
        val r = rec.process(InputImage.fromBitmap(bmp, 0)).await()
        return r.textBlocks.mapNotNull { b ->
            val box = b.boundingBox ?: return@mapNotNull null
            val txt = b.lines.joinToString(" ") { it.text }
            if (Geometry.isMeaningful(txt, box.width(), box.height())) TextBlockInfo(txt, box) else null
        }.sortedWith(compareBy({ it.box.top / 40 }, { it.box.left }))
    }
    override fun close() = rec.close()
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
        val key = Geometry.cacheKey(src, tgt, text)
        cache.get(key)?.let { hits++; return it }
        misses++
        val out = get(src, tgt).translate(text).await()
        cache.put(key, out); return out
    }
    fun close() { translators.values.forEach { it.close() }; translators.clear() }
}
