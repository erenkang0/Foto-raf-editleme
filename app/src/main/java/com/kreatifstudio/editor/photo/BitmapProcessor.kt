package com.kreatifstudio.editor.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object BitmapProcessor {

    fun decode(resolver: ContentResolver, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val source = android.graphics.ImageDecoder.createSource(resolver, uri)
                var bmp = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val maxSide = max(w, h)
                    if (maxSide > maxDim) {
                        val scale = maxDim.toFloat() / maxSide
                        decoder.setTargetSize(
                            max(1, (w * scale).toInt()),
                            max(1, (h * scale).toInt())
                        )
                    }
                }
                if (bmp.config != Bitmap.Config.ARGB_8888) {
                    bmp = bmp.copy(Bitmap.Config.ARGB_8888, true)
                }
                bmp
            } else {
                decodeLegacy(resolver, uri, maxDim)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeLegacy(resolver: ContentResolver, uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        var sample = 1
        while (max(boundsOpts.outWidth, boundsOpts.outHeight) / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        val maxSide = max(bmp.width, bmp.height)
        if (maxSide > maxDim) {
            val scale = maxDim.toFloat() / maxSide
            bmp = Bitmap.createScaledBitmap(
                bmp,
                max(1, (bmp.width * scale).toInt()),
                max(1, (bmp.height * scale).toInt()),
                true
            )
        }
        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees != 0f) {
            val m = Matrix()
            m.postRotate(degrees)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        return bmp
    }

    fun noiseBitmap(size: Int = 128): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rnd = Random(42)
        val pixels = IntArray(size * size)
        for (i in pixels.indices) {
            val v = rnd.nextInt(256)
            pixels[i] = Color.argb(255, v, v, v)
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    /** Klasik Stack Blur (Mario Klingemann). Yeni bitmap döndürür. */
    fun stackBlur(sentBitmap: Bitmap, radiusIn: Int): Bitmap {
        val radius = radiusIn.coerceIn(1, 120)
        val bitmap = sentBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        var rsum: Int
        var gsum: Int
        var bsum: Int
        var x: Int
        var y: Int
        var i: Int
        var p: Int
        var yp: Int
        var yi: Int
        var yw: Int
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        i = 0
        while (i < 256 * divsum) {
            dv[i] = i / divsum
            i++
        }

        yi = 0
        yw = 0

        val stack = Array(div) { IntArray(3) }
        var stackpointer: Int
        var stackstart: Int
        var sir: IntArray
        var rbs: Int
        val r1 = radius + 1
        var routsum: Int
        var goutsum: Int
        var boutsum: Int
        var rinsum: Int
        var ginsum: Int
        var binsum: Int

        y = 0
        while (y < h) {
            bsum = 0; gsum = 0; rsum = 0
            boutsum = 0; goutsum = 0; routsum = 0
            binsum = 0; ginsum = 0; rinsum = 0
            i = -radius
            while (i <= radius) {
                p = pix[yi + min(wm, max(i, 0))]
                sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rbs = r1 - abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
                i++
            }
            stackpointer = radius

            x = 0
            while (x < w) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (y == 0) {
                    vmin[x] = min(x + radius + 1, wm)
                }
                p = pix[yw + vmin[x]]

                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi++
                x++
            }
            yw += w
            y++
        }

        x = 0
        while (x < w) {
            bsum = 0; gsum = 0; rsum = 0
            boutsum = 0; goutsum = 0; routsum = 0
            binsum = 0; ginsum = 0; rinsum = 0
            yp = -radius * w
            i = -radius
            while (i <= radius) {
                yi = max(0, yp) + x
                sir = stack[i + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                rbs = r1 - abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
                if (i < hm) {
                    yp += w
                }
                i++
            }
            yi = x
            stackpointer = radius
            y = 0
            while (y < h) {
                pix[yi] = (0xff000000.toInt()) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (x == 0) {
                    vmin[y] = min(y + r1, hm) * w
                }
                p = x + vmin[y]

                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi += w
                y++
            }
            x++
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
        return bitmap
    }

    /** Unsharp mask ile netleştirme. amount 0..1 */
    fun sharpen(src: Bitmap, amount: Float): Bitmap {
        if (amount <= 0.01f) return src
        val blurred = stackBlur(src, 3)
        val w = src.width
        val h = src.height
        val sp = IntArray(w * h)
        val bp = IntArray(w * h)
        src.getPixels(sp, 0, w, 0, 0, w, h)
        blurred.getPixels(bp, 0, w, 0, 0, w, h)
        val amt = amount * 1.5f
        for (i in sp.indices) {
            val s = sp[i]
            val bl = bp[i]
            val sr = (s shr 16) and 0xff
            val sg = (s shr 8) and 0xff
            val sb = s and 0xff
            val br = (bl shr 16) and 0xff
            val bg = (bl shr 8) and 0xff
            val bb = bl and 0xff
            val nr = (sr + ((sr - br) * amt).toInt()).coerceIn(0, 255)
            val ng = (sg + ((sg - bg) * amt).toInt()).coerceIn(0, 255)
            val nb = (sb + ((sb - bb) * amt).toInt()).coerceIn(0, 255)
            sp[i] = (s and 0xff000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(sp, 0, w, 0, 0, w, h)
        return out
    }
}

/**
 * Önizleme ve dışa aktarma için ortak çizim hattı. Geometri (döndürme,
 * çevirme, kırpma), renk matrisi, vinyet, gren, çizimler ve çıkartmalar
 * burada tek yerden uygulanır (WYSIWYG).
 */
object Renderer {

    fun outputSize(srcW: Int, srcH: Int, state: EditState): IntArray {
        val rot90 = state.rotation % 180 != 0
        val w = if (rot90) srcH else srcW
        val h = if (rot90) srcW else srcH
        val aspect = state.cropAspect ?: return intArrayOf(w, h)
        var cw = w.toFloat()
        var ch = cw / aspect
        if (ch > h) {
            ch = h.toFloat()
            cw = ch * aspect
        }
        return intArrayOf(max(1f, cw).toInt(), max(1f, ch).toInt())
    }

    /** Geometri (döndürme/çevirme/kırpma kapsaması) uygulanmış taban çizimi. */
    private fun drawBase(
        canvas: Canvas,
        bitmap: Bitmap,
        state: EditState,
        outW: Int,
        outH: Int,
        paint: Paint
    ) {
        canvas.save()
        canvas.translate(outW / 2f, outH / 2f)
        canvas.rotate(state.rotation + state.fineRotation)
        canvas.scale(if (state.flipH) -1f else 1f, if (state.flipV) -1f else 1f)

        val rad = Math.toRadians(state.fineRotation.toDouble())
        val cosA = abs(cos(rad))
        val sinA = abs(sin(rad))
        val rot90 = state.rotation % 180 != 0
        val iw = (if (rot90) bitmap.height else bitmap.width).toFloat()
        val ih = (if (rot90) bitmap.width else bitmap.height).toFloat()
        val neededW = (outW * cosA + outH * sinA).toFloat()
        val neededH = (outW * sinA + outH * cosA).toFloat()
        val scale = max(neededW / iw, neededH / ih)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, -bitmap.width / 2f, -bitmap.height / 2f, paint)
        canvas.restore()
    }

    /** Fırça maskesini (yumuşak beyaz vuruşlar) bitmap olarak üretir. */
    fun buildBrushMask(mask: MaskState, outW: Int, outH: Int): Bitmap {
        val maxSide = 640
        val scale = if (max(outW, outH) > maxSide) maxSide.toFloat() / max(outW, outH) else 1f
        val w = max(1, (outW * scale).toInt())
        val h = max(1, (outH * scale).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.WHITE
        for (stroke in mask.strokes) {
            if (stroke.points.size < 2) continue
            paint.strokeWidth = stroke.widthFrac * min(w, h)
            paint.maskFilter = android.graphics.BlurMaskFilter(
                (paint.strokeWidth * 0.4f).coerceAtLeast(1f),
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
            if (stroke.points.size < 4) {
                canvas.drawPoint(stroke.points[0] * w, stroke.points[1] * h, paint)
                continue
            }
            val path = Path()
            var px = stroke.points[0] * w
            var py = stroke.points[1] * h
            path.moveTo(px, py)
            var i = 2
            while (i + 1 < stroke.points.size) {
                val nx = stroke.points[i] * w
                val ny = stroke.points[i + 1] * h
                path.quadTo(px, py, (px + nx) / 2f, (py + ny) / 2f)
                px = nx
                py = ny
                i += 2
            }
            path.lineTo(px, py)
            canvas.drawPath(path, paint)
        }
        return bmp
    }

    /** Maske alfasını DST_IN/DST_OUT ile katmana uygular. */
    private fun drawMaskAlpha(canvas: Canvas, mask: MaskState, outW: Int, outH: Int, brushMask: Bitmap?) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.xfermode = android.graphics.PorterDuffXfermode(
            if (mask.invert) android.graphics.PorterDuff.Mode.DST_OUT
            else android.graphics.PorterDuff.Mode.DST_IN
        )
        when (mask.type) {
            MaskState.TYPE_BRUSH -> {
                if (brushMask != null) {
                    canvas.drawBitmap(
                        brushMask, null,
                        android.graphics.RectF(0f, 0f, outW.toFloat(), outH.toFloat()),
                        paint
                    )
                } else {
                    canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
                }
            }
            MaskState.TYPE_LINEAR -> {
                val a = Math.toRadians(mask.angle.toDouble())
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                var minP = Float.MAX_VALUE
                var maxP = -Float.MAX_VALUE
                val xs = floatArrayOf(0f, outW.toFloat(), 0f, outW.toFloat())
                val ys = floatArrayOf(0f, 0f, outH.toFloat(), outH.toFloat())
                for (i in 0 until 4) {
                    val p = xs[i] * dx + ys[i] * dy
                    if (p < minP) minP = p
                    if (p > maxP) maxP = p
                }
                val span = (maxP - minP).coerceAtLeast(1f)
                val center = minP + mask.position * span
                val half = (mask.feather.coerceIn(0.02f, 1f) * span) / 2f
                val g = android.graphics.LinearGradient(
                    (center - half) * dx, (center - half) * dy,
                    (center + half) * dx, (center + half) * dy,
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP
                )
                paint.shader = g
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
            }
            MaskState.TYPE_RADIAL -> {
                val r = (mask.radius.coerceIn(0.05f, 2f)) * max(outW, outH)
                val feather = mask.feather.coerceIn(0.02f, 0.98f)
                val g = RadialGradient(
                    mask.cx * outW, mask.cy * outH, r,
                    intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f - feather, 1f),
                    Shader.TileMode.CLAMP
                )
                paint.shader = g
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
            }
        }
    }

    fun render(
        canvas: Canvas,
        bitmap: Bitmap,
        state: EditState,
        outW: Int,
        outH: Int,
        noise: Bitmap?,
        layerBitmaps: Map<String, Bitmap> = emptyMap(),
        brushMask: Bitmap? = null
    ) {
        if (state.mask.isActive()) {
            // Maske dışı: yalnızca genel ayarlar; maske içi: filtre + ayarlar
            val basePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            basePaint.colorFilter = ColorMatrixColorFilter(state.adjustOnlyMatrix())
            drawBase(canvas, bitmap, state, outW, outH, basePaint)

            val sc = canvas.saveLayer(0f, 0f, outW.toFloat(), outH.toFloat(), null)
            val filteredPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            filteredPaint.colorFilter = ColorMatrixColorFilter(state.combinedMatrix())
            drawBase(canvas, bitmap, state, outW, outH, filteredPaint)
            drawMaskAlpha(canvas, state.mask, outW, outH, brushMask)
            canvas.restoreToCount(sc)
        } else {
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            paint.colorFilter = ColorMatrixColorFilter(state.combinedMatrix())
            drawBase(canvas, bitmap, state, outW, outH, paint)
        }

        if (state.vignette > 0.01f) {
            val vp = Paint(Paint.ANTI_ALIAS_FLAG)
            val cx = outW / 2f
            val cy = outH / 2f
            val radius = (hypot(outW.toDouble(), outH.toDouble()) / 2.0).toFloat()
            val alpha = (state.vignette * 200f).toInt().coerceIn(0, 255)
            vp.shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), vp)
        }

        if (state.grain > 0.01f && noise != null) {
            val gp = Paint()
            gp.shader = BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            gp.alpha = (state.grain * 80f).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), gp)
        }

        for (layer in state.layers) {
            if (!layer.visible) continue
            val bmp = layerBitmaps[layer.uri] ?: continue
            drawLayer(canvas, layer, bmp, outW, outH)
        }

        if (state.drawingsVisible) {
            for (stroke in state.strokes) {
                drawStroke(canvas, stroke, outW, outH)
            }
        }
        for (sticker in state.stickers) {
            if (sticker.visible) drawSticker(canvas, sticker, outW, outH)
        }
    }

    fun drawLayer(canvas: Canvas, layer: LayerImage, bmp: Bitmap, outW: Int, outH: Int) {
        val w = layer.widthFrac * outW
        val h = w * bmp.height / bmp.width.coerceAtLeast(1)
        val cx = layer.xFrac * outW
        val cy = layer.yFrac * outH
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        paint.alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(
            bmp, null,
            android.graphics.RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f),
            paint
        )
    }

    fun layerHalfSize(layer: LayerImage, bmp: Bitmap?, outW: Int, outH: Int): FloatArray {
        val w = layer.widthFrac * outW
        val h = if (bmp != null && bmp.width > 0) w * bmp.height / bmp.width else w
        return floatArrayOf(w / 2f + 8f, h / 2f + 8f)
    }

    fun drawStroke(canvas: Canvas, stroke: Stroke, outW: Int, outH: Int) {
        if (stroke.points.size < 4) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = stroke.color
        paint.strokeWidth = stroke.widthFrac * min(outW, outH)
        val path = Path()
        var px = stroke.points[0] * outW
        var py = stroke.points[1] * outH
        path.moveTo(px, py)
        var i = 2
        while (i + 1 < stroke.points.size) {
            val nx = stroke.points[i] * outW
            val ny = stroke.points[i + 1] * outH
            path.quadTo(px, py, (px + nx) / 2f, (py + ny) / 2f)
            px = nx
            py = ny
            i += 2
        }
        path.lineTo(px, py)
        canvas.drawPath(path, paint)
    }

    fun drawSticker(canvas: Canvas, sticker: Sticker, outW: Int, outH: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = sticker.sizeFrac * min(outW, outH)
        paint.color = sticker.color
        if (!sticker.isEmoji) {
            paint.setShadowLayer(paint.textSize * 0.06f, 0f, paint.textSize * 0.04f, Color.argb(160, 0, 0, 0))
            paint.isFakeBoldText = true
        }
        val x = sticker.xFrac * outW
        val y = sticker.yFrac * outH
        val w = paint.measureText(sticker.text)
        canvas.drawText(sticker.text, x - w / 2f, y + paint.textSize * 0.35f, paint)
    }

    fun stickerHalfSize(sticker: Sticker, outW: Int, outH: Int): FloatArray {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = sticker.sizeFrac * min(outW, outH)
        val w = paint.measureText(sticker.text)
        return floatArrayOf(w / 2f + 12f, paint.textSize / 2f + 12f)
    }
}
