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

    val IDENTITY = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    /** Kimlik matrisinden hedef matrise doğru t oranında ilerler (yoğunluk). */
    fun lerp(target: FloatArray, t: Float): ColorMatrix {
        val out = FloatArray(20)
        for (i in 0 until 20) {
            out[i] = IDENTITY[i] + (target[i] - IDENTITY[i]) * t
        }
        return ColorMatrix(out)
    }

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

class FilterPreset(
    val name: String,
    val params: FilterParams? = null,
    val raw: FloatArray? = null
) {
    /** Bu filtrenin 4x5 renk matrisi (20 eleman). */
    fun matrixArray(): FloatArray =
        raw?.copyOf()
            ?: params?.let { ColorMatrixBuilder.single(it).array.copyOf() }
            ?: ColorMatrixBuilder.IDENTITY.copyOf()
}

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

    fun totalEffectCount(): Int = presets.size + artistic.size

    // ------------------------------------------------------------------ Artistik

    /**
     * 100 artistik efekt: ikili ton (duotone), ters ikili ton, renkli monokrom,
     * kanal karıştırma, eşik, özel görünümler ve pop-art aileleri.
     * Ham 4x5 matrislerle tanımlanır; hem fotoğrafta (ColorMatrix) hem videoda
     * (Media3 RgbMatrix) çalışır ve yoğunluk kaydırıcısıyla tam kontrol sağlar.
     */
    val artistic: List<FilterPreset> by lazy { buildArtistic() }

    private const val LR = 0.213f
    private const val LG = 0.715f
    private const val LB = 0.072f

    private fun duotoneMatrix(dark: Long, light: Long): FloatArray {
        val dr = ((dark shr 16) and 0xFF).toFloat()
        val dg = ((dark shr 8) and 0xFF).toFloat()
        val db = (dark and 0xFF).toFloat()
        val lr = ((light shr 16) and 0xFF).toFloat()
        val lg = ((light shr 8) and 0xFF).toFloat()
        val lb = (light and 0xFF).toFloat()
        val kr = (lr - dr) / 255f
        val kg = (lg - dg) / 255f
        val kb = (lb - db) / 255f
        return floatArrayOf(
            kr * LR, kr * LG, kr * LB, 0f, dr,
            kg * LR, kg * LG, kg * LB, 0f, dg,
            kb * LR, kb * LG, kb * LB, 0f, db,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun thresholdMatrix(k: Float): FloatArray {
        val off = 128f - k * 128f
        return floatArrayOf(
            k * LR, k * LG, k * LB, 0f, off,
            k * LR, k * LG, k * LB, 0f, off,
            k * LR, k * LG, k * LB, 0f, off,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun rowsMatrix(
        r: FloatArray, g: FloatArray, b: FloatArray
    ): FloatArray = floatArrayOf(
        r[0], r[1], r[2], 0f, r[3],
        g[0], g[1], g[2], 0f, g[3],
        b[0], b[1], b[2], 0f, b[3],
        0f, 0f, 0f, 1f, 0f
    )

    private fun buildArtistic(): List<FilterPreset> {
        val list = ArrayList<FilterPreset>(100)

        // 30 ikili ton (duotone)
        val duos = listOf(
            Triple("Mürekkep & Buz", 0xFF0B1B33L, 0xFFDCEBFFL),
            Triple("Bordo & Krem", 0xFF3A0A18L, 0xFFFFE8C8L),
            Triple("Mor Sis", 0xFF1E0B38L, 0xFFE6D5FFL),
            Triple("Zümrüt Gece", 0xFF04261CL, 0xFFC8FFE0L),
            Triple("Kahve & Süt", 0xFF2B1608L, 0xFFF5E3C8L),
            Triple("Gül & Kül", 0xFF33101EL, 0xFFFFD9E0L),
            Triple("Petrol & Kum", 0xFF06333AL, 0xFFFFE9B8L),
            Triple("Lacivert & Turuncu", 0xFF0A1A4AL, 0xFFFFB35CL),
            Triple("Şarap & Şampanya", 0xFF40001FL, 0xFFFFEFD0L),
            Triple("Orman & Limon", 0xFF0E3311L, 0xFFF4FFB0L),
            Triple("Gece & Neon Pembe", 0xFF14001FL, 0xFFFF7AC8L),
            Triple("Çelik & Beyaz", 0xFF1F2933L, 0xFFF2F7FFL),
            Triple("Toprak & Şeftali", 0xFF33200AL, 0xFFFFD2A8L),
            Triple("Deniz & Nane", 0xFF002B36L, 0xFFB9FFE3L),
            Triple("Patlıcan & Lila", 0xFF26082EL, 0xFFE3B8FFL),
            Triple("Kömür & Altın", 0xFF111111L, 0xFFFFD700L),
            Triple("Gece & Turkuaz", 0xFF001426L, 0xFF7FF6E8L),
            Triple("Kestane & Pembe", 0xFF2E0F0FL, 0xFFFFC4B8L),
            Triple("İndigo & Sarı", 0xFF1A1A66L, 0xFFFFF07AL),
            Triple("Zeytin & Fildişi", 0xFF26330AL, 0xFFFFFBE0L),
            Triple("Bakır & Buz", 0xFF4A1F0AL, 0xFFD8F4FFL),
            Triple("Mor & Amber", 0xFF200A3DL, 0xFFFFC864L),
            Triple("Çam & Gül", 0xFF0A3325L, 0xFFFFB8D9L),
            Triple("Füme & Şeker", 0xFF262229L, 0xFFFFD1F0L),
            Triple("Marin & Mercan", 0xFF04264AL, 0xFFFF9E80L),
            Triple("Kakao & Nane", 0xFF26140AL, 0xFFC4FFD9L),
            Triple("Koyu Yeşil & Sarı", 0xFF002B14L, 0xFFEEFF7AL),
            Triple("Vişne & Buz Mavisi", 0xFF38000FL, 0xFFC8ECFFL),
            Triple("Antrasit & Turuncu", 0xFF1C1C1CL, 0xFFFF8A3CL),
            Triple("Safir & Pudra", 0xFF001A4DL, 0xFFFFE3E3L)
        )
        for ((name, dark, light) in duos) {
            list.add(FilterPreset("Duo $name", raw = duotoneMatrix(dark, light)))
        }

        // 20 ters ikili ton
        for (i in 0 until 20) {
            val (name, dark, light) = duos[i]
            list.add(FilterPreset("Duo Ters $name", raw = duotoneMatrix(light, dark)))
        }

        // 10 renkli monokrom (siyah -> renk)
        val monos = listOf(
            "Mono Kırmızı" to 0xFFFF4040L,
            "Mono Turuncu" to 0xFFFF9040L,
            "Mono Amber" to 0xFFFFC040L,
            "Mono Sarı" to 0xFFFFE860L,
            "Mono Yeşil" to 0xFF50E080L,
            "Mono Turkuaz" to 0xFF40E0D0L,
            "Mono Mavi" to 0xFF5090FFL,
            "Mono Mor" to 0xFFA060FFL,
            "Mono Pembe" to 0xFFFF70C0L,
            "Mono Buz" to 0xFFDFF6FFL
        )
        for ((name, color) in monos) {
            list.add(FilterPreset(name, raw = duotoneMatrix(0xFF000000L, color)))
        }

        // 12 kanal karıştırma
        list.add(
            FilterPreset(
                "Kanal GBR",
                raw = rowsMatrix(
                    floatArrayOf(0f, 1f, 0f, 0f),
                    floatArrayOf(0f, 0f, 1f, 0f),
                    floatArrayOf(1f, 0f, 0f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Kanal BRG",
                raw = rowsMatrix(
                    floatArrayOf(0f, 0f, 1f, 0f),
                    floatArrayOf(1f, 0f, 0f, 0f),
                    floatArrayOf(0f, 1f, 0f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Kanal RB Takas",
                raw = rowsMatrix(
                    floatArrayOf(0f, 0f, 1f, 0f),
                    floatArrayOf(0f, 1f, 0f, 0f),
                    floatArrayOf(1f, 0f, 0f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Kanal RG Takas",
                raw = rowsMatrix(
                    floatArrayOf(0f, 1f, 0f, 0f),
                    floatArrayOf(1f, 0f, 0f, 0f),
                    floatArrayOf(0f, 0f, 1f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Kanal GB Takas",
                raw = rowsMatrix(
                    floatArrayOf(1f, 0f, 0f, 0f),
                    floatArrayOf(0f, 0f, 1f, 0f),
                    floatArrayOf(0f, 1f, 0f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Kızıl Kanal",
                raw = rowsMatrix(
                    floatArrayOf(1.1f, 0f, 0f, 0f),
                    floatArrayOf(0.15f, 0f, 0f, 0f),
                    floatArrayOf(0.15f, 0f, 0f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Yeşil Kanal",
                raw = rowsMatrix(
                    floatArrayOf(0f, 0.15f, 0f, 0f),
                    floatArrayOf(0f, 1.1f, 0f, 0f),
                    floatArrayOf(0f, 0.15f, 0f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Mavi Kanal",
                raw = rowsMatrix(
                    floatArrayOf(0f, 0f, 0.15f, 0f),
                    floatArrayOf(0f, 0f, 0.15f, 0f),
                    floatArrayOf(0f, 0f, 1.1f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Negatif Kırmızı",
                raw = rowsMatrix(
                    floatArrayOf(-1f, 0f, 0f, 255f),
                    floatArrayOf(0f, 1f, 0f, 0f),
                    floatArrayOf(0f, 0f, 1f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Negatif Yeşil",
                raw = rowsMatrix(
                    floatArrayOf(1f, 0f, 0f, 0f),
                    floatArrayOf(0f, -1f, 0f, 255f),
                    floatArrayOf(0f, 0f, 1f, 0f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Negatif Mavi",
                raw = rowsMatrix(
                    floatArrayOf(1f, 0f, 0f, 0f),
                    floatArrayOf(0f, 1f, 0f, 0f),
                    floatArrayOf(0f, 0f, -1f, 255f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Sahte Kızılötesi",
                raw = rowsMatrix(
                    floatArrayOf(0f, 1.3f, 0f, 0f),
                    floatArrayOf(1f, 0f, 0f, 0f),
                    floatArrayOf(0f, 0f, 0.5f, 20f)
                )
            )
        )

        // 4 eşik
        list.add(FilterPreset("Eşik 1", raw = thresholdMatrix(6f)))
        list.add(FilterPreset("Eşik 2", raw = thresholdMatrix(10f)))
        list.add(FilterPreset("Eşik 3", raw = thresholdMatrix(16f)))
        list.add(FilterPreset("Eşik 4", raw = thresholdMatrix(26f)))

        // 8 özel görünüm
        list.add(
            FilterPreset(
                "X-Ray",
                raw = rowsMatrix(
                    floatArrayOf(-LR, -LG, -LB, 255f),
                    floatArrayOf(-LR, -LG, -LB, 255f),
                    floatArrayOf(-LR, -LG, -LB, 255f)
                )
            )
        )
        list.add(
            FilterPreset(
                "Gece Görüşü",
                raw = rowsMatrix(
                    floatArrayOf(0.1f * LR, 0.1f * LG, 0.1f * LB, 6f),
                    floatArrayOf(1.6f * LR, 1.6f * LG, 1.6f * LB, 20f),
                    floatArrayOf(0.1f * LR, 0.1f * LG, 0.1f * LB, 6f)
                )
            )
        )
        list.add(FilterPreset("Termal", raw = duotoneMatrix(0xFF3300AAL, 0xFFFFC800L)))
        list.add(FilterPreset("Sahte HDR", FilterParams(contrast = 0.5f, saturation = 0.4f, brightness = 0.05f)))
        list.add(FilterPreset("Gazete", FilterParams(saturation = -1f, contrast = 0.6f)))
        list.add(FilterPreset("Solar", FilterParams(invert = 0.5f, contrast = 0.3f)))
        list.add(FilterPreset("Retro TV", FilterParams(gainG = 1.1f, gainB = 0.8f, contrast = 0.2f)))
        list.add(FilterPreset("Toz Pembe", FilterParams(tint = 0.5f, saturation = -0.3f, brightness = 0.15f)))

        // 16 pop-art
        val popHues = floatArrayOf(45f, 135f, -45f, -135f)
        for (i in popHues.indices) {
            list.add(
                FilterPreset(
                    "Pop Sanat ${i + 1}",
                    FilterParams(hue = popHues[i], saturation = 0.8f, contrast = 0.3f)
                )
            )
        }
        val acidHues = floatArrayOf(20f, 160f, -20f, -160f)
        for (i in acidHues.indices) {
            list.add(
                FilterPreset(
                    "Asit ${i + 1}",
                    FilterParams(hue = acidHues[i], saturation = 1.2f, contrast = 0.4f)
                )
            )
        }
        list.add(FilterPreset("Grafiti 1", FilterParams(gainR = 1.3f, gainB = 0.7f, saturation = 0.7f, contrast = 0.25f)))
        list.add(FilterPreset("Grafiti 2", FilterParams(gainG = 1.3f, gainR = 0.7f, saturation = 0.7f, contrast = 0.25f)))
        list.add(FilterPreset("Grafiti 3", FilterParams(gainB = 1.3f, gainG = 0.7f, saturation = 0.7f, contrast = 0.25f)))
        list.add(FilterPreset("Grafiti 4", FilterParams(gainR = 1.25f, gainG = 1.25f, gainB = 0.6f, saturation = 0.6f, contrast = 0.3f)))
        val pastelHues = floatArrayOf(0f, 60f, -60f, 120f)
        for (i in pastelHues.indices) {
            list.add(
                FilterPreset(
                    "Pastel Pop ${i + 1}",
                    FilterParams(hue = pastelHues[i], saturation = 0.5f, brightness = 0.2f, contrast = -0.2f)
                )
            )
        }
        return list
    }
}
