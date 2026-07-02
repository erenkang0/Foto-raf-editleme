package com.kreatifstudio.editor.photo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kreatifstudio.editor.filters.FilterPack
import com.kreatifstudio.editor.util.EmojiAdapter
import com.kreatifstudio.editor.util.FilterAdapter
import com.kreatifstudio.editor.util.SaveUtils
import com.kreatifstudio.editor.util.ToolAdapter
import com.kreatifstudio.editor.util.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

class PhotoEditorActivity : AppCompatActivity(), EditorView.Listener {

    companion object {
        const val EXTRA_URI = "uri"
        private const val PREVIEW_MAX = 1280
        private const val EXPORT_MAX = 2560
    }

    private class ToolDef(
        val icon: String,
        val name: String,
        val min: Float,
        val max: Float,
        val get: () -> Float,
        val set: (Float) -> Unit,
        val heavy: Boolean = false
    )

    private lateinit var editorView: EditorView
    private lateinit var sliderRow: LinearLayout
    private lateinit var sliderLabel: TextView
    private lateinit var sliderValue: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var panelContent: FrameLayout
    private lateinit var categoryBar: LinearLayout
    private lateinit var btnUndo: TextView
    private lateinit var btnRedo: TextView

    private var imageUri: Uri? = null
    private var previewBase: Bitmap? = null
    private var noise: Bitmap? = null
    private var state = EditState()
    private val undoStack = ArrayDeque<EditState>()
    private val redoStack = ArrayDeque<EditState>()
    private var processGeneration = 0

    private var sliderMin = 0f
    private var sliderMax = 1f
    private var sliderOnChange: ((Float) -> Unit)? = null
    private var sliderOnCommit: (() -> Unit)? = null
    private var sliderPushUndoOnTouch = true

    private lateinit var filterAdapter: FilterAdapter
    private lateinit var adjustAdapter: ToolAdapter
    private lateinit var effectAdapter: ToolAdapter
    private var adjustTools: List<ToolDef> = emptyList()
    private var effectTools: List<ToolDef> = emptyList()

    private var currentCategory = -1
    private var panels: Array<View?> = arrayOfNulls(7)
    private var textColor = Color.WHITE

    private val categories = listOf("Filtreler", "Ayarla", "Efekt", "Kırp", "Metin", "Çiz", "Emoji")

    private var pendingSave = false
    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && pendingSave) {
                pendingSave = false
                doSave()
            } else if (!granted) {
                Toast.makeText(this, "Kaydetmek için depolama izni gerekli", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uriString = intent.getStringExtra(EXTRA_URI)
        if (uriString == null) {
            Toast.makeText(this, "Görsel bulunamadı", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        imageUri = Uri.parse(uriString)
        noise = BitmapProcessor.noiseBitmap()
        setContentView(buildUi())
        editorView.noise = noise
        editorView.state = state
        editorView.listener = this
        loadImage()
        selectCategory(0)
        updateUndoButtons()
    }

    // ---------------------------------------------------------------- UI kurulumu

    private fun buildUi(): View {
        val c: Context = this
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Ui.BG)

        // Üst araç çubuğu
        val toolbar = LinearLayout(c)
        toolbar.orientation = LinearLayout.HORIZONTAL
        toolbar.gravity = Gravity.CENTER_VERTICAL
        toolbar.setPadding(Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f), Ui.dp(c, 8f))

        val btnClose = toolbarButton("✕")
        btnClose.setOnClickListener { finish() }
        toolbar.addView(btnClose)

        val title = TextView(c)
        title.text = "Fotoğraf Editörü"
        title.setTextColor(Ui.TEXT)
        title.textSize = 16f
        title.setPadding(Ui.dp(c, 8f), 0, 0, 0)
        title.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        toolbar.addView(title)

        btnUndo = toolbarButton("↶")
        btnUndo.setOnClickListener { undoEdit() }
        toolbar.addView(btnUndo)

        btnRedo = toolbarButton("↷")
        btnRedo.setOnClickListener { redoEdit() }
        toolbar.addView(btnRedo)

        val btnSave = TextView(c)
        btnSave.text = "Kaydet"
        btnSave.setTextColor(Color.WHITE)
        btnSave.textSize = 14f
        btnSave.gravity = Gravity.CENTER
        btnSave.setPadding(Ui.dp(c, 16f), Ui.dp(c, 8f), Ui.dp(c, 16f), Ui.dp(c, 8f))
        btnSave.background = Ui.rounded(Ui.ACCENT, Ui.dp(c, 18f).toFloat())
        val saveLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        saveLp.leftMargin = Ui.dp(c, 8f)
        btnSave.layoutParams = saveLp
        btnSave.setOnClickListener { requestSave() }
        toolbar.addView(btnSave)
        root.addView(
            toolbar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        // Düzenleme alanı
        editorView = EditorView(c)
        root.addView(
            editorView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        // Kayan ayar çubuğu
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
                editorView.invalidate()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                if (sliderPushUndoOnTouch) pushUndo()
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                sliderOnCommit?.invoke()
            }
        })
        sliderRow.addView(seekBar)
        sliderValue = TextView(c)
        sliderValue.setTextColor(Ui.TEXT)
        sliderValue.textSize = 12f
        sliderValue.minWidth = Ui.dp(c, 44f)
        sliderValue.gravity = Gravity.END
        sliderRow.addView(sliderValue)
        root.addView(
            sliderRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        // Panel içeriği
        panelContent = FrameLayout(c)
        panelContent.setBackgroundColor(Ui.PANEL)
        root.addView(
            panelContent,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 118f))
        )

        // Kategori çubuğu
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

    private fun toolbarButton(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextColor(Ui.TEXT)
        tv.textSize = 20f
        tv.gravity = Gravity.CENTER
        val size = Ui.dp(this, 40f)
        tv.layoutParams = LinearLayout.LayoutParams(size, size)
        return tv
    }

    private fun formatSliderValue(v: Float): String =
        if (sliderMax > 2f || sliderMin < -2f) v.roundToInt().toString()
        else (v * 100).roundToInt().toString()

    private fun showSlider(
        label: String,
        min: Float,
        max: Float,
        value: Float,
        pushUndoOnTouch: Boolean = true,
        onChange: (Float) -> Unit,
        onCommit: (() -> Unit)? = null
    ) {
        sliderMin = min
        sliderMax = max
        sliderOnChange = onChange
        sliderOnCommit = onCommit
        sliderPushUndoOnTouch = pushUndoOnTouch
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
        editorView.mode = when (index) {
            4, 6 -> EditorView.Mode.STICKER
            5 -> EditorView.Mode.DRAW
            else -> EditorView.Mode.NONE
        }
        if (index == 0) showIntensitySliderIfNeeded()
    }

    private fun buildPanel(index: Int): View = when (index) {
        0 -> buildFiltersPanel()
        1 -> buildAdjustPanel()
        2 -> buildEffectsPanel()
        3 -> buildCropPanel()
        4 -> buildTextPanel()
        5 -> buildDrawPanel()
        else -> buildEmojiPanel()
    }

    private fun horizontalRecycler(): RecyclerView {
        val rv = RecyclerView(this)
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rv.setPadding(Ui.dp(this, 6f), Ui.dp(this, 6f), Ui.dp(this, 6f), Ui.dp(this, 6f))
        rv.clipToPadding = false
        return rv
    }

    private fun buildFiltersPanel(): View {
        val rv = horizontalRecycler()
        filterAdapter = FilterAdapter(FilterPack.presets) { pos ->
            pushUndo()
            state.presetIndex = pos
            state.presetParams = FilterPack.presets[pos].params.deepCopy()
            state.presetIntensity = 1f
            editorView.invalidate()
            showIntensitySliderIfNeeded()
        }
        filterAdapter.thumb = previewBase?.let { makeThumb(it) }
        filterAdapter.selected = state.presetIndex
        rv.adapter = filterAdapter
        return rv
    }

    private fun showIntensitySliderIfNeeded() {
        if (currentCategory != 0) return
        if (state.presetIndex == 0) {
            hideSlider()
            return
        }
        showSlider("Yoğunluk", 0f, 1.5f, state.presetIntensity, onChange = { v ->
            state.presetIntensity = v
        })
    }

    private fun buildAdjustPanel(): View {
        adjustTools = listOf(
            ToolDef("☀️", "Parlaklık", -1f, 1f, { state.adjust.brightness }, { state.adjust.brightness = it }),
            ToolDef("🔆", "Pozlama", -1f, 1f, { state.adjust.exposure }, { state.adjust.exposure = it }),
            ToolDef("◐", "Kontrast", -1f, 1f, { state.adjust.contrast }, { state.adjust.contrast = it }),
            ToolDef("🎨", "Doygunluk", -1f, 1f, { state.adjust.saturation }, { state.adjust.saturation = it }),
            ToolDef("🌡️", "Sıcaklık", -1f, 1f, { state.adjust.temperature }, { state.adjust.temperature = it }),
            ToolDef("💠", "Ton", -1f, 1f, { state.adjust.tint }, { state.adjust.tint = it }),
            ToolDef("🌈", "Renk Tonu", -180f, 180f, { state.adjust.hue }, { state.adjust.hue = it }),
            ToolDef("🟤", "Sepya", 0f, 1f, { state.adjust.sepia }, { state.adjust.sepia = it }),
            ToolDef("🔄", "Negatif", 0f, 1f, { state.adjust.invert }, { state.adjust.invert = it }),
            ToolDef("🌫️", "Soluk", 0f, 1f, { state.adjust.fade }, { state.adjust.fade = it }),
            ToolDef("🔴", "Kırmızı", 0.5f, 1.5f, { state.adjust.gainR }, { state.adjust.gainR = it }),
            ToolDef("🟢", "Yeşil", 0.5f, 1.5f, { state.adjust.gainG }, { state.adjust.gainG = it }),
            ToolDef("🔵", "Mavi", 0.5f, 1.5f, { state.adjust.gainB }, { state.adjust.gainB = it })
        )
        val rv = horizontalRecycler()
        adjustAdapter = ToolAdapter(
            adjustTools.map { it.icon }, adjustTools.map { it.name }
        ) { pos -> bindToolSlider(adjustTools[pos]) }
        rv.adapter = adjustAdapter
        return rv
    }

    private fun buildEffectsPanel(): View {
        effectTools = listOf(
            ToolDef("🕳️", "Vinyet", 0f, 1f, { state.vignette }, { state.vignette = it }),
            ToolDef("🎞️", "Gren", 0f, 1f, { state.grain }, { state.grain = it }),
            ToolDef("💧", "Bulanıklık", 0f, 25f, { state.blur }, { state.blur = it }, heavy = true),
            ToolDef("🔪", "Netlik", 0f, 1f, { state.sharpen }, { state.sharpen = it }, heavy = true)
        )
        val rv = horizontalRecycler()
        effectAdapter = ToolAdapter(
            effectTools.map { it.icon }, effectTools.map { it.name }
        ) { pos -> bindToolSlider(effectTools[pos]) }
        rv.adapter = effectAdapter
        return rv
    }

    private fun bindToolSlider(tool: ToolDef) {
        showSlider(
            tool.name, tool.min, tool.max, tool.get(),
            onChange = { v -> tool.set(v) },
            onCommit = if (tool.heavy) {
                { reprocessPreview() }
            } else null
        )
    }

    private fun buildCropPanel(): View {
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
                pushUndo()
                action()
                editorView.invalidate()
            }
            row.addView(b)
        }

        addButton("Serbest") { state.cropAspect = null }
        addButton("1:1") { state.cropAspect = 1f }
        addButton("4:5") { state.cropAspect = 4f / 5f }
        addButton("3:4") { state.cropAspect = 3f / 4f }
        addButton("16:9") { state.cropAspect = 16f / 9f }
        addButton("9:16") { state.cropAspect = 9f / 16f }
        addButton("↻ 90°") { state.rotation = (state.rotation + 90) % 360 }
        addButton("⇋ Yatay Çevir") { state.flipH = !state.flipH }
        addButton("⇅ Dikey Çevir") { state.flipV = !state.flipV }

        val angle = Ui.toolButton(c, "∠ Açı")
        angle.setOnClickListener {
            showSlider("Açı", -45f, 45f, state.fineRotation, onChange = { v ->
                state.fineRotation = v
            })
        }
        row.addView(angle)
        return scroll
    }

    private fun buildTextPanel(): View {
        val c: Context = this
        val col = LinearLayout(c)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(Ui.dp(c, 8f), Ui.dp(c, 6f), Ui.dp(c, 8f), Ui.dp(c, 6f))

        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        val add = Ui.toolButton(c, "➕ Metin Ekle")
        add.setOnClickListener { showAddTextDialog() }
        row.addView(add)

        val del = Ui.toolButton(c, "🗑 Seçileni Sil")
        del.setOnClickListener {
            val idx = editorView.selectedSticker
            if (idx in state.stickers.indices) {
                pushUndo()
                state.stickers.removeAt(idx)
                editorView.selectSticker(-1)
                editorView.invalidate()
            } else {
                Toast.makeText(this, "Önce bir öğe seçin", Toast.LENGTH_SHORT).show()
            }
        }
        row.addView(del)

        val size = Ui.toolButton(c, "🔠 Boyut")
        size.setOnClickListener {
            val idx = editorView.selectedSticker
            if (idx in state.stickers.indices) {
                showSlider("Boyut", 0.03f, 0.5f, state.stickers[idx].sizeFrac, onChange = { v ->
                    if (idx in state.stickers.indices) state.stickers[idx].sizeFrac = v
                })
            } else {
                Toast.makeText(this, "Önce bir öğe seçin", Toast.LENGTH_SHORT).show()
            }
        }
        row.addView(size)
        col.addView(row)
        col.addView(buildPalette { color ->
            textColor = color
            val idx = editorView.selectedSticker
            if (idx in state.stickers.indices && !state.stickers[idx].isEmoji) {
                pushUndo()
                state.stickers[idx].color = color
                editorView.invalidate()
            }
        })
        return col
    }

    private fun buildDrawPanel(): View {
        val c: Context = this
        val col = LinearLayout(c)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(Ui.dp(c, 8f), Ui.dp(c, 6f), Ui.dp(c, 8f), Ui.dp(c, 6f))

        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        val size = Ui.toolButton(c, "✏️ Fırça Boyutu")
        size.setOnClickListener {
            showSlider(
                "Fırça", 0.005f, 0.08f, editorView.drawWidthFrac,
                pushUndoOnTouch = false,
                onChange = { v -> editorView.drawWidthFrac = v }
            )
        }
        row.addView(size)

        val undoStroke = Ui.toolButton(c, "↶ Son Çizim")
        undoStroke.setOnClickListener {
            if (state.strokes.isNotEmpty()) {
                pushUndo()
                state.strokes.removeAt(state.strokes.size - 1)
                editorView.invalidate()
            }
        }
        row.addView(undoStroke)

        val clear = Ui.toolButton(c, "🗑 Temizle")
        clear.setOnClickListener {
            if (state.strokes.isNotEmpty()) {
                pushUndo()
                state.strokes.clear()
                editorView.invalidate()
            }
        }
        row.addView(clear)
        col.addView(row)
        col.addView(buildPalette { color -> editorView.drawColor = color })
        return col
    }

    private fun buildEmojiPanel(): View {
        val rv = horizontalRecycler()
        rv.adapter = EmojiAdapter(Ui.EMOJIS) { emoji ->
            pushUndo()
            state.stickers.add(Sticker(emoji, Color.WHITE, 0.15f, 0.5f, 0.5f, true))
            editorView.selectSticker(state.stickers.size - 1)
            editorView.invalidate()
        }
        return rv
    }

    private fun buildPalette(onPick: (Int) -> Unit): View {
        val c: Context = this
        val scroll = HorizontalScrollView(c)
        scroll.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, Ui.dp(c, 6f), 0, 0)
        scroll.addView(row)
        for (color in Ui.PALETTE) {
            val v = View(c)
            val size = Ui.dp(c, 30f)
            val lp = LinearLayout.LayoutParams(size, size)
            lp.setMargins(Ui.dp(c, 5f), 0, Ui.dp(c, 5f), 0)
            v.layoutParams = lp
            val bg = Ui.rounded(color, size / 2f)
            bg.setStroke(Ui.dp(c, 1f), 0x66FFFFFF)
            v.background = bg
            v.setOnClickListener { onPick(color) }
            row.addView(v)
        }
        return scroll
    }

    private fun showAddTextDialog() {
        val c: Context = this
        val input = EditText(c)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.hint = "Metninizi yazın"
        input.setTextColor(Ui.TEXT)
        input.setHintTextColor(Ui.TEXT_DIM)
        val container = FrameLayout(c)
        val pad = Ui.dp(c, 20f)
        container.setPadding(pad, Ui.dp(c, 8f), pad, 0)
        container.addView(input)
        AlertDialog.Builder(c)
            .setTitle("Metin Ekle")
            .setView(container)
            .setPositiveButton("Ekle") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) {
                    pushUndo()
                    state.stickers.add(Sticker(text, textColor, 0.08f, 0.5f, 0.5f, false))
                    editorView.selectSticker(state.stickers.size - 1)
                    editorView.invalidate()
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    // ---------------------------------------------------------------- Görsel yükleme / işleme

    private fun makeThumb(src: Bitmap): Bitmap {
        val maxSide = max(src.width, src.height)
        val scale = 96f / maxSide
        return Bitmap.createScaledBitmap(
            src,
            max(1, (src.width * scale).toInt()),
            max(1, (src.height * scale).toInt()),
            true
        )
    }

    private fun loadImage() {
        val uri = imageUri ?: return
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                BitmapProcessor.decode(contentResolver, uri, PREVIEW_MAX)
            }
            if (bmp == null) {
                Toast.makeText(this@PhotoEditorActivity, "Görsel açılamadı", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            previewBase = bmp
            editorView.bitmap = bmp
            if (this@PhotoEditorActivity::filterAdapter.isInitialized) {
                filterAdapter.thumb = makeThumb(bmp)
                filterAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun reprocessPreview() {
        val base = previewBase ?: return
        val gen = ++processGeneration
        val blur = state.blur
        val sharpen = state.sharpen
        lifecycleScope.launch {
            val processed = withContext(Dispatchers.Default) {
                var b = base
                if (blur >= 1f) b = BitmapProcessor.stackBlur(b, blur.roundToInt())
                if (sharpen > 0.01f) b = BitmapProcessor.sharpen(b, sharpen)
                b
            }
            if (gen == processGeneration) {
                editorView.bitmap = processed
            }
        }
    }

    // ---------------------------------------------------------------- Geri al / yinele

    private fun pushUndo() {
        undoStack.addLast(state.deepCopy())
        if (undoStack.size > 60) undoStack.removeFirst()
        redoStack.clear()
        updateUndoButtons()
    }

    private fun undoEdit() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(state.deepCopy())
        state = undoStack.removeLast()
        afterHistoryChange()
    }

    private fun redoEdit() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(state.deepCopy())
        state = redoStack.removeLast()
        afterHistoryChange()
    }

    private fun afterHistoryChange() {
        editorView.state = state
        if (this::filterAdapter.isInitialized) {
            filterAdapter.selected = state.presetIndex
            filterAdapter.notifyDataSetChanged()
        }
        hideSlider()
        if (currentCategory == 0) showIntensitySliderIfNeeded()
        reprocessPreview()
        updateUndoButtons()
    }

    private fun updateUndoButtons() {
        btnUndo.alpha = if (undoStack.isEmpty()) 0.35f else 1f
        btnRedo.alpha = if (redoStack.isEmpty()) 0.35f else 1f
    }

    override fun onMutateStart() {
        pushUndo()
    }

    override fun onMutateEnd() {
        updateUndoButtons()
    }

    override fun onStickerSelectionChanged(index: Int) {
        // seçim vurgusu EditorView içinde çiziliyor
    }

    // ---------------------------------------------------------------- Kaydetme

    private fun requestSave() {
        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSave = true
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        doSave()
    }

    private fun doSave() {
        val uri = imageUri ?: return
        val dialog = AlertDialog.Builder(this)
            .setTitle("Kaydediliyor")
            .setMessage("Fotoğraf tam çözünürlükte işleniyor…")
            .setCancelable(false)
            .create()
        dialog.show()
        val currentState = state.deepCopy()
        val previewMax = max(previewBase?.width ?: 1, previewBase?.height ?: 1)
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.Default) {
                try {
                    var full = BitmapProcessor.decode(contentResolver, uri, EXPORT_MAX)
                        ?: return@withContext false
                    val fullMax = max(full.width, full.height)
                    val radiusScale = fullMax.toFloat() / previewMax.toFloat()
                    if (currentState.blur >= 1f) {
                        full = BitmapProcessor.stackBlur(
                            full, (currentState.blur * radiusScale).roundToInt().coerceAtMost(120)
                        )
                    }
                    if (currentState.sharpen > 0.01f) {
                        full = BitmapProcessor.sharpen(full, currentState.sharpen)
                    }
                    val size = Renderer.outputSize(full.width, full.height, currentState)
                    val out = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888)
                    Renderer.render(Canvas(out), full, currentState, size[0], size[1], noise)
                    SaveUtils.saveBitmap(this@PhotoEditorActivity, out)
                } catch (e: Exception) {
                    false
                } catch (e: OutOfMemoryError) {
                    false
                }
            }
            dialog.dismiss()
            Toast.makeText(
                this@PhotoEditorActivity,
                if (ok) "Kaydedildi: Galeri › Pictures › Kreatif Studio" else "Kaydetme başarısız oldu",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
