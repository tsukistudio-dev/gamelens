package com.tsukistudio.gamelens
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GameLens Pro licensing (docs/PRO_SPEC.md).
 * Pro = pre-unlocked build (BuildConfig.PRO_UNLOCKED, the private Gumroad build)
 * or a Gumroad license key verified within the last 30 days. Works offline in between.
 * The Gumroad check is server-side; there is no client secret to protect.
 */
object License {
    private const val VERIFY_URL = "https://api.gumroad.com/v2/licenses/verify"
    private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000

    fun isPro(p: Prefs): Boolean {
        if (BuildConfig.PRO_UNLOCKED) return true
        return p.proKey.isNotEmpty() && p.proOkUntil > System.currentTimeMillis()
    }

    enum class ActivateResult { OK, INVALID, NO_PRODUCT, NETWORK }

    /** Verifies a key with Gumroad and caches the result for 30 days. */
    suspend fun activate(p: Prefs, key: String): ActivateResult = withContext(Dispatchers.IO) {
        if (BuildConfig.GUMROAD_PRODUCT_ID.isEmpty()) return@withContext ActivateResult.NO_PRODUCT
        val k = key.trim()
        if (k.isEmpty()) return@withContext ActivateResult.INVALID
        try {
            val conn = (URL(VERIFY_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true; connectTimeout = 15000; readTimeout = 15000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            val body = "product_id=" + java.net.URLEncoder.encode(BuildConfig.GUMROAD_PRODUCT_ID, "UTF-8") + "&license_key=" +
                java.net.URLEncoder.encode(k, "UTF-8")
            conn.outputStream.use { it.write(body.toByteArray()) }
            val resp = conn.inputStream.bufferedReader().readText()
            val ok = JSONObject(resp).optBoolean("success", false)
            if (ok) {
                p.proKey = k; p.proOkUntil = System.currentTimeMillis() + THIRTY_DAYS_MS
                Log.i("GL", "license: activated, cached 30 days")
                ActivateResult.OK
            } else ActivateResult.INVALID
        } catch (e: Exception) {
            Log.e("GL", "license: verify failed", e)
            ActivateResult.NETWORK
        }
    }
}
