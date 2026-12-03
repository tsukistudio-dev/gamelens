package com.tsukistudio.gamelens
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView

/** Debug-only synthetic game-like dialog with Japanese text (CI end-to-end test).
 *  Extra "anim"=true cycles the dialogue every 2 s to test Auto mode on fast-changing scenes. */
class TestScreenActivity : Activity() {
    private val lines = listOf(
        "通知設定\n\nアラームとリマインダーの設定が許可されていないため、通知が通常よりも遅れて届くことがあります。\n\n設定アプリから許可してください。",
        "勇者よ、ついに来たか。\n\nこの先の洞窟には古の竜が眠っている。\n\n覚悟はいいか？",
        "アイテムを手に入れた！\n\n「ひかりの剣」を装備しますか？\n\nはい / いいえ",
        "レベルが上がった！\n\nHPが20ポイント回復した。\n\n次の町まではあと3km。"
    )
    private val h = Handler(Looper.getMainLooper())
    private var i = 0
    private var anim = false
    private lateinit var tv: TextView
    private val tick = object : Runnable {
        override fun run() {
            if (!anim) return
            i = (i + 1) % lines.size
            tv.text = lines[i]
            h.postDelayed(this, 2000)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        anim = intent.getBooleanExtra("anim", false)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(20, 20, 30)) }
        tv = TextView(this).apply {
            text = lines[0]
            textSize = 22f; setTextColor(Color.rgb(60, 60, 70)); setBackgroundColor(Color.WHITE); setPadding(48, 48, 48, 48)
            gravity = Gravity.CENTER
        }
        root.addView(tv, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { setMargins(40, 0, 40, 0) })
        setContentView(root)
        if (anim) h.postDelayed(tick, 2000)
    }

    override fun onDestroy() { h.removeCallbacks(tick); super.onDestroy() }
}
