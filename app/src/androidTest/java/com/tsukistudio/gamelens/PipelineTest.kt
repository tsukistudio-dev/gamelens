package com.tsukistudio.gamelens
import android.graphics.*
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real ML Kit OCR + offline translation on a synthetic Japanese dialog. Needs internet once for models. */
@RunWith(AndroidJUnit4::class)
class PipelineTest {
    private fun japaneseBitmap(): Bitmap {
        val b = Bitmap.createBitmap(1200, 500, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(60, 60, 70); textSize = 56f }
        c.drawText("通知設定", 60f, 100f, p)
        c.drawText("アラームとリマインダーの設定が", 60f, 230f, p)
        c.drawText("許可されていないため、通知が遅れます。", 60f, 320f, p)
        return b
    }

    @Test fun japaneseOcrFindsText() = runBlocking {
        val ocr = MultiScriptOcr()
        val auto = ocr.recognize(japaneseBitmap(), "auto")!!
        Log.i("GL-TEST", "auto blocks=${auto.size} script=${ocr.lastScript} text=${auto.joinToString("|") { it.text }}")
        assertTrue("no text found", auto.isNotEmpty())
        assertEquals("ja", ocr.lastScript)
        val ja = ocr.recognize(japaneseBitmap(), "ja")!!
        assertTrue(ja.joinToString("").contains("通知") || ja.joinToString("").contains("アラーム"))
    }

    @Test fun languageIdAndTranslateJapaneseToArabic() = runBlocking {
        val tr = Translator2()
        val det = tr.detect("アラームとリマインダーの設定が許可されていないため、通知が遅れます。")
        Log.i("GL-TEST", "detected=$det")
        assertEquals("ja", det)
        tr.ensureModels("ja", "ar")
        val out = tr.translate("ja", "ar", "通知設定")
        Log.i("GL-TEST", "ja->ar: $out")
        assertTrue(out.isNotBlank())
        assertTrue("expected Arabic letters, got: $out", out.any { it in '\u0600'..'\u06FF' })
    }
}
