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
        if (intent.getBooleanExtra("menu", false)) { requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE; setContentView(menuScreen()); return }
        if (intent.getBooleanExtra("notif", false)) { setContentView(notifScreen()); return }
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

    /** Synthetic (mock, not a real game) landscape game menu: title bar, three tabs, list rows with tags, close button. */
    private fun menuScreen(): FrameLayout {
        fun box(c: Int, r: Float) = GradientDrawable().apply { setColor(c); cornerRadius = r }
        fun tv(t: String, sp: Float, col: Int, bold: Boolean = false) = TextView(this).apply { text = t; textSize = sp; setTextColor(col)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD) }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(40, 30, 50)) }
        val dlg = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; background = box(Color.rgb(250, 245, 235), 24f) }
        val title = tv("お知らせ", 20f, Color.WHITE, true).apply { setPadding(40, 14, 40, 14); background = box(Color.rgb(40, 90, 170), 0f) }
        dlg.addView(title, android.widget.LinearLayout.LayoutParams(-1, -2))
        val tabs = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
        for ((i, t) in listOf("更新情報", "開催情報", "不具合情報").withIndex())
            tabs.addView(tv(t, 14f, if (i == 1) Color.WHITE else Color.rgb(60, 60, 80), true).apply { gravity = Gravity.CENTER; setPadding(10, 18, 10, 18)
                background = box(if (i == 1) Color.rgb(230, 120, 40) else Color.rgb(200, 205, 220), 12f) }, android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(8, 12, 8, 12) })
        dlg.addView(tabs, android.widget.LinearLayout.LayoutParams(-1, -2))
        val rows = listOf("12月深淵討伐戦 開催決定！" to "2026/12/01", "新キャラクター登場ガチャ開催のお知らせ" to "2026/11/28", "冬のログインボーナス実施のお知らせ" to "2026/11/25")
        for ((t, d) in rows) {
            val row = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 14, 20, 14) }
            row.addView(tv("イベント", 12f, Color.WHITE, true).apply { setPadding(14, 4, 14, 4); background = box(Color.rgb(50, 160, 90), 8f) })
            row.addView(tv(t, 16f, Color.rgb(30, 30, 40)).apply { setPadding(24, 0, 0, 0) }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(tv(d, 12f, Color.rgb(110, 110, 120)))
            dlg.addView(row, android.widget.LinearLayout.LayoutParams(-1, -2))
        }
        val close = tv("閉じる", 16f, Color.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(60, 14, 60, 14); background = box(Color.rgb(90, 90, 130), 30f) }
        dlg.addView(close, android.widget.LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, 16, 0, 20) })
        root.addView(dlg, FrameLayout.LayoutParams(1500, -2, Gravity.CENTER))
        return root
    }

    /** Store-shot scene: a phone screen with Japanese notification cards (mock, drawn here; real system shade covers app overlays). */
    private fun notifScreen(): FrameLayout {
        val root = FrameLayout(this)
        root.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(30, 40, 90), Color.rgb(120, 60, 130)))
        val col = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        val cards = listOf(
            "ゲーム通知" to "アラームとリマインダーの設定が許可されていないため、通知が通常よりも遅れて届くことがあります。",
            "イベント開催中" to "新しいイベントが始まりました！",
            "フレンド申請" to "さくらさんがあなたにフレンド申請を送りました。")
        for ((t, b) in cards) {
            val card = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(48, 36, 48, 40)
                background = GradientDrawable().apply { setColor(Color.rgb(245, 245, 250)); cornerRadius = 48f } }
            card.addView(TextView(this).apply { text = t; textSize = 20f; setTextColor(Color.rgb(20, 20, 30)); setTypeface(typeface, android.graphics.Typeface.BOLD) })
            card.addView(TextView(this).apply { text = b; textSize = 17f; setTextColor(Color.rgb(70, 70, 85)); setPadding(0, 16, 0, 0) })
            col.addView(card, android.widget.LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, 64) })
        }
        root.addView(col, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(40, 560, 40, 0) })
        return root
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
