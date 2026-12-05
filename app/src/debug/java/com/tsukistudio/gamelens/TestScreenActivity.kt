package com.tsukistudio.gamelens
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView

/** Debug-only synthetic game-like dialog with Japanese text (CI end-to-end test). */
class TestScreenActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(20, 20, 30)) }
        val tv = TextView(this).apply {
            text = "通知設定\n\nアラームとリマインダーの設定が許可されていないため、通知が通常よりも遅れて届くことがあります。\n\n設定アプリから許可してください。"
            textSize = 22f; setTextColor(Color.rgb(60, 60, 70)); setBackgroundColor(Color.WHITE); setPadding(48, 48, 48, 48)
            gravity = Gravity.CENTER
        }
        root.addView(tv, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { setMargins(40, 0, 40, 0) })
        setContentView(root)
    }
}
