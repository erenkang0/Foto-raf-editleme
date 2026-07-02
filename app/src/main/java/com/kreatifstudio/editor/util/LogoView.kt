package com.kreatifstudio.editor.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Uygulamanın logosu: degrade zeminli yuvarlatılmış kare içinde diyafram
 * (objektif) ve oynatma rozeti. Açılış animasyonunda kanatlar döndürülür.
 */
class LogoView(context: Context) : View(context) {

    var bladeRotation: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(235, 255, 255, 255)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFD60A.toInt()
    }
    private val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3D2E7C.toInt()
    }
    private val triPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = min(width, height).toFloat()
        if (s <= 0) return

        bgPaint.shader = LinearGradient(
            0f, 0f, s, s,
            0xFF7C6CFF.toInt(), 0xFF3D2E7C.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(RectF(0f, 0f, s, s), s * 0.28f, s * 0.28f, bgPaint)

        val cx = s / 2f
        val cy = s / 2f
        val rOuter = s * 0.32f
        strokePaint.strokeWidth = s * 0.055f
        canvas.drawCircle(cx, cy, rOuter, strokePaint)
        for (i in 0 until 6) {
            val a1 = Math.toRadians((60.0 * i) + bladeRotation)
            val a2 = Math.toRadians((60.0 * i) + 100.0 + bladeRotation)
            val x1 = cx + (cos(a1) * rOuter * 0.95).toFloat()
            val y1 = cy + (sin(a1) * rOuter * 0.95).toFloat()
            val x2 = cx + (cos(a2) * rOuter * 0.35).toFloat()
            val y2 = cy + (sin(a2) * rOuter * 0.35).toFloat()
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }

        val br = s * 0.16f
        val bx = s * 0.72f
        val by = s * 0.72f
        canvas.drawCircle(bx, by, br, badgePaint)
        triPath.reset()
        triPath.moveTo(bx - br * 0.32f, by - br * 0.5f)
        triPath.lineTo(bx - br * 0.32f, by + br * 0.5f)
        triPath.lineTo(bx + br * 0.55f, by)
        triPath.close()
        canvas.drawPath(triPath, triPaint)
    }
}
