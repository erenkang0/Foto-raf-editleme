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
    val isEmoji: Boolean,
    var visible: Boolean = true
) {
    fun deepCopy(): Sticker = Sticker(text, color, sizeFrac, xFrac, yFrac, isEmoji, visible)
}

/** Fotoğrafın üzerine bindirilen görsel katman. Bitmap'ler ayrıca önbelleklenir. */
class LayerImage(
    val uri: String,
    var xFrac: Float = 0.5f,
    var yFrac: Float = 0.5f,
    var widthFrac: Float = 0.5f,  // genişlik, çıktı genişliğine oranlı
    var opacity: Float = 1f,      // 0..1
    var visible: Boolean = true
) {
    fun deepCopy(): LayerImage = LayerImage(uri, xFrac, yFrac, widthFrac, opacity, visible)
}

/** Filtrenin nerede uygulanacağını belirleyen maske. */
class MaskState {
    companion object {
        const val TYPE_NONE = 0
        const val TYPE_BRUSH = 1
        const val TYPE_LINEAR = 2
        const val TYPE_RADIAL = 3
    }

    var type: Int = TYPE_NONE
    var invert: Boolean = false

    // Fırça maskesi
    val strokes: MutableList<Stroke> = ArrayList()

    // Doğrusal degrade
    var angle: Float = 0f       // derece
    var position: Float = 0.5f  // eksen boyunca merkez 0..1
    var feather: Float = 0.35f  // yumuşak geçiş 0.02..1

    // Radyal degrade
    var cx: Float = 0.5f
    var cy: Float = 0.5f
    var radius: Float = 0.45f   // max(outW,outH)'ye oranlı

    fun isActive(): Boolean = type != TYPE_NONE

    fun deepCopy(): MaskState {
        val m = MaskState()
        m.type = type
        m.invert = invert
        for (s in strokes) m.strokes.add(s.deepCopy())
        m.angle = angle
        m.position = position
        m.feather = feather
        m.cx = cx
        m.cy = cy
        m.radius = radius
        return m
    }
}

class EditState {
    // Seçili hazır filtre (0 = klasik liste, 1 = artistik liste)
    var presetListId: Int = 0
    var presetIndex: Int = 0
    var presetMatrix: FloatArray = ColorMatrixBuilder.IDENTITY.copyOf()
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
    var drawingsVisible: Boolean = true
    val stickers: MutableList<Sticker> = ArrayList()
    val layers: MutableList<LayerImage> = ArrayList()
    val mask: MaskState = MaskState()

    fun isOriginalPreset(): Boolean = presetListId == 0 && presetIndex == 0

    fun presetOnlyMatrix(): ColorMatrix =
        ColorMatrixBuilder.lerp(presetMatrix, presetIntensity)

    fun adjustOnlyMatrix(): ColorMatrix = ColorMatrixBuilder.single(adjust)

    fun combinedMatrix(): ColorMatrix {
        val cm = presetOnlyMatrix()
        cm.postConcat(adjustOnlyMatrix())
        return cm
    }

    fun deepCopy(): EditState {
        val s = EditState()
        s.presetListId = presetListId
        s.presetIndex = presetIndex
        s.presetMatrix = presetMatrix.copyOf()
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
        s.drawingsVisible = drawingsVisible
        for (st in stickers) s.stickers.add(st.deepCopy())
        for (l in layers) s.layers.add(l.deepCopy())
        val m = mask.deepCopy()
        s.mask.type = m.type
        s.mask.invert = m.invert
        s.mask.strokes.addAll(m.strokes)
        s.mask.angle = m.angle
        s.mask.position = m.position
        s.mask.feather = m.feather
        s.mask.cx = m.cx
        s.mask.cy = m.cy
        s.mask.radius = m.radius
        return s
    }
}
