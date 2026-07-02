package com.kreatifstudio.editor

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.kreatifstudio.editor.filters.FilterPack
import com.kreatifstudio.editor.photo.PhotoEditorActivity
import com.kreatifstudio.editor.util.Ui
import com.kreatifstudio.editor.video.VideoEditorActivity

class MainActivity : AppCompatActivity() {

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                val intent = Intent(this, PhotoEditorActivity::class.java)
                intent.putExtra(PhotoEditorActivity.EXTRA_URI, uri.toString())
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(intent)
            }
        }

    private val pickVideo =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                val intent = Intent(this, VideoEditorActivity::class.java)
                intent.putExtra(VideoEditorActivity.EXTRA_URI, uri.toString())
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(intent)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val c: Context = this
        val scroll = ScrollView(c)
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF15121F.toInt(), 0xFF101014.toInt(), 0xFF0D1420.toInt())
        )
        scroll.background = bg
        scroll.isFillViewport = true

        val col = LinearLayout(c)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        val pad = Ui.dp(c, 24f)
        col.setPadding(pad, Ui.dp(c, 48f), pad, Ui.dp(c, 32f))
        scroll.addView(
            col,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val logo = TextView(c)
        logo.text = "🎨"
        logo.textSize = 56f
        logo.gravity = Gravity.CENTER
        col.addView(logo)

        val title = TextView(c)
        title.text = "Kreatif Studio"
        title.setTextColor(Ui.TEXT)
        title.textSize = 30f
        title.typeface = Typeface.DEFAULT_BOLD
        title.gravity = Gravity.CENTER
        col.addView(title)

        val filterCount = FilterPack.totalEffectCount()
        val subtitle = TextView(c)
        subtitle.text = "Grafik tasarımcılar ve içerik üreticileri için\n" +
            "$filterCount hazır filtre × foto + video, 25+ profesyonel araç"
        subtitle.setTextColor(Ui.TEXT_DIM)
        subtitle.textSize = 14f
        subtitle.gravity = Gravity.CENTER
        subtitle.setPadding(0, Ui.dp(c, 8f), 0, Ui.dp(c, 32f))
        col.addView(subtitle)

        col.addView(
            card(
                "📷", "Fotoğraf Düzenle",
                "$filterCount filtre • ayarlar • efektler • kırpma\nmetin • çizim • çıkartmalar",
                0xFF241E3A.toInt()
            ) {
                pickImage.launch(
                    PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        .build()
                )
            }
        )

        col.addView(
            card(
                "🎬", "Video Düzenle",
                "$filterCount filtre • renk ayarları • kesme\nhız • döndürme • en-boy oranı",
                0xFF1B2A38.toInt()
            ) {
                pickVideo.launch(
                    PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        .build()
                )
            }
        )

        val footer = TextView(c)
        footer.text = "Düzenlemeleriniz galeriye 'Kreatif Studio' klasörü olarak kaydedilir."
        footer.setTextColor(Ui.TEXT_DIM)
        footer.textSize = 12f
        footer.gravity = Gravity.CENTER
        footer.setPadding(0, Ui.dp(c, 24f), 0, 0)
        col.addView(footer)

        return scroll
    }

    private fun card(
        emoji: String,
        titleText: String,
        subtitleText: String,
        color: Int,
        onClick: () -> Unit
    ): View {
        val c: Context = this
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val pad = Ui.dp(c, 20f)
        row.setPadding(pad, pad, pad, pad)
        val bg = Ui.rounded(color, Ui.dp(c, 20f).toFloat())
        bg.setStroke(Ui.dp(c, 1f), 0x33FFFFFF)
        row.background = bg
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.bottomMargin = Ui.dp(c, 16f)
        row.layoutParams = lp
        row.isClickable = true
        row.setOnClickListener { onClick() }

        val icon = TextView(c)
        icon.text = emoji
        icon.textSize = 40f
        icon.setPadding(0, 0, Ui.dp(c, 16f), 0)
        row.addView(icon)

        val texts = LinearLayout(c)
        texts.orientation = LinearLayout.VERTICAL
        val title = TextView(c)
        title.text = titleText
        title.setTextColor(Color.WHITE)
        title.textSize = 19f
        title.typeface = Typeface.DEFAULT_BOLD
        texts.addView(title)
        val subtitle = TextView(c)
        subtitle.text = subtitleText
        subtitle.setTextColor(Ui.TEXT_DIM)
        subtitle.textSize = 12f
        texts.addView(subtitle)
        row.addView(texts)
        return row
    }
}
