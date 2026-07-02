package com.kreatifstudio.editor.util

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.kreatifstudio.editor.filters.ColorMatrixBuilder
import com.kreatifstudio.editor.filters.FilterPreset

/** Filtre şeridi: küçük önizleme + isim. Önizleme, tek küçük bitmap üzerine
 *  ColorMatrix uygulanarak anında üretilir. */
class FilterAdapter(
    private val presets: List<FilterPreset>,
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<FilterAdapter.VH>() {

    var thumb: Bitmap? = null
    var selected: Int = 0

    class VH(
        val root: LinearLayout,
        val image: ImageView,
        val label: TextView
    ) : RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val c = parent.context
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        val pad = Ui.dp(c, 4f)
        root.setPadding(pad, pad, pad, pad)
        root.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        val image = ImageView(c)
        val size = Ui.dp(c, 62f)
        val ilp = LinearLayout.LayoutParams(size, size)
        image.layoutParams = ilp
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        image.background = Ui.rounded(Ui.PANEL_LIGHT, Ui.dp(c, 10f).toFloat())
        image.clipToOutline = true
        root.addView(image)
        val label = TextView(c)
        label.setTextColor(Ui.TEXT_DIM)
        label.textSize = 10f
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        val llp = LinearLayout.LayoutParams(
            Ui.dp(c, 66f), ViewGroup.LayoutParams.WRAP_CONTENT
        )
        llp.topMargin = Ui.dp(c, 3f)
        label.layoutParams = llp
        root.addView(label)
        return VH(root, image, label)
    }

    override fun getItemCount(): Int = presets.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val preset = presets[position]
        holder.image.setImageBitmap(thumb)
        holder.image.colorFilter =
            ColorMatrixColorFilter(ColorMatrixBuilder.single(preset.params))
        holder.label.text = preset.name
        holder.label.setTextColor(if (position == selected) Ui.ACCENT else Ui.TEXT_DIM)
        holder.image.background = Ui.rounded(
            if (position == selected) Ui.ACCENT else Ui.PANEL_LIGHT,
            Ui.dp(holder.root.context, 10f).toFloat()
        )
        holder.root.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                val old = selected
                selected = pos
                notifyItemChanged(old)
                notifyItemChanged(pos)
                onClick(pos)
            }
        }
    }
}

/** Ayar/efekt araç şeridi: emoji ikon + isim, seçilebilir. */
class ToolAdapter(
    private val icons: List<String>,
    private val names: List<String>,
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<ToolAdapter.VH>() {

    var selected: Int = -1

    class VH(val root: LinearLayout, val icon: TextView, val label: TextView) :
        RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val c = parent.context
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        val pad = Ui.dp(c, 6f)
        root.setPadding(pad, pad, pad, pad)
        root.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        val icon = TextView(c)
        icon.textSize = 22f
        icon.gravity = Gravity.CENTER
        val isize = Ui.dp(c, 52f)
        icon.layoutParams = LinearLayout.LayoutParams(isize, isize)
        icon.background = Ui.rounded(Ui.PANEL_LIGHT, Ui.dp(c, 12f).toFloat())
        root.addView(icon)
        val label = TextView(c)
        label.setTextColor(Ui.TEXT_DIM)
        label.textSize = 10f
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        val llp = LinearLayout.LayoutParams(
            Ui.dp(c, 64f), ViewGroup.LayoutParams.WRAP_CONTENT
        )
        llp.topMargin = Ui.dp(c, 3f)
        label.layoutParams = llp
        root.addView(label)
        return VH(root, icon, label)
    }

    override fun getItemCount(): Int = names.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.icon.text = icons[position]
        holder.label.text = names[position]
        val c = holder.root.context
        holder.icon.background = Ui.rounded(
            if (position == selected) Ui.ACCENT else Ui.PANEL_LIGHT,
            Ui.dp(c, 12f).toFloat()
        )
        holder.label.setTextColor(if (position == selected) Ui.ACCENT else Ui.TEXT_DIM)
        holder.root.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                val old = selected
                selected = pos
                notifyItemChanged(old)
                notifyItemChanged(pos)
                onClick(pos)
            }
        }
    }
}

/** Emoji çıkartma şeridi. */
class EmojiAdapter(
    private val emojis: List<String>,
    private val onClick: (String) -> Unit
) : RecyclerView.Adapter<EmojiAdapter.VH>() {

    class VH(val label: TextView) : RecyclerView.ViewHolder(label)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val c = parent.context
        val tv = TextView(c)
        tv.textSize = 28f
        tv.gravity = Gravity.CENTER
        val size = Ui.dp(c, 52f)
        tv.layoutParams = RecyclerView.LayoutParams(size, size)
        tv.setTextColor(Color.WHITE)
        return VH(tv)
    }

    override fun getItemCount(): Int = emojis.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.label.text = emojis[position]
        holder.label.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onClick(emojis[pos])
        }
    }
}
