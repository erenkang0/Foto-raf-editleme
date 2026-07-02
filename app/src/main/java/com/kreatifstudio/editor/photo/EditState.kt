package com.kreatifstudio.editor.photo

import android.graphics.ColorMatrix
import com.kreatifstudio.editor.filters.ColorMatrixBuilder
import com.kreatifstudio.editor.filters.FilterParams

class Stroke(
    val points: MutableList<Float>, // x0,y0,x1,y1... (çıktı alanına oranlı 0..1)
    val color: Int,
    val widthFrac: Float
) {
    fun deepCopy(): Stroke = Stroke(ArrayList(points), color, widthFrac)
}

class Sticker(
    var text: String,
    var color: Int,
    var sizeFrac: Float,   // min(outW,outH)'ye oranlı
    var xFrac: Float,      // 0..1
    var yFrac: Float,      // 0..1
    val isEmoji: Boolean
) {
    fun deepCopy(): Sticker = Sticker(text, color, sizeFrac, xFrac, yFrac, isEmoji)
}

class EditState {
    var presetIndex: Int = 0
    var presetParams: FilterParams = FilterParams()
    var presetIntensity: Float = 1f
    var adjust: FilterParams = FilterParams()

    var vignette: Float = 0f   // 0..1
    var grain: Float = 0f      // 0..1
    var blur: Float = 0f       // 0..25 (önizleme pikseli)
    var sharpen: Float = 0f    // 0..1

    var rotation: Int = 0          // 0/90/180/270
    var fineRotation: Float = 0f   // -45..45
    var flipH: Boolean = false
    var flipV: Boolean = false
    var cropAspect: Float? = null  // null = tam kare (kırpma yok)

    val strokes: MutableList<Stroke> = ArrayList()
    val stickers: MutableList<Sticker> = ArrayList()

    fun combinedMatrix(): ColorMatrix {
        val cm = ColorMatrixBuilder.single(presetParams.scaled(presetIntensity))
        cm.postConcat(ColorMatrixBuilder.single(adjust))
        return cm
    }

    fun deepCopy(): EditState {
        val s = EditState()
        s.presetIndex = presetIndex
        s.presetParams = presetParams.deepCopy()
        s.presetIntensity = presetIntensity
        s.adjust = adjust.deepCopy()
        s.vignette = vignette
        s.grain = grain
        s.blur = blur
        s.sharpen = sharpen
        s.rotation = rotation
        s.fineRotation = fineRotation
        s.flipH = flipH
        s.flipV = flipV
        s.cropAspect = cropAspect
        for (st in strokes) s.strokes.add(st.deepCopy())
        for (st in stickers) s.stickers.add(st.deepCopy())
        return s
    }
}
