package com.tsukistudio.gamelens
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.*
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent { MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
            Surface(Modifier.fillMaxSize()) { Home(prefs) } } }
    }

    @Composable fun isSystemInDarkTheme() = androidx.compose.foundation.isSystemInDarkTheme()

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Home(prefs: Prefs) {
        var src by remember { mutableStateOf(prefs.source) }
        var tgt by remember { mutableStateOf(prefs.target) }
        var auto by remember { mutableStateOf(prefs.autoMode) }
        var status by remember { mutableStateOf("") }
        var running by remember { mutableStateOf(CaptureService.running) }
        val scope = rememberCoroutineScope()
        val ctx = this

        val projLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == Activity.RESULT_OK && r.data != null) {
                val i = Intent(ctx, CaptureService::class.java).setAction(CaptureService.ACTION_START)
                    .putExtra(CaptureService.EXTRA_CODE, r.resultCode).putExtra(CaptureService.EXTRA_DATA, r.data)
                startForegroundService(i); running = true
                status = getString(R.string.status_running)
            } else status = getString(R.string.capture_denied)
        }
        val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleMedium)
            LangPicker(stringResource(R.string.source_lang), src, true) { src = it; prefs.source = it }
            LangPicker(stringResource(R.string.target_lang), tgt, false) { tgt = it; prefs.target = it }
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.auto_mode), Modifier.weight(1f))
                Switch(auto, { auto = it; prefs.autoMode = it })
            }
            HorizontalDivider()
            Text(stringResource(R.string.pro_title), style = MaterialTheme.typography.titleSmall)
            var isPro by remember { mutableStateOf(License.isPro(prefs)) }
            var key by remember { mutableStateOf(prefs.proKey) }
            var proMsg by remember { mutableStateOf<Int?>(null) }
            Text(stringResource(if (isPro) R.string.pro_active else R.string.pro_free), style = MaterialTheme.typography.bodySmall)
            if (!isPro) {
                OutlinedTextField(key, { key = it }, label = { Text(stringResource(R.string.license_key)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(onClick = {
                    proMsg = null
                    scope.launch {
                        val r = License.activate(prefs, key)
                        isPro = License.isPro(prefs)
                        proMsg = when (r) {
                            License.ActivateResult.OK -> R.string.license_ok
                            License.ActivateResult.INVALID -> R.string.license_invalid
                            License.ActivateResult.NO_PRODUCT -> R.string.license_noproduct
                            License.ActivateResult.NETWORK -> R.string.license_network
                        }
                    }
                }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.activate)) }
                proMsg?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
            }
            if (BuildConfig.KOFI_URL.isNotEmpty()) {
                TextButton(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.KOFI_URL))) }) {
                    Text(stringResource(R.string.support_kofi))
                }
            }
            Button(onClick = {
                status = getString(R.string.models_downloading)
                scope.launch {
                    try {
                        val t = Translator2()
                        // Auto: fetch the common game sources (Japanese, English) so the first tap is not a long wait.
                        val sources = if (src == "auto") listOf("ja", "en") else listOf(src)
                        for (s in sources) if (s != tgt) { status = getString(R.string.models_downloading) + " " + Languages.name(s); t.ensureModels(s, tgt) }
                        t.close()
                        status = getString(R.string.models_ready)
                    } catch (e: Exception) { status = getString(R.string.models_failed) + " (" + e.javaClass.simpleName + ")" }
                }
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.download_models)) }
            OutlinedButton(onClick = {
                status = "…"
                scope.launch { status = selfTest(if (src == "auto") "en" else src, tgt) }
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.selftest)) }
            if (!running) Button(onClick = {
                if (!Settings.canDrawOverlays(ctx)) {
                    status = getString(R.string.need_overlay)
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } else {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    projLauncher.launch((getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).createScreenCaptureIntent())
                }
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.start)) }
            else Button(onClick = {
                startService(Intent(ctx, CaptureService::class.java).setAction(CaptureService.ACTION_STOP))
                running = false; status = getString(R.string.status_idle)
            }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text(stringResource(R.string.stop)) }
            Text(if (status.isEmpty()) stringResource(if (running) R.string.status_running else R.string.status_idle) else status)
            Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun LangPicker(label: String, value: String, allowAuto: Boolean, onPick: (String) -> Unit) {
        var open by remember { mutableStateOf(false) }
        val shown = if (value == "auto") stringResource(R.string.auto_detect) else Languages.name(value)
        ExposedDropdownMenuBox(open, { open = it }) {
            OutlinedTextField(shown, {}, readOnly = true, label = { Text(label) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                modifier = Modifier.menuAnchor().fillMaxWidth())
            ExposedDropdownMenu(open, { open = false }) {
                if (allowAuto) DropdownMenuItem({ Text(stringResource(R.string.auto_detect)) }, { onPick("auto"); open = false })
                Languages.translatable.forEach { (c, n) -> DropdownMenuItem({ Text(n) }, { onPick(c); open = false }) }
            }
        }
    }

    /** Renders known English text into a bitmap, runs real OCR + translation, reports honestly. */
    private suspend fun selfTest(src: String, tgt: String): String = withContext(Dispatchers.Default) {
        try {
            val bmp = Bitmap.createBitmap(900, 260, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp); c.drawColor(Color.rgb(30, 30, 50))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 56f }
            c.drawText("Press START to begin", 40f, 110f, p); c.drawText("Quest: find the sword", 40f, 200f, p)
            val ocr = MlKitLatinOcr(); val t0 = System.currentTimeMillis()
            val blocks = ocr.recognize(bmp); val t1 = System.currentTimeMillis()
            ocr.close()
            val tr = Translator2(); tr.ensureModels(src, tgt)
            val outs = blocks.map { tr.translate(src, tgt, it.text) }; val t2 = System.currentTimeMillis(); tr.close()
            "OCR ${t1 - t0} ms, translate ${t2 - t1} ms\n" + blocks.zip(outs).joinToString("\n") { "${it.first.text}  →  ${it.second}" }
        } catch (e: Exception) { "Self-test failed: ${e.javaClass.simpleName}: ${e.message?.take(120)}" }
    }
}
