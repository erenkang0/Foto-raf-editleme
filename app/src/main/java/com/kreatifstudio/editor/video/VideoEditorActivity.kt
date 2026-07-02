package com.kreatifstudio.editor.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kreatifstudio.editor.filters.ColorMatrixBuilder
import com.kreatifstudio.editor.filters.FilterPack
import com.kreatifstudio.editor.filters.FilterParams
import com.kreatifstudio.editor.util.FilterAdapter
import com.kreatifstudio.editor.util.SaveUtils
import com.kreatifstudio.editor.util.ToolAdapter
import com.kreatifstudio.editor.util.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class VideoEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URI = "uri"
    }

    /** Sabit bir 4x4 renk matrisini videoya uygulayan Media3 efekti. */
    private class StaticRgbMatrix(private val matrix: FloatArray) : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = matrix
    }

    private class VideoToolDef(
        val icon: String,
        val name: String,
        val min: Float,
        val max: Float,
        val get: () -> Float,
        val set: (Float) -> Unit
    )

    private lateinit var playerView: PlayerView
    private var player: ExoPlayer? = null
    private lateinit var sliderRow: LinearLayout
    private lateinit var sliderLabel: TextView
    private lateinit var sliderValue: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var panelContent: FrameLayout
    private lateinit var categoryBar: LinearLayout

    private var videoUri: Uri? = null
    private var durationMs: Long = 0
    private var thumb: Bitmap? = null

    // Düzenleme durumu
    private var presetListId = 0
    private var presetIndex = 0
    private var presetMatrix: FloatArray = ColorMatrixBuilder.IDENTITY.copyOf()
    private var presetIntensity = 1f
    private var adjust = FilterParams()
    private var rotation = 0
    private var flipH = false
    private var flipV = false
    private var aspect: Float? = null
    private var speed = 1f
    private var trimStartMs = 0L
    private var trimEndMs = 0L
    private var muted = false

    private var sliderMin = 0f
    private var sliderMax = 1f
    private var sliderOnChange: ((Float) -> Unit)? = null
    private var sliderOnCommit: (() -> Unit)? = null

    private val categories = listOf("Filtreler", "Artistik", "Ayarla", "Dönüştür", "Hız", "Kes", "Ses")
    private var panels: Array<View?> = arrayOfNulls(7)
    private var currentCategory = -1
    private lateinit var filterAdapter: FilterAdapter
    private lateinit var artisticAdapter: FilterAdapter

    private var transformer: Transformer? = null
    private val progressHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uriString = intent.getStringExtra(EXTRA_URI)
        if (uriString == null) {
            Toast.makeText(this, "Video bulunamadı", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        videoUri = Uri.parse(uriString)
        setContentView(buildUi())
        loadMetadata()
        initPlayer()
        selectCategory(0)
    }

    override fun onDestroy() {
        super.onDestroy()
        transformer?.cancel()
        player?.release()
        player = null
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi(): View {
        val c: Context = this
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Ui.BG)

        val toolbar = LinearLayout(c)
        toolbar.orientation = LinearLayout.HORIZONTAL
        toolbar.gravity = Gravity.CENTER_VERTICAL
        toolbar.setPadding(Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f))

        val btnClose = TextView(c)
        btnClose.text = "✕"
        btnClose.setTextColor(Ui.TEXT)
        btnClose.textSize = 20f
        btnClose.gravity = Gravity.CENTER
        val bsize = Ui.dp(c, 40f)
        btnClose.layoutParams = LinearLayout.LayoutParams(bsize, bsize)
        btnClose.setOnClickListener { finish() }
        toolbar.addView(btnClose)

        val title = TextView(c)
        title.text = "Video Editörü"
        title.setTextColor(Ui.TEXT)
        title.textSize = 16f
        title.setPadding(Ui.dp(c, 8f), 0, 0, 0)
        title.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        toolbar.addView(title)

        val btnExport = TextView(c)
        btnExport.text = "Dışa Aktar"
        btnExport.setTextColor(Color.WHITE)
        btnExport.textSize = 14f
        btnExport.gravity = Gravity.CENTER
        btnExport.setPadding(Ui.dp(c, 16f), Ui.dp(c, 8f), Ui.dp(c, 16f), Ui.dp(c, 8f))
        btnExport.background = Ui.rounded(Ui.ACCENT, Ui.dp(c, 18f).toFloat())
        btnExport.setOnClickListener { export() }
        toolbar.addView(btnExport)
        root.addView(
            toolbar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        playerView = PlayerView(c)
        playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        playerView.setBackgroundColor(Color.BLACK)
        root.addView(
            playerView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        sliderRow = LinearLayout(c)
        sliderRow.orientation = LinearLayout.HORIZONTAL
        sliderRow.gravity = Gravity.CENTER_VERTICAL
        sliderRow.setPadding(Ui.dp(c, 12f), Ui.dp(c, 4f), Ui.dp(c, 12f), Ui.dp(c, 4f))
        sliderRow.visibility = View.GONE
        sliderLabel = TextView(c)
        sliderLabel.setTextColor(Ui.TEXT_DIM)
        sliderLabel.textSize = 12f
        sliderLabel.minWidth = Ui.dp(c, 72f)
        sliderRow.addView(sliderLabel)
        seekBar = SeekBar(c)
        seekBar.max = 1000
        seekBar.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val v = sliderMin + (sliderMax - sliderMin) * progress / 1000f
                sliderValue.text = formatSliderValue(v)
                sliderOnChange?.invoke(v)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}

            override fun onStopTrackingTouch(sb: SeekBar?) {
                sliderOnCommit?.invoke()
            }
        })
        sliderRow.addView(seekBar)
        sliderValue = TextView(c)
        sliderValue.setTextColor(Ui.TEXT)
        sliderValue.textSize = 12f
        sliderValue.minWidth = Ui.dp(c, 56f)
        sliderValue.gravity = Gravity.END
        sliderRow.addView(sliderValue)
        root.addView(
            sliderRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        panelContent = FrameLayout(c)
        panelContent.setBackgroundColor(Ui.PANEL)
        root.addView(
            panelContent,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 118f))
        )

        val scroll = HorizontalScrollView(c)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.setBackgroundColor(Ui.PANEL)
        categoryBar = LinearLayout(c)
        categoryBar.orientation = LinearLayout.HORIZONTAL
        categoryBar.setPadding(Ui.dp(c, 8f), 0, Ui.dp(c, 8f), Ui.dp(c, 6f))
        scroll.addView(categoryBar)
        for (i in categories.indices) {
            val chip = Ui.chip(c, categories[i], false)
            chip.setOnClickListener { selectCategory(i) }
            categoryBar.addView(chip)
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        return root
    }

    private fun formatSliderValue(v: Float): String =
        if (sliderMax > 1000f) formatTime(v.toLong())
        else if (sliderMax > 2f || sliderMin < -2f) v.roundToInt().toString()
        else (v * 100).roundToInt().toString()

    private fun formatTime(ms: Long): String {
        val totalSec = ms / 1000
        return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
    }

    private fun showSlider(
        label: String,
        min: Float,
        max: Float,
        value: Float,
        onChange: (Float) -> Unit,
        onCommit: (() -> Unit)? = null
    ) {
        sliderMin = min
        sliderMax = max
        sliderOnChange = onChange
        sliderOnCommit = onCommit
        sliderLabel.text = label
        val p = if (max > min) ((value - min) / (max - min) * 1000f).roundToInt() else 0
        seekBar.progress = p.coerceIn(0, 1000)
        sliderValue.text = formatSliderValue(value)
        sliderRow.visibility = View.VISIBLE
    }

    private fun hideSlider() {
        sliderRow.visibility = View.GONE
        sliderOnChange = null
        sliderOnCommit = null
    }

    // ---------------------------------------------------------------- Oynatıcı

    private fun loadMetadata() {
        val uri = videoUri ?: return
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            val frame = retriever.getFrameAtTime(
                durationMs * 1000 / 4, MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            )
            if (frame != null) {
                val maxSide = max(frame.width, frame.height)
                val scale = 96f / maxSide
                thumb = Bitmap.createScaledBitmap(
                    frame,
                    max(1, (frame.width * scale).toInt()),
                    max(1, (frame.height * scale).toInt()),
                    true
                )
            }
            retriever.release()
        } catch (e: Exception) {
            // metadata okunamazsa varsayılanlarla devam
        }
        if (durationMs <= 0) durationMs = 60_000
        trimEndMs = durationMs
    }

    private fun initPlayer() {
        val p = ExoPlayer.Builder(this).build()
        player = p
        playerView.player = p
        applyPreview(restart = true)
    }

    private fun buildMediaItem(): MediaItem {
        val builder = MediaItem.Builder().setUri(videoUri!!)
        if (trimStartMs > 0 || trimEndMs < durationMs) {
            builder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs)
                    .setEndPositionMs(trimEndMs)
                    .build()
            )
        }
        return builder.build()
    }

    private fun buildVideoEffects(forExport: Boolean): List<Effect> {
        val effects = ArrayList<Effect>()
        val cm = ColorMatrixBuilder.lerp(presetMatrix, presetIntensity)
        cm.postConcat(ColorMatrixBuilder.single(adjust))
        effects.add(StaticRgbMatrix(ColorMatrixBuilder.toGlMatrix(cm)))
        if (rotation != 0 || flipH || flipV) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
                    .setRotationDegrees(rotation.toFloat())
                    .build()
            )
        }
        aspect?.let {
            effects.add(Presentation.createForAspectRatio(it, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
        }
        if (forExport && speed != 1f) {
            effects.add(SpeedChangeEffect(speed))
        }
        return effects
    }

    /** Efekt listesi her değiştiğinde önizlemeyi güvenli şekilde yeniden kurar. */
    private fun applyPreview(restart: Boolean = false) {
        val p = player ?: return
        try {
            val pos = if (restart) 0L else p.currentPosition
            p.stop()
            p.setVideoEffects(buildVideoEffects(forExport = false))
            p.setMediaItem(buildMediaItem())
            p.playbackParameters = PlaybackParameters(speed)
            p.volume = if (muted) 0f else 1f
            p.prepare()
            if (pos > 0) p.seekTo(pos)
            p.playWhenReady = true
        } catch (e: Exception) {
            Toast.makeText(this, "Önizleme güncellenemedi", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------------------------------------------------------------- Kategoriler

    private fun selectCategory(index: Int) {
        currentCategory = index
        for (i in 0 until categoryBar.childCount) {
            val chip = categoryBar.getChildAt(i) as TextView
            chip.setTextColor(if (i == index) Color.WHITE else Ui.TEXT_DIM)
            chip.background = Ui.rounded(
                if (i == index) Ui.ACCENT else Ui.PANEL_LIGHT,
                Ui.dp(this, 18f).toFloat()
            )
        }
        hideSlider()
        panelContent.removeAllViews()
        val panel = panels[index] ?: buildPanel(index).also { panels[index] = it }
        panelContent.addView(
            panel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        if (index == 0 || index == 1) showIntensitySliderIfNeeded()
    }

    private fun buildPanel(index: Int): View = when (index) {
        0 -> buildFiltersPanel()
        1 -> buildArtisticPanel()
        2 -> buildAdjustPanel()
        3 -> buildTransformPanel()
        4 -> buildSpeedPanel()
        5 -> buildTrimPanel()
        else -> buildAudioPanel()
    }

    private fun horizontalRecycler(): RecyclerView {
        val rv = RecyclerView(this)
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rv.setPadding(Ui.dp(this, 6f), Ui.dp(this, 6f), Ui.dp(this, 6f), Ui.dp(this, 6f))
        rv.clipToPadding = false
        return rv
    }

    private fun applyPreset(listId: Int, index: Int) {
        presetListId = listId
        presetIndex = index
        val preset = if (listId == 0) FilterPack.presets[index] else FilterPack.artistic[index]
        presetMatrix = preset.matrixArray()
        presetIntensity = 1f
        syncFilterAdapters()
        showIntensitySliderIfNeeded()
        applyPreview()
    }

    private fun syncFilterAdapters() {
        if (this::filterAdapter.isInitialized) {
            filterAdapter.selected = if (presetListId == 0) presetIndex else -1
            filterAdapter.notifyDataSetChanged()
        }
        if (this::artisticAdapter.isInitialized) {
            artisticAdapter.selected = if (presetListId == 1) presetIndex else -1
            artisticAdapter.notifyDataSetChanged()
        }
    }

    private fun showIntensitySliderIfNeeded() {
        if (currentCategory != 0 && currentCategory != 1) return
        if (presetListId == 0 && presetIndex == 0) {
            hideSlider()
            return
        }
        showSlider(
            "Yoğunluk", 0f, 1.5f, presetIntensity,
            onChange = { v -> presetIntensity = v },
            onCommit = { applyPreview() }
        )
    }

    private fun buildFiltersPanel(): View {
        val rv = horizontalRecycler()
        filterAdapter = FilterAdapter(FilterPack.presets) { pos -> applyPreset(0, pos) }
        filterAdapter.thumb = thumb
        filterAdapter.selected = if (presetListId == 0) presetIndex else -1
        rv.adapter = filterAdapter
        return rv
    }

    private fun buildArtisticPanel(): View {
        val rv = horizontalRecycler()
        artisticAdapter = FilterAdapter(FilterPack.artistic) { pos -> applyPreset(1, pos) }
        artisticAdapter.thumb = thumb
        artisticAdapter.selected = if (presetListId == 1) presetIndex else -1
        rv.adapter = artisticAdapter
        return rv
    }

    private fun buildAdjustPanel(): View {
        val tools = listOf(
            VideoToolDef("☀️", "Parlaklık", -1f, 1f, { adjust.brightness }, { adjust.brightness = it }),
            VideoToolDef("◐", "Kontrast", -1f, 1f, { adjust.contrast }, { adjust.contrast = it }),
            VideoToolDef("🎨", "Doygunluk", -1f, 1f, { adjust.saturation }, { adjust.saturation = it }),
            VideoToolDef("🌡️", "Sıcaklık", -1f, 1f, { adjust.temperature }, { adjust.temperature = it }),
            VideoToolDef("💠", "Ton", -1f, 1f, { adjust.tint }, { adjust.tint = it }),
            VideoToolDef("🌈", "Renk Tonu", -180f, 180f, { adjust.hue }, { adjust.hue = it }),
            VideoToolDef("🟤", "Sepya", 0f, 1f, { adjust.sepia }, { adjust.sepia = it }),
            VideoToolDef("🔄", "Negatif", 0f, 1f, { adjust.invert }, { adjust.invert = it }),
            VideoToolDef("🔴", "Kırmızı", 0.5f, 1.5f, { adjust.gainR }, { adjust.gainR = it }),
            VideoToolDef("🟢", "Yeşil", 0.5f, 1.5f, { adjust.gainG }, { adjust.gainG = it }),
            VideoToolDef("🔵", "Mavi", 0.5f, 1.5f, { adjust.gainB }, { adjust.gainB = it })
        )
        val rv = horizontalRecycler()
        rv.adapter = ToolAdapter(tools.map { it.icon }, tools.map { it.name }) { pos ->
            val tool = tools[pos]
            showSlider(
                tool.name, tool.min, tool.max, tool.get(),
                onChange = { v -> tool.set(v) },
                onCommit = { applyPreview() }
            )
        }
        return rv
    }

    private fun buildTransformPanel(): View {
        val c: Context = this
        val scroll = HorizontalScrollView(c)
        scroll.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f))
        scroll.addView(row)

        fun addButton(text: String, action: () -> Unit) {
            val b = Ui.toolButton(c, text)
            b.setOnClickListener {
                action()
                applyPreview()
            }
            row.addView(b)
        }

        addButton("↻ 90°") { rotation = (rotation + 90) % 360 }
        addButton("⇋ Yatay Çevir") { flipH = !flipH }
        addButton("⇅ Dikey Çevir") { flipV = !flipV }
        addButton("Orijinal Oran") { aspect = null }
        addButton("1:1") { aspect = 1f }
        addButton("4:5") { aspect = 4f / 5f }
        addButton("16:9") { aspect = 16f / 9f }
        addButton("9:16") { aspect = 9f / 16f }
        return scroll
    }

    private fun buildSpeedPanel(): View {
        val c: Context = this
        val scroll = HorizontalScrollView(c)
        scroll.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f))
        scroll.addView(row)
        val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f)
        for (s in speeds) {
            val b = Ui.toolButton(c, if (s == 1f) "Normal" else "${s}x")
            b.setOnClickListener {
                speed = s
                applyPreview()
                Toast.makeText(this, "Hız: ${s}x", Toast.LENGTH_SHORT).show()
            }
            row.addView(b)
        }
        return scroll
    }

    private fun buildTrimPanel(): View {
        val c: Context = this
        val col = LinearLayout(c)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(Ui.dp(c, 8f), Ui.dp(c, 4f), Ui.dp(c, 8f), Ui.dp(c, 4f))
        col.gravity = Gravity.CENTER_VERTICAL

        val info = TextView(c)
        info.setTextColor(Ui.TEXT_DIM)
        info.textSize = 12f
        info.gravity = Gravity.CENTER

        fun refreshInfo() {
            info.text = "Kesim: ${formatTime(trimStartMs)} – ${formatTime(trimEndMs)}  (süre ${formatTime(trimEndMs - trimStartMs)})"
        }
        refreshInfo()

        val startBtn = Ui.toolButton(c, "▶ Başlangıç Noktası")
        startBtn.setOnClickListener {
            showSlider(
                "Başlangıç", 0f, durationMs.toFloat(), trimStartMs.toFloat(),
                onChange = { v ->
                    trimStartMs = v.toLong().coerceIn(0L, (trimEndMs - 500).coerceAtLeast(0L))
                    refreshInfo()
                },
                onCommit = { applyPreview(restart = true) }
            )
        }
        val endBtn = Ui.toolButton(c, "⏹ Bitiş Noktası")
        endBtn.setOnClickListener {
            showSlider(
                "Bitiş", 0f, durationMs.toFloat(), trimEndMs.toFloat(),
                onChange = { v ->
                    trimEndMs = v.toLong().coerceAtLeast(trimStartMs + 500)
                    refreshInfo()
                },
                onCommit = { applyPreview(restart = true) }
            )
        }
        val resetBtn = Ui.toolButton(c, "↺ Sıfırla")
        resetBtn.setOnClickListener {
            trimStartMs = 0
            trimEndMs = durationMs
            refreshInfo()
            hideSlider()
            applyPreview(restart = true)
        }

        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.addView(startBtn)
        row.addView(endBtn)
        row.addView(resetBtn)
        col.addView(row)
        col.addView(info)
        return col
    }

    private fun buildAudioPanel(): View {
        val c: Context = this
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.setPadding(Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f))
        val muteBtn = Ui.toolButton(c, if (muted) "🔇 Ses Kapalı" else "🔊 Ses Açık")
        muteBtn.setOnClickListener {
            muted = !muted
            muteBtn.text = if (muted) "🔇 Ses Kapalı" else "🔊 Ses Açık"
            player?.volume = if (muted) 0f else 1f
        }
        row.addView(muteBtn)
        val hint = TextView(c)
        hint.text = "Sessize alınan video, dışa aktarımda sessiz kaydedilir."
        hint.setTextColor(Ui.TEXT_DIM)
        hint.textSize = 12f
        hint.setPadding(Ui.dp(c, 8f), 0, 0, 0)
        row.addView(hint)
        return row
    }

    // ---------------------------------------------------------------- Dışa aktarma

    private fun export() {
        val uri = videoUri ?: return
        player?.pause()

        val mediaItem = buildMediaItem()
        val audioProcessors: List<AudioProcessor> = if (speed != 1f) {
            listOf(SonicAudioProcessor().apply { setSpeed(speed) })
        } else {
            emptyList()
        }
        val edited = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(muted)
            .setEffects(Effects(audioProcessors, buildVideoEffects(forExport = true)))
            .build()

        val outFile = File(
            externalCacheDir ?: cacheDir,
            "kreatif_export_${System.currentTimeMillis()}.mp4"
        )

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progressBar.max = 100
        progressBar.isIndeterminate = false
        val container = FrameLayout(this)
        val pad = Ui.dp(this, 24f)
        container.setPadding(pad, pad, pad, 0)
        container.addView(progressBar)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Dışa aktarılıyor")
            .setView(container)
            .setCancelable(false)
            .setNegativeButton("İptal") { _, _ ->
                transformer?.cancel()
                transformer = null
            }
            .create()
        dialog.show()

        val t = Transformer.Builder(this)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    transformer = null
                    dialog.dismiss()
                    lifecycleScope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            val saved = SaveUtils.saveVideoFile(this@VideoEditorActivity, outFile)
                            outFile.delete()
                            saved
                        }
                        Toast.makeText(
                            this@VideoEditorActivity,
                            if (ok) "Video kaydedildi: Galeri › Movies › Kreatif Studio"
                            else "Video kaydedilemedi",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    transformer = null
                    dialog.dismiss()
                    outFile.delete()
                    Toast.makeText(
                        this@VideoEditorActivity,
                        "Dışa aktarma hatası: ${exportException.message ?: "bilinmeyen"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            })
            .build()
        transformer = t
        t.start(edited, outFile.absolutePath)

        val holder = ProgressHolder()
        val poll = object : Runnable {
            override fun run() {
                val current = transformer ?: return
                if (!dialog.isShowing) return
                if (current.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    progressBar.progress = holder.progress
                }
                progressHandler.postDelayed(this, 400)
            }
        }
        progressHandler.postDelayed(poll, 400)
    }
}
