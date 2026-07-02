package com.kreatifstudio.editor.util

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

object Ui {

    const val BG = 0xFF101014.toInt()
    const val PANEL = 0xFF1A1A22.toInt()
    const val PANEL_LIGHT = 0xFF262630.toInt()
    const val ACCENT = 0xFF7C6CFF.toInt()
    const val TEXT = 0xFFF2F2F7.toInt()
    const val TEXT_DIM = 0xFF9A9AA5.toInt()

    val PALETTE = intArrayOf(
        Color.WHITE,
        Color.BLACK,
        0xFFFF3B30.toInt(),
        0xFFFF9500.toInt(),
        0xFFFFD60A.toInt(),
        0xFF34C759.toInt(),
        0xFF00C7BE.toInt(),
        0xFF0A84FF.toInt(),
        0xFF5E5CE6.toInt(),
        0xFFBF5AF2.toInt(),
        0xFFFF2D92.toInt(),
        0xFF8E8E93.toInt()
    )

    val EMOJIS = listOf(
        "😀", "😂", "😍", "😎", "🥳", "😜", "🤩", "😇", "🥰", "😭", "🤔", "😴",
        "🔥", "✨", "⭐", "🌟", "💯", "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤",
        "👍", "👏", "🙌", "💪", "✌️", "🤘", "👑", "💎", "🎉", "🎊", "🎈", "🎁",
        "🌸", "🌈", "☀️", "🌙", "⚡", "❄️", "🍕", "🍩", "☕", "🎵", "📷", "🚀"
    )

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics
        ).toInt()

    fun rounded(color: Int, radius: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }

    fun chip(context: Context, text: String, selected: Boolean): TextView {
        val tv = TextView(context)
        tv.text = text
        tv.setTextColor(if (selected) Color.WHITE else TEXT_DIM)
        tv.textSize = 13f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.gravity = Gravity.CENTER
        val padH = dp(context, 14f)
        val padV = dp(context, 8f)
        tv.setPadding(padH, padV, padH, padV)
        tv.background = rounded(
            if (selected) ACCENT else PANEL_LIGHT,
            dp(context, 18f).toFloat()
        )
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(dp(context, 4f), dp(context, 6f), dp(context, 4f), dp(context, 6f))
        tv.layoutParams = lp
        return tv
    }

    fun toolButton(context: Context, text: String): TextView {
        val tv = TextView(context)
        tv.text = text
        tv.setTextColor(TEXT)
        tv.textSize = 13f
        tv.gravity = Gravity.CENTER
        val padH = dp(context, 14f)
        val padV = dp(context, 10f)
        tv.setPadding(padH, padV, padH, padV)
        tv.background = rounded(PANEL_LIGHT, dp(context, 12f).toFloat())
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(dp(context, 4f), dp(context, 4f), dp(context, 4f), dp(context, 4f))
        tv.layoutParams = lp
        return tv
    }
}
