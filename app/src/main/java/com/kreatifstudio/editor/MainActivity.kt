package com.kreatifstudio.editor

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kreatifstudio.editor.filters.FilterPack
import com.kreatifstudio.editor.photo.BitmapProcessor
import com.kreatifstudio.editor.photo.PhotoEditorActivity
import com.kreatifstudio.editor.util.LogoView
import com.kreatifstudio.editor.util.Ui
import com.kreatifstudio.editor.video.VideoEditorActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    class GalleryItem(val uri: Uri, val isVideo: Boolean, val dateAdded: Long)

    private lateinit var galleryAdapter: GalleryAdapter
    private lateinit var emptyText: TextView
    private lateinit var galleryCount: TextView

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) openPhotoEditor(uri)
        }

    private val pickVideo =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) openVideoEditor(uri)
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            loadGallery()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        requestReadPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        loadGallery()
    }

    private fun openPhotoEditor(uri: Uri) {
        val intent = Intent(this, PhotoEditorActivity::class.java)
        intent.putExtra(PhotoEditorActivity.EXTRA_URI, uri.toString())
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(intent)
    }

    private fun openVideoEditor(uri: Uri) {
        val intent = Intent(this, VideoEditorActivity::class.java)
        intent.putExtra(VideoEditorActivity.EXTRA_URI, uri.toString())
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(intent)
    }

    private fun requestReadPermissionIfNeeded() {
        val needed = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) !=
                PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.READ_MEDIA_IMAGES)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) !=
                PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    // ---------------------------------------------------------------- Arayüz

    private fun buildUi(): View {
        val c: Context = this
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF15121F.toInt(), 0xFF101014.toInt(), 0xFF0D1420.toInt())
        )
        val pad = Ui.dp(c, 16f)
        root.setPadding(pad, Ui.dp(c, 24f), pad, 0)

        // Başlık satırı: logo + isim
        val header = LinearLayout(c)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val logo = LogoView(c)
        val logoSize = Ui.dp(c, 46f)
        logo.layoutParams = LinearLayout.LayoutParams(logoSize, logoSize)
        header.addView(logo)
        val titles = LinearLayout(c)
        titles.orientation = LinearLayout.VERTICAL
        titles.setPadding(Ui.dp(c, 12f), 0, 0, 0)
        val title = TextView(c)
        title.text = "Kreatif Studio"
        title.setTextColor(Ui.TEXT)
        title.textSize = 22f
        title.typeface = Typeface.DEFAULT_BOLD
        titles.addView(title)
        val filterCount = FilterPack.totalEffectCount()
        val subtitle = TextView(c)
        subtitle.text = "$filterCount filtre & efekt • foto + video • katman • maske"
        subtitle.setTextColor(Ui.TEXT_DIM)
        subtitle.textSize = 12f
        titles.addView(subtitle)
        header.addView(titles)
        root.addView(header)

        // Aksiyon kartları
        val actions = LinearLayout(c)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.setPadding(0, Ui.dp(c, 16f), 0, Ui.dp(c, 8f))
        actions.addView(
            actionCard("📷", "Fotoğraf\nDüzenle", 0xFF241E3A.toInt()) {
                pickImage.launch(
                    PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        .build()
                )
            }
        )
        actions.addView(
            actionCard("🎬", "Video\nDüzenle", 0xFF1B2A38.toInt()) {
                pickVideo.launch(
                    PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        .build()
                )
            }
        )
        root.addView(actions)

        // Galeri başlığı
        val galleryHeader = LinearLayout(c)
        galleryHeader.orientation = LinearLayout.HORIZONTAL
        galleryHeader.gravity = Gravity.CENTER_VERTICAL
        galleryHeader.setPadding(0, Ui.dp(c, 8f), 0, Ui.dp(c, 8f))
        val galleryTitle = TextView(c)
        galleryTitle.text = "🖼 Düzenlemelerim"
        galleryTitle.setTextColor(Ui.TEXT)
        galleryTitle.textSize = 16f
        galleryTitle.typeface = Typeface.DEFAULT_BOLD
        galleryTitle.layoutParams =
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        galleryHeader.addView(galleryTitle)
        galleryCount = TextView(c)
        galleryCount.setTextColor(Ui.TEXT_DIM)
        galleryCount.textSize = 12f
        galleryHeader.addView(galleryCount)
        root.addView(galleryHeader)

        emptyText = TextView(c)
        emptyText.text = "Henüz düzenleme yok.\nYukarıdan bir fotoğraf veya video seçerek başlayın —\nkaydettikleriniz burada görünecek ve tek dokunuşla yeniden düzenlenebilecek."
        emptyText.setTextColor(Ui.TEXT_DIM)
        emptyText.textSize = 13f
        emptyText.gravity = Gravity.CENTER
        emptyText.setPadding(0, Ui.dp(c, 32f), 0, 0)
        root.addView(emptyText)

        val rv = RecyclerView(c)
        rv.layoutManager = GridLayoutManager(c, 3)
        galleryAdapter = GalleryAdapter(this) { item ->
            if (item.isVideo) openVideoEditor(item.uri) else openPhotoEditor(item.uri)
        }
        rv.adapter = galleryAdapter
        root.addView(
            rv,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        return root
    }

    private fun actionCard(emoji: String, text: String, color: Int, onClick: () -> Unit): View {
        val c: Context = this
        val col = LinearLayout(c)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        val pad = Ui.dp(c, 14f)
        col.setPadding(pad, pad, pad, pad)
        val bg = Ui.rounded(color, Ui.dp(c, 18f).toFloat())
        bg.setStroke(Ui.dp(c, 1f), 0x33FFFFFF)
        col.background = bg
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(Ui.dp(c, 4f), 0, Ui.dp(c, 4f), 0)
        col.layoutParams = lp
        col.isClickable = true
        col.setOnClickListener { onClick() }
        val icon = TextView(c)
        icon.text = emoji
        icon.textSize = 32f
        icon.gravity = Gravity.CENTER
        col.addView(icon)
        val label = TextView(c)
        label.text = text
        label.setTextColor(Color.WHITE)
        label.textSize = 14f
        label.typeface = Typeface.DEFAULT_BOLD
        label.gravity = Gravity.CENTER
        col.addView(label)
        return col
    }

    // ---------------------------------------------------------------- Galeri

    private fun loadGallery() {
        if (!this::galleryAdapter.isInitialized) return
        lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) { queryEdited() }
            galleryAdapter.submit(items)
            emptyText.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
            galleryCount.text = if (items.isEmpty()) "" else "${items.size} öğe"
        }
    }

    private fun queryEdited(): List<GalleryItem> {
        val items = ArrayList<GalleryItem>()
        queryCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, items)
        queryCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, items)
        items.sortByDescending { it.dateAdded }
        return if (items.size > 90) items.subList(0, 90) else items
    }

    private fun queryCollection(collection: Uri, isVideo: Boolean, out: MutableList<GalleryItem>) {
        try {
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DATE_ADDED
            )
            val selection: String
            val args: Array<String>
            if (Build.VERSION.SDK_INT >= 29) {
                selection = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?"
                args = arrayOf("%Kreatif Studio%")
            } else {
                selection = MediaStore.MediaColumns.DATA + " LIKE ?"
                args = arrayOf("%/Kreatif Studio/%")
            }
            contentResolver.query(
                collection, projection, selection, args,
                MediaStore.MediaColumns.DATE_ADDED + " DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    out.add(
                        GalleryItem(
                            ContentUris.withAppendedId(collection, id),
                            isVideo,
                            cursor.getLong(dateCol)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // izin yoksa veya sorgu başarısızsa boş liste ile devam
        }
    }

    class GalleryAdapter(
        private val activity: MainActivity,
        private val onClick: (GalleryItem) -> Unit
    ) : RecyclerView.Adapter<GalleryAdapter.VH>() {

        private val items = ArrayList<GalleryItem>()
        private val thumbCache = LruCache<String, Bitmap>(80)

        fun submit(newItems: List<GalleryItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        class VH(val root: FrameLayout, val image: ImageView, val badge: TextView) :
            RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val c = parent.context
            val root = FrameLayout(c)
            val lp = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 116f)
            )
            lp.setMargins(Ui.dp(c, 3f), Ui.dp(c, 3f), Ui.dp(c, 3f), Ui.dp(c, 3f))
            root.layoutParams = lp
            val image = ImageView(c)
            image.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            image.scaleType = ImageView.ScaleType.CENTER_CROP
            image.background = Ui.rounded(Ui.PANEL_LIGHT, Ui.dp(c, 10f).toFloat())
            image.clipToOutline = true
            root.addView(image)
            val badge = TextView(c)
            badge.textSize = 14f
            val blp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            blp.gravity = Gravity.TOP or Gravity.END
            blp.setMargins(0, Ui.dp(c, 4f), Ui.dp(c, 6f), 0)
            badge.layoutParams = blp
            root.addView(badge)
            return VH(root, image, badge)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.badge.text = if (item.isVideo) "🎬" else ""
            holder.image.setImageBitmap(null)
            val key = item.uri.toString()
            holder.image.tag = key
            val cached = thumbCache.get(key)
            if (cached != null) {
                holder.image.setImageBitmap(cached)
            } else {
                activity.lifecycleScope.launch {
                    val bmp = withContext(Dispatchers.IO) { loadThumb(item) }
                    if (bmp != null) {
                        thumbCache.put(key, bmp)
                        if (holder.image.tag == key) holder.image.setImageBitmap(bmp)
                    }
                }
            }
            holder.root.setOnClickListener { onClick(item) }
        }

        private fun loadThumb(item: GalleryItem): Bitmap? {
            return try {
                if (Build.VERSION.SDK_INT >= 29) {
                    activity.contentResolver.loadThumbnail(item.uri, Size(320, 320), null)
                } else if (item.isVideo) {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(activity, item.uri)
                    val frame = retriever.getFrameAtTime(0)
                    retriever.release()
                    frame
                } else {
                    BitmapProcessor.decode(activity.contentResolver, item.uri, 320)
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}
