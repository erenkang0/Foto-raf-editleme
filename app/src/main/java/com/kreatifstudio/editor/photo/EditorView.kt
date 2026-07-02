package com.kreatifstudio.editor.photo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

class EditorView(context: Context) : View(context) {

    enum class Mode { NONE, DRAW, STICKER, MASK, LAYER }

    interface Listener {
        /** Kalıcı bir değişiklik başlamadan hemen önce (geri al yığını için). */
        fun onMutateStart()

        /** Değişiklik tamamlandığında (arayüz tazeleme için). */
        fun onMutateEnd()

        fun onStickerSelectionChanged(index: Int)
    }

    var bitmap: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }
    var state: EditState = EditState()
        set(value) {
            field = value
            if (selectedSticker >= value.stickers.size) selectedSticker = -1
            if (selectedLayer >= value.layers.size) selectedLayer = -1
            invalidateMaskCache()
            invalidate()
        }
    var noise: Bitmap? = null
    val layerBitmaps: MutableMap<String, Bitmap> = HashMap()
    var mode: Mode = Mode.NONE
        set(value) {
            field = value
            if (value != Mode.STICKER) {
                selectedSticker = -1
                listener?.onStickerSelectionChanged(-1)
            }
            if (value != Mode.LAYER) selectedLayer = -1
            invalidate()
        }
    var listener: Listener? = null
    var drawColor: Int = Color.WHITE
    var drawWidthFrac: Float = 0.02f
    var maskBrushWidthFrac: Float = 0.08f
    var selectedSticker: Int = -1
        private set
    var selectedLayer: Int = -1
        private set

    // onDraw'da hesaplanan yerleşim
    private var fitScale = 1f
    private var offX = 0f
    private var offY = 0f
    private var outW = 1
    private var outH = 1

    private var activeStroke: Stroke? = null
    private var dragging = false
    private var pinchStartDist = 0f
    private var pinchStartSize = 0f
    private var mutating = false

    private var brushMaskCache: Bitmap? = null
    private var brushMaskDirty = true

    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 3f
        pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
    }

    fun invalidateMaskCache() {
        brushMaskDirty = true
        invalidate()
    }

    private fun currentBrushMask(): Bitmap? {
        if (state.mask.type != MaskState.TYPE_BRUSH) return null
        if (brushMaskDirty || brushMaskCache == null) {
            brushMaskCache = Renderer.buildBrushMask(state.mask, outW, outH)
            brushMaskDirty = false
        }
        return brushMaskCache
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        val size = Renderer.outputSize(bmp.width, bmp.height, state)
        outW = size[0]
        outH = size[1]
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0 || vh <= 0) return
        fitScale = min(vw / outW, vh / outH)
        offX = (vw - outW * fitScale) / 2f
        offY = (vh - outH * fitScale) / 2f

        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(fitScale, fitScale)
        canvas.clipRect(0, 0, outW, outH)
        Renderer.render(canvas, bmp, state, outW, outH, noise, layerBitmaps, currentBrushMask())

        selPaint.strokeWidth = 3f / fitScale
        if (mode == Mode.STICKER && selectedSticker in state.stickers.indices) {
            val st = state.stickers[selectedSticker]
            val half = Renderer.stickerHalfSize(st, outW, outH)
            val cx = st.xFrac * outW
            val cy = st.yFrac * outH
            canvas.drawRect(cx - half[0], cy - half[1], cx + half[0], cy + half[1], selPaint)
        }
        if (mode == Mode.LAYER && selectedLayer in state.layers.indices) {
            val layer = state.layers[selectedLayer]
            val half = Renderer.layerHalfSize(layer, layerBitmaps[layer.uri], outW, outH)
            val cx = layer.xFrac * outW
            val cy = layer.yFrac * outH
            canvas.drawRect(cx - half[0], cy - half[1], cx + half[0], cy + half[1], selPaint)
        }
        canvas.restore()
    }

    private fun toOutX(viewX: Float): Float = (viewX - offX) / fitScale
    private fun toOutY(viewY: Float): Float = (viewY - offY) / fitScale

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        return when (mode) {
            Mode.DRAW -> handleDraw(event)
            Mode.MASK -> handleMaskBrush(event)
            Mode.STICKER -> handleSticker(event)
            Mode.LAYER -> handleLayer(event)
            Mode.NONE -> false
        }
    }

    private fun handleDraw(event: MotionEvent): Boolean {
        val fx = (toOutX(event.x) / outW).coerceIn(0f, 1f)
        val fy = (toOutY(event.y) / outH).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                listener?.onMutateStart()
                mutating = true
                val stroke = Stroke(mutableListOf(fx, fy), drawColor, drawWidthFrac)
                activeStroke = stroke
                state.strokes.add(stroke)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                activeStroke?.points?.apply {
                    add(fx)
                    add(fy)
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeStroke = null
                if (mutating) {
                    mutating = false
                    listener?.onMutateEnd()
                }
            }
        }
        return true
    }

    private fun handleMaskBrush(event: MotionEvent): Boolean {
        if (state.mask.type != MaskState.TYPE_BRUSH) return false
        val fx = (toOutX(event.x) / outW).coerceIn(0f, 1f)
        val fy = (toOutY(event.y) / outH).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                listener?.onMutateStart()
                mutating = true
                val stroke = Stroke(mutableListOf(fx, fy), Color.WHITE, maskBrushWidthFrac)
                activeStroke = stroke
                state.mask.strokes.add(stroke)
                brushMaskDirty = true
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                activeStroke?.points?.apply {
                    add(fx)
                    add(fy)
                }
                brushMaskDirty = true
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeStroke = null
                brushMaskDirty = true
                if (mutating) {
                    mutating = false
                    listener?.onMutateEnd()
                }
                invalidate()
            }
        }
        return true
    }

    private fun pinchDist(event: MotionEvent): Float = hypot(
        (event.getX(0) - event.getX(1)).toDouble(),
        (event.getY(0) - event.getY(1)).toDouble()
    ).toFloat()

    private fun handleSticker(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val ox = toOutX(event.x)
                val oy = toOutY(event.y)
                var hit = -1
                for (i in state.stickers.indices.reversed()) {
                    val st = state.stickers[i]
                    val half = Renderer.stickerHalfSize(st, outW, outH)
                    val cx = st.xFrac * outW
                    val cy = st.yFrac * outH
                    if (ox >= cx - half[0] && ox <= cx + half[0] &&
                        oy >= cy - half[1] && oy <= cy + half[1]
                    ) {
                        hit = i
                        break
                    }
                }
                selectedSticker = hit
                listener?.onStickerSelectionChanged(hit)
                dragging = hit >= 0
                if (dragging) {
                    listener?.onMutateStart()
                    mutating = true
                }
                invalidate()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2 && selectedSticker in state.stickers.indices) {
                    pinchStartDist = pinchDist(event)
                    pinchStartSize = state.stickers[selectedSticker].sizeFrac
                    dragging = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2 && selectedSticker in state.stickers.indices && pinchStartDist > 0f) {
                    val st = state.stickers[selectedSticker]
                    st.sizeFrac = (pinchStartSize * pinchDist(event) / pinchStartDist).coerceIn(0.03f, 0.7f)
                    invalidate()
                } else if (dragging && selectedSticker in state.stickers.indices) {
                    val st = state.stickers[selectedSticker]
                    st.xFrac = (toOutX(event.x) / outW).coerceIn(0f, 1f)
                    st.yFrac = (toOutY(event.y) / outH).coerceIn(0f, 1f)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                pinchStartDist = 0f
                if (mutating) {
                    mutating = false
                    listener?.onMutateEnd()
                }
            }
        }
        return true
    }

    private fun handleLayer(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val ox = toOutX(event.x)
                val oy = toOutY(event.y)
                var hit = -1
                for (i in state.layers.indices.reversed()) {
                    val layer = state.layers[i]
                    val half = Renderer.layerHalfSize(layer, layerBitmaps[layer.uri], outW, outH)
                    val cx = layer.xFrac * outW
                    val cy = layer.yFrac * outH
                    if (ox >= cx - half[0] && ox <= cx + half[0] &&
                        oy >= cy - half[1] && oy <= cy + half[1]
                    ) {
                        hit = i
                        break
                    }
                }
                if (hit >= 0) selectedLayer = hit
                dragging = hit >= 0
                if (dragging) {
                    listener?.onMutateStart()
                    mutating = true
                }
                invalidate()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2 && selectedLayer in state.layers.indices) {
                    pinchStartDist = pinchDist(event)
                    pinchStartSize = state.layers[selectedLayer].widthFrac
                    dragging = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2 && selectedLayer in state.layers.indices && pinchStartDist > 0f) {
                    val layer = state.layers[selectedLayer]
                    layer.widthFrac = (pinchStartSize * pinchDist(event) / pinchStartDist).coerceIn(0.08f, 1.6f)
                    invalidate()
                } else if (dragging && selectedLayer in state.layers.indices) {
                    val layer = state.layers[selectedLayer]
                    layer.xFrac = (toOutX(event.x) / outW).coerceIn(0f, 1f)
                    layer.yFrac = (toOutY(event.y) / outH).coerceIn(0f, 1f)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                pinchStartDist = 0f
                if (mutating) {
                    mutating = false
                    listener?.onMutateEnd()
                }
            }
        }
        return true
    }

    fun selectSticker(index: Int) {
        selectedSticker = if (index in state.stickers.indices) index else -1
        listener?.onStickerSelectionChanged(selectedSticker)
        invalidate()
    }

    fun selectLayer(index: Int) {
        selectedLayer = if (index in state.layers.indices) index else -1
        invalidate()
    }
}
