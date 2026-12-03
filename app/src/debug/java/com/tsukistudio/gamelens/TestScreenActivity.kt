package com.tsukistudio.gamelens
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import android.view.View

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
        if (intent.getBooleanExtra("vn", false)) { setContentView(visualNovel()); return }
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

    /** Visual-novel style scene: sky gradient, character silhouette, name tag, bottom dialogue box. */
    private fun visualNovel(): FrameLayout {
        val root = FrameLayout(this)
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(255, 170, 120), Color.rgb(90, 70, 150)))
        val body = View(this).apply { background = GradientDrawable().apply { setColor(Color.rgb(40, 30, 60)); cornerRadii = floatArrayOf(300f,300f,300f,300f,0f,0f,0f,0f) } }
        root.addView(body, FrameLayout.LayoutParams(620, 1100, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 520 })
        val head = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(250, 220, 200)) } }
        root.addView(head, FrameLayout.LayoutParams(340, 340, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = 560 })
        val name = TextView(this).apply { text = "さくら"; textSize = 20f; setTextColor(Color.WHITE); setPadding(40, 14, 40, 14)
            background = GradientDrawable().apply { setColor(Color.rgb(200, 70, 110)); cornerRadius = 24f } }
        root.addView(name, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { leftMargin = 60; bottomMargin = 440 })
        val box = TextView(this).apply {
            text = "先輩、今日の放課後は空いていますか？\n\nあの…一緒に桜を見に行きたいんです。"
            textSize = 22f; setTextColor(Color.WHITE); setPadding(56, 48, 56, 48)
            background = GradientDrawable().apply { setColor(Color.argb(230, 20, 20, 50)); cornerRadius = 36f; setStroke(4, Color.rgb(240, 200, 120)) }
        }
        root.addView(box, FrameLayout.LayoutParams(-1, 380, Gravity.BOTTOM).apply { setMargins(40, 0, 40, 100) })
        return root
    }

    override fun onDestroy() { h.removeCallbacks(tick); super.onDestroy() }
}
