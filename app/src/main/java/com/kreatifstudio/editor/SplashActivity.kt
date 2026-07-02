package com.kreatifstudio.editor

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.kreatifstudio.editor.util.LogoView
import com.kreatifstudio.editor.util.Ui

/** Animasyonlu açılış ekranı: logo büyüyüp belirir, diyafram kanatları döner. */
class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var navigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c: Context = this

        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF15121F.toInt(), 0xFF101014.toInt(), 0xFF0D1420.toInt())
        )

        val logo = LogoView(c)
        val logoSize = Ui.dp(c, 132f)
        logo.layoutParams = LinearLayout.LayoutParams(logoSize, logoSize)
        root.addView(logo)

        val title = TextView(c)
        title.text = "Kreatif Studio"
        title.setTextColor(Ui.TEXT)
        title.textSize = 28f
        title.typeface = Typeface.DEFAULT_BOLD
        title.gravity = Gravity.CENTER
        title.setPadding(0, Ui.dp(c, 20f), 0, 0)
        root.addView(title)

        val subtitle = TextView(c)
        subtitle.text = "Fotoğraf & Video Stüdyosu"
        subtitle.setTextColor(Ui.TEXT_DIM)
        subtitle.textSize = 14f
        subtitle.gravity = Gravity.CENTER
        subtitle.setPadding(0, Ui.dp(c, 4f), 0, 0)
        root.addView(subtitle)

        setContentView(root)

        logo.alpha = 0f
        title.alpha = 0f
        subtitle.alpha = 0f

        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 1000
        anim.interpolator = DecelerateInterpolator()
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            logo.alpha = t
            logo.scaleX = 0.6f + 0.4f * t
            logo.scaleY = 0.6f + 0.4f * t
            logo.bladeRotation = t * 120f
            title.alpha = t
            subtitle.alpha = (t - 0.4f).coerceIn(0f, 1f) / 0.6f
        }
        anim.start()

        handler.postDelayed({ goHome() }, 1500)
        root.setOnClickListener { goHome() }
    }

    private fun goHome() {
        if (navigated || isFinishing) return
        navigated = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}
