package com.tsukistudio.gamelens
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Debug-only test hook (CI end-to-end test). The shell triggers a capture with:
 *   adb shell am broadcast -n com.tsukistudio.gamelens/.TestHooksReceiver
 * This takes the exact same code path as tapping the floating bubble.
 * The overlay window is not visible to `uiautomator dump`, so coordinate taps
 * on the bubble are fragile; an explicit broadcast is deterministic.
 */
class TestHooksReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.hasExtra("region")) { Prefs(context).regionStr = intent.getStringExtra("region") ?: ""; Log.i("GL", "test hook: region=" + Prefs(context).regionStr) }
        if (intent.hasExtra("target")) { Prefs(context).target = intent.getStringExtra("target") ?: "ar"; Log.i("GL", "test hook: target=" + Prefs(context).target) }
        if (intent.hasExtra("source")) { Prefs(context).source = intent.getStringExtra("source") ?: "auto"; Log.i("GL", "test hook: source=" + Prefs(context).source) }
        if (intent.hasExtra("auto")) { Prefs(context).autoMode = intent.getBooleanExtra("auto", true); Log.i("GL", "test hook: auto=" + Prefs(context).autoMode) }
        if (intent.getBooleanExtra("clear", false)) { CaptureService.instance?.testClear(); return }
        if (intent.getBooleanExtra("setonly", false)) return
        val svc = CaptureService.instance
        Log.i("GL", "test hook: capture requested, service running=${svc != null}")
        svc?.testCapture()
    }
}
