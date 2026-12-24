package studio.evk.islandlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PhotoTiles {
    private const val DIR_NAME = "photos"
    private const val EXT = ".webp"
    private const val MAX_STORED_SIDE = 960
    private const val WEBP_QUALITY = 90
    private const val CACHE_BYTES = 4 * 1024 * 1024

    private val versions = mutableStateMapOf<String, Int>()
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.allocationByteCount.coerceAtLeast(1)
    }

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    fun version(id: String): Int = versions[id] ?: 0

    private fun dir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME)

    private fun fileFor(context: Context, id: String): File? {
        if (!id.isSafePhotoId()) return null
        return File(dir(context), id + EXT)
    }

    private fun evictCache(id: String) {
        val prefix = "$id:"
        for (key in cache.snapshot().keys) {
            if (key.startsWith(prefix)) cache.remove(key)
        }
    }

    fun markUpdated(id: String) {
        evictCache(id)
        versions[id] = (versions[id] ?: 0) + 1
    }

    fun evict(id: String) {
        evictCache(id)
        versions.remove(id)
    }

    fun importFromUri(context: Context, uri: Uri, id: String, maxDim: Int = MAX_STORED_SIDE): Boolean {
        val target = fileFor(context, id) ?: return false
        val parent = target.parentFile ?: return false
        val tmp = File(parent, "$id.tmp")
        var bitmap: Bitmap? = null
        return runCatching {
            if (!parent.exists() && !parent.mkdirs()) return false
            val source = ImageDecoder.createSource(context.applicationContext.contentResolver, uri)
            bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val w = info.size.width
                val h = info.size.height
                val longest = max(w, h)
                if (w > 0 && h > 0 && longest > maxDim) {
                    val scale = maxDim.toFloat() / longest
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
            val decoded = bitmap
            FileOutputStream(tmp).use { out ->
                check(decoded.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, out))
                out.flush()
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            evictCache(id)
            true
        }.getOrElse {
            runCatching { if (tmp.exists()) tmp.delete() }
            false
        }.also {
            bitmap?.recycle()
        }
    }

    fun delete(context: Context, id: String) {
        evictCache(id)
        val file = fileFor(context, id) ?: return
        runCatching { if (file.exists()) file.delete() }
        val tmp = File(file.parentFile, "$id.tmp")
        runCatching { if (tmp.exists()) tmp.delete() }
    }

    fun decode(context: Context, id: String, reqW: Int, reqH: Int): Bitmap? {
        val file = fileFor(context, id) ?: return null
        if (!file.isFile) return null
        val rawMax = max(reqW, reqH).coerceIn(64, MAX_STORED_SIDE)
        val bucket = ((rawMax + 63) / 64) * 64
        val stamp = file.lastModified()
        val key = "$id:$bucket:$stamp"
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            val source = ImageDecoder.createSource(file)
            val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val w = info.size.width
                val h = info.size.height
                val longest = max(w, h)
                if (w > 0 && h > 0 && longest > bucket) {
                    val scale = bucket.toFloat() / longest
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
            cache.put(key, bmp)
            bmp
        }.getOrNull()
    }
}

@Composable
fun PhotoBadge(tint: Long) {
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(ComposeColor(tint)),
        contentAlignment = Alignment.Center
    ) {
        PhotoVectorIcon(ComposeColor.White, 18.dp)
    }
}

@Composable
fun PhotoVectorIcon(color: ComposeColor, size: Dp) {
    ComposeCanvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.1f, h * 0.16f),
            size = Size(w * 0.8f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = stroke
        )
        drawCircle(
            color = color,
            radius = w * 0.075f,
            center = Offset(w * 0.32f, h * 0.38f)
        )
        val mountain = ComposePath().apply {
            moveTo(w * 0.14f, h * 0.74f)
            lineTo(w * 0.41f, h * 0.49f)
            lineTo(w * 0.56f, h * 0.64f)
            lineTo(w * 0.69f, h * 0.51f)
            lineTo(w * 0.86f, h * 0.74f)
        }
        drawPath(mountain, color = color, style = stroke)
    }
}

@Composable
fun PhotoTileImage(photoId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val rev = PhotoTiles.version(photoId)
    val image by produceState<ImageBitmap?>(null, photoId, rev) {
        value = withContext(Dispatchers.IO) {
            PhotoTiles.decode(context, photoId, 512, 512)?.asImageBitmap()
        }
    }
    val bmp = image
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = tr(R.string.lab_photo),
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier.background(ComposeColor.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            PhotoVectorIcon(ComposeColor.White.copy(alpha = 0.72f), 26.dp)
        }
    }
}

class PhotoPlaceholderDrawable(color: Int, private val sidePx: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(min(b.width(), b.height()), sidePx).toFloat()
        if (s <= 0f) return
        val ox = b.exactCenterX() - s * 0.5f
        val oy = b.exactCenterY() - s * 0.5f
        paint.strokeWidth = s * 0.09f
        rect.set(ox + s * 0.1f, oy + s * 0.16f, ox + s * 0.9f, oy + s * 0.84f)
        canvas.drawRoundRect(rect, s * 0.14f, s * 0.14f, paint)
        canvas.drawCircle(ox + s * 0.32f, oy + s * 0.38f, s * 0.075f, dot)
        path.rewind()
        path.moveTo(ox + s * 0.14f, oy + s * 0.74f)
        path.lineTo(ox + s * 0.41f, oy + s * 0.49f)
        path.lineTo(ox + s * 0.56f, oy + s * 0.64f)
        path.lineTo(ox + s * 0.69f, oy + s * 0.51f)
        path.lineTo(ox + s * 0.86f, oy + s * 0.74f)
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        dot.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        dot.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class WindowSizeIconDrawable(
    private val option: WindowSize,
    private val density: Float
) : Drawable() {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55ffffff
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2effffff
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val arrow = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        if (s <= 0f) return
        val ox = b.exactCenterX() - s * 0.5f
        val oy = b.exactCenterY() - s * 0.5f
        val sw = (1.55f * density).coerceIn(1.2f, s * 0.1f)
        stroke.strokeWidth = sw
        frame.strokeWidth = (1.1f * density).coerceIn(1f, sw * 0.75f)
        val r = s * 0.13f

        fun drawOuter() {
            rect.set(ox + s * 0.08f, oy + s * 0.08f, ox + s * 0.92f, oy + s * 0.92f)
            canvas.drawRoundRect(rect, s * 0.16f, s * 0.16f, frame)
        }

        fun drawWindow(l: Float, t: Float, ri: Float, bo: Float, corner: Float = r) {
            rect.set(ox + s * l, oy + s * t, ox + s * ri, oy + s * bo)
            canvas.drawRoundRect(rect, corner, corner, fill)
            canvas.drawRoundRect(rect, corner, corner, stroke)
        }

        when (option) {
            WindowSize.PHONE -> {
                drawOuter()
                drawWindow(0.22f, 0.17f, 0.78f, 0.83f, s * 0.11f)
                canvas.drawLine(ox + s * 0.40f, oy + s * 0.27f, ox + s * 0.60f, oy + s * 0.27f, stroke)
            }
            WindowSize.STANDARD -> {
                drawOuter()
                drawWindow(0.32f, 0.13f, 0.68f, 0.87f, s * 0.10f)
            }
            WindowSize.LARGE -> {
                drawOuter()
                drawWindow(0.17f, 0.09f, 0.83f, 0.91f, s * 0.11f)
            }
            WindowSize.MAX -> {
                drawWindow(0.09f, 0.09f, 0.91f, 0.91f, s * 0.16f)
                arrow.rewind()
                arrow.moveTo(ox + s * 0.27f, oy + s * 0.43f)
                arrow.lineTo(ox + s * 0.27f, oy + s * 0.27f)
                arrow.lineTo(ox + s * 0.43f, oy + s * 0.27f)
                arrow.moveTo(ox + s * 0.73f, oy + s * 0.57f)
                arrow.lineTo(ox + s * 0.73f, oy + s * 0.73f)
                arrow.lineTo(ox + s * 0.57f, oy + s * 0.73f)
                canvas.drawPath(arrow, stroke)
            }
            WindowSize.SQUARE -> {
                drawOuter()
                drawWindow(0.22f, 0.22f, 0.78f, 0.78f, s * 0.11f)
            }
            WindowSize.APP -> {
                drawWindow(0.13f, 0.13f, 0.87f, 0.87f, s * 0.16f)
                arrow.rewind()
                arrow.moveTo(ox + s * 0.35f, oy + s * 0.65f)
                arrow.lineTo(ox + s * 0.65f, oy + s * 0.35f)
                arrow.moveTo(ox + s * 0.43f, oy + s * 0.35f)
                arrow.lineTo(ox + s * 0.65f, oy + s * 0.35f)
                arrow.lineTo(ox + s * 0.65f, oy + s * 0.57f)
                canvas.drawPath(arrow, stroke)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        stroke.alpha = alpha
        frame.alpha = (alpha * 0x55) / 255
        fill.alpha = (alpha * 0x2e) / 255
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        stroke.colorFilter = colorFilter
        frame.colorFilter = colorFilter
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
