package com.kreatifstudio.editor.filters

import android.graphics.ColorMatrix
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Tüm renk düzenleme parametreleri. Hem hazır filtreler hem de kullanıcı
 * ayarları bu yapıyla ifade edilir; tek bir ColorMatrix'e derlenir.
 */
data class FilterParams(
    var brightness: Float = 0f,   // -1..1
    var exposure: Float = 0f,     // -1..1
    var contrast: Float = 0f,     // -1..1
    var saturation: Float = 0f,   // -1..1 (1'den sapma)
    var temperature: Float = 0f,  // -1..1 (sıcak +)
    var tint: Float = 0f,         // -1..1 (magenta +)
    var hue: Float = 0f,          // derece
    var sepia: Float = 0f,        // 0..1
    var invert: Float = 0f,       // 0..1
    var gainR: Float = 1f,
    var gainG: Float = 1f,
    var gainB: Float = 1f,
    var fade: Float = 0f          // 0..1
) {
    fun scaled(f: Float): FilterParams = FilterParams(
        brightness = brightness * f,
        exposure = exposure * f,
        contrast = contrast * f,
        saturation = (saturation * f).coerceAtLeast(-1f),
        temperature = temperature * f,
        tint = tint * f,
        hue = hue * f,
        sepia = (sepia * f).coerceIn(0f, 1f),
        invert = (invert * f).coerceIn(0f, 1f),
        gainR = 1f + (gainR - 1f) * f,
        gainG = 1f + (gainG - 1f) * f,
        gainB = 1f + (gainB - 1f) * f,
        fade = (fade * f).coerceIn(0f, 1f)
    )

    fun deepCopy(): FilterParams = copy()
}

object ColorMatrixBuilder {

    fun single(p: FilterParams): ColorMatrix {
        val cm = ColorMatrix()
        val sat = (1f + p.saturation).coerceIn(0f, 4f)
        if (sat != 1f) {
            val m = ColorMatrix()
            m.setSaturation(sat)
            cm.postConcat(m)
        }
        if (p.hue != 0f) {
            cm.postConcat(hueMatrix(p.hue))
        }
        if (p.sepia > 0f) {
            cm.postConcat(sepiaMatrix(p.sepia))
        }
        val exposureGain = 2.0.pow(p.exposure.toDouble()).toFloat()
        val c = (1f + p.contrast).coerceAtLeast(0f)
        val fadeScale = 1f - 0.35f * p.fade
        val rScale = exposureGain * c * fadeScale * p.gainR *
            (1f + 0.25f * p.temperature) * (1f + 0.10f * p.tint)
        val gScale = exposureGain * c * fadeScale * p.gainG * (1f - 0.15f * p.tint)
        val bScale = exposureGain * c * fadeScale * p.gainB *
            (1f - 0.25f * p.temperature) * (1f + 0.10f * p.tint)
        val offset = p.brightness * 150f - (c - 1f) * 127.5f + p.fade * 30f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    rScale, 0f, 0f, 0f, offset,
                    0f, gScale, 0f, 0f, offset,
                    0f, 0f, bScale, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        if (p.invert > 0f) {
            val inv = p.invert
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f - 2f * inv, 0f, 0f, 0f, 255f * inv,
                        0f, 1f - 2f * inv, 0f, 0f, 255f * inv,
                        0f, 0f, 1f - 2f * inv, 0f, 255f * inv,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        return cm
    }

    fun combine(first: FilterParams, second: FilterParams): ColorMatrix {
        val cm = single(first)
        cm.postConcat(single(second))
        return cm
    }

    /**
     * Android ColorMatrix (4x5, 0..255 ofset) -> OpenGL 4x4 sütun-öncelikli
     * matris (0..1 renk uzayı). Media3 RgbMatrix efekti için kullanılır.
     */
    fun toGlMatrix(cm: ColorMatrix): FloatArray {
        val a = cm.array
        return floatArrayOf(
            a[0], a[5], a[10], a[15],
            a[1], a[6], a[11], a[16],
            a[2], a[7], a[12], a[17],
            a[3] + a[4] / 255f, a[8] + a[9] / 255f, a[13] + a[14] / 255f, a[18] + a[19] / 255f
        )
    }

    private fun hueMatrix(degrees: Float): ColorMatrix {
        val value = degrees / 180f * Math.PI.toFloat()
        val cosVal = cos(value)
        val sinVal = sin(value)
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        return ColorMatrix(
            floatArrayOf(
                lumR + cosVal * (1f - lumR) + sinVal * (-lumR),
                lumG + cosVal * (-lumG) + sinVal * (-lumG),
                lumB + cosVal * (-lumB) + sinVal * (1f - lumB), 0f, 0f,
                lumR + cosVal * (-lumR) + sinVal * 0.143f,
                lumG + cosVal * (1f - lumG) + sinVal * 0.140f,
                lumB + cosVal * (-lumB) + sinVal * (-0.283f), 0f, 0f,
                lumR + cosVal * (-lumR) + sinVal * (-(1f - lumR)),
                lumG + cosVal * (-lumG) + sinVal * lumG,
                lumB + cosVal * (1f - lumB) + sinVal * lumB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun sepiaMatrix(amount: Float): ColorMatrix {
        val a = amount.coerceIn(0f, 1f)
        val inv = 1f - a
        return ColorMatrix(
            floatArrayOf(
                inv + a * 0.393f, a * 0.769f, a * 0.189f, 0f, 0f,
                a * 0.349f, inv + a * 0.686f, a * 0.168f, 0f, 0f,
                a * 0.272f, a * 0.534f, inv + a * 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }
}

class FilterPreset(val name: String, val params: FilterParams)

/**
 * 40 temel reçete x 4 yoğunluk + Orijinal = 161 hazır filtre.
 * Aynı reçeteler hem fotoğraf (ColorMatrix) hem video (Media3 RgbMatrix)
 * tarafında kullanılır.
 */
object FilterPack {

    val presets: List<FilterPreset> by lazy { build() }

    private fun build(): List<FilterPreset> {
        val list = ArrayList<FilterPreset>(170)
        list.add(FilterPreset("Orijinal", FilterParams()))
        val bases = listOf(
            "Canlı" to FilterParams(saturation = 0.35f, contrast = 0.12f),
            "Sıcak" to FilterParams(temperature = 0.5f),
            "Soğuk" to FilterParams(temperature = -0.5f),
            "Sepya" to FilterParams(sepia = 1f),
            "Mono" to FilterParams(saturation = -1f),
            "Mono Kontrast" to FilterParams(saturation = -1f, contrast = 0.35f),
            "Gümüş" to FilterParams(saturation = -1f, brightness = 0.08f, contrast = -0.1f),
            "Soluk" to FilterParams(fade = 0.8f, brightness = 0.06f),
            "Mat" to FilterParams(contrast = -0.15f, saturation = -0.15f, fade = 0.3f),
            "Dramatik" to FilterParams(contrast = 0.4f, saturation = -0.1f),
            "Sinema" to FilterParams(contrast = 0.15f, temperature = -0.15f, tint = 0.1f, saturation = -0.05f),
            "Retro" to FilterParams(sepia = 0.4f, contrast = -0.1f, temperature = 0.3f),
            "Vintage" to FilterParams(sepia = 0.55f, saturation = -0.2f, brightness = 0.05f),
            "Polaroid" to FilterParams(contrast = -0.2f, temperature = 0.15f, tint = 0.15f, brightness = 0.1f),
            "Gün Batımı" to FilterParams(temperature = 0.6f, gainR = 1.1f, saturation = 0.15f),
            "Şafak" to FilterParams(temperature = 0.3f, tint = 0.2f, brightness = 0.1f),
            "Okyanus" to FilterParams(temperature = -0.5f, gainB = 1.15f, saturation = 0.1f),
            "Orman" to FilterParams(gainG = 1.2f, saturation = 0.1f, temperature = -0.1f),
            "Neon" to FilterParams(saturation = 0.6f, contrast = 0.25f, hue = 10f),
            "Pop" to FilterParams(saturation = 0.45f, contrast = 0.2f, brightness = 0.05f),
            "Pastel" to FilterParams(saturation = -0.3f, brightness = 0.15f, contrast = -0.15f),
            "Şeker" to FilterParams(saturation = 0.25f, tint = 0.25f, brightness = 0.1f),
            "Lavanta" to FilterParams(hue = 20f, saturation = -0.1f, gainB = 1.1f),
            "Pembe Düş" to FilterParams(tint = 0.4f, brightness = 0.1f, saturation = 0.1f),
            "Altın Saat" to FilterParams(temperature = 0.45f, gainR = 1.1f, gainG = 1.05f, contrast = 0.1f),
            "Buz" to FilterParams(temperature = -0.6f, brightness = 0.1f, saturation = -0.2f),
            "Çöl" to FilterParams(temperature = 0.5f, saturation = -0.15f, contrast = 0.1f, gainR = 1.08f),
            "Gece" to FilterParams(brightness = -0.15f, contrast = 0.2f, gainB = 1.1f, saturation = -0.2f),
            "Negatif" to FilterParams(invert = 1f),
            "Renk Kaydır A" to FilterParams(hue = 30f),
            "Renk Kaydır B" to FilterParams(hue = 90f),
            "Renk Kaydır C" to FilterParams(hue = -30f),
            "Renk Kaydır D" to FilterParams(hue = -90f),
            "Krom" to FilterParams(contrast = 0.3f, saturation = 0.2f, temperature = -0.05f),
            "Kehribar" to FilterParams(temperature = 0.55f, sepia = 0.25f),
            "Zümrüt" to FilterParams(gainG = 1.25f, saturation = -0.05f, temperature = -0.2f),
            "Yakut" to FilterParams(gainR = 1.25f, saturation = 0.1f, contrast = 0.15f),
            "Safir" to FilterParams(gainB = 1.3f, contrast = 0.1f, saturation = 0.05f),
            "Duman" to FilterParams(saturation = -0.5f, contrast = -0.1f, brightness = 0.05f),
            "Kömür" to FilterParams(saturation = -1f, contrast = 0.5f, brightness = -0.05f)
        )
        val levels = floatArrayOf(0.4f, 0.7f, 1f, 1.3f)
        for ((name, base) in bases) {
            for (i in levels.indices) {
                list.add(FilterPreset("$name ${i + 1}", base.scaled(levels[i])))
            }
        }
        return list
    }

    fun totalEffectCount(): Int = presets.size
}
