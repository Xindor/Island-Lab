package studio.evk.islandlab

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

const val CLOCK_KEY = "@tool:clock"
const val BATTERY_KEY = "@tool:battery"
const val TOOL_PREFIX = "@tool:"
const val QUICK_SEARCH_KEY = "@tool:search"
const val WEATHER_KEY = "@tool:weather"
const val ROTATION_KEY = "@tool:rotation"

enum class SearchEngine(val code: String, private val labelText: () -> String, val homeUrl: String, val queryPrefix: String) {
    GOOGLE("google", { "Google" }, "https://www.google.com", "https://www.google.com/search?q="),
    YANDEX("yandex", { tr(R.string.lab_yandex) }, "https://ya.ru", "https://yandex.ru/search/?text="),
    DUCKDUCKGO("ddg", { "DuckDuckGo" }, "https://duckduckgo.com", "https://duckduckgo.com/?q=");

    val label: String get() = labelText()

    fun urlFor(query: String): String {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) homeUrl else queryPrefix + Uri.encode(trimmed)
    }

    companion object {
        fun fromCode(code: String): SearchEngine =
            entries.firstOrNull { it.code == code } ?: GOOGLE
    }
}

fun toolLabel(key: String): String = when (key) {
    ANALOG_KEY -> tr(R.string.analog_tile)
    STORAGE_KEY -> tr(R.string.storage_tile)
    SUMMARY_KEY -> tr(R.string.summary_tile)
    CALENDAR_KEY -> tr(R.string.lab_calendar)
    DRAWER -> tr(R.string.lab_all_apps)
    PHOTO_PREFIX -> tr(R.string.lab_photo)
    CLOCK_KEY -> tr(R.string.clock_tile)
    BATTERY_KEY -> tr(R.string.battery_tile)
    QUICK_SEARCH_KEY -> tr(R.string.lab_search)
    WEATHER_KEY -> tr(R.string.lab_weather)
    ROTATION_KEY -> tr(R.string.lab_rotate)
    else -> tr(R.string.lab_tile)
}

fun Context.openQuickSearch(query: String, engine: SearchEngine = lab.config.searchEngine): String {
    val trimmed = query.trim()
    val url = engine.urlFor(trimmed)
    val viewIntent = Intent(Intent.ACTION_VIEW, url.toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { startActivity(viewIntent) }.isSuccess) {
        return if (trimmed.isEmpty()) tr(R.string.lab_browser_opened) else tr(R.string.lab_browser_search)
    }
    if (trimmed.isNotEmpty()) {
        val webSearch = Intent(Intent.ACTION_WEB_SEARCH)
            .putExtra(SearchManager.QUERY, trimmed)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { startActivity(webSearch) }.isSuccess) {
            return tr(R.string.lab_search)
        }
    }
    return tr(R.string.lab_couldn_t_open_browser)
}

private val knownWeatherPackages = listOf(
    "com.miui.weather2",
    "com.xiaomi.weather",
    "com.google.android.apps.weather",
    "com.sec.android.daemonapp",
    "com.coloros.weather2",
    "com.heytap.weather",
    "com.oneplus.weather",
    "com.huawei.android.totemweather",
    "com.vivo.weather",
    "com.asus.weathertime"
)

fun Context.openWeatherShortcut(): String {
    val pm = packageManager
    for (pkg in knownWeatherPackages) {
        val launch = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { startActivity(launch) }.isSuccess) return tr(R.string.lab_weather_opened)
    }
    val categoryIntent = Intent(Intent.ACTION_MAIN)
        .addCategory("android.intent.category.APP_WEATHER")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { startActivity(categoryIntent) }.isSuccess) return tr(R.string.lab_weather_opened)
    val fallbackApp = runCatching {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(query, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
            .firstOrNull { info ->
                info.activityInfo.exported &&
                    info.activityInfo.packageName != packageName &&
                    info.activityInfo.packageName.contains("weather", ignoreCase = true)
            }?.activityInfo
    }.getOrNull()
    if (fallbackApp != null) {
        val intent = Intent.makeMainActivity(
            android.content.ComponentName(fallbackApp.packageName, fallbackApp.name)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { startActivity(intent) }.isSuccess) return tr(R.string.lab_weather_opened)
    }
    val forecastUrl = "https://www.google.com/search?q=" + Uri.encode(tr(R.string.lab_weather_338))
    val browser = Intent(Intent.ACTION_VIEW, forecastUrl.toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { startActivity(browser) }.isSuccess) return tr(R.string.lab_browser_forecast)
    return tr(R.string.lab_couldn_t_open_weather)
}

fun Context.buildStarterGrid(): PanelGrid {
    var grid = PanelGrid()
    grid = grid.place(Tile(QUICK_SEARCH_KEY, page = 0, x = 0, y = 0, w = COLUMNS, h = 1)) ?: grid
    grid = grid.place(Tile(WEATHER_KEY, page = 0, x = 0, y = 1, w = 1, h = 1)) ?: grid
    val packages = listOf("com.android.camera","com.miui.gallery","com.android.chrome",
        "com.android.settings","com.android.deskclock","com.miui.weather2")
    val picked = packages.mapNotNull { pkg ->
        runCatching { packageManager.getLaunchIntentForPackage(pkg)?.component?.flattenToString() }.getOrNull()
    }.take(4)
    picked.forEachIndexed { idx, id ->
        val x = idx + 1
        if (x < COLUMNS) {
            grid = grid.place(Tile(id, page = 0, x = x, y = 1, w = 1, h = 1)) ?: grid
        }
    }
    grid = grid.place(Tile(DRAWER, page = 0, x = COLUMNS - 1, y = ROWS - 1, w = 1, h = 1)) ?: grid.add(DRAWER)
    return grid
}

class SearchIconDrawable(tint: Int = Color.WHITE) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        if (s <= 0f) return
        val ox = b.exactCenterX() - s * 0.5f
        val oy = b.exactCenterY() - s * 0.5f
        paint.strokeWidth = s * 0.105f
        canvas.drawCircle(ox + s * 0.44f, oy + s * 0.44f, s * 0.25f, paint)
        canvas.drawLine(ox + s * 0.63f, oy + s * 0.63f, ox + s * 0.84f, oy + s * 0.84f, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

class WeatherIconDrawable(private val monochrome: Boolean = false) : Drawable() {
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val cloudPath = Path()
    private var lastBoundsW = -1f
    private var lastBoundsX = -1f
    private var lastBoundsY = -1f

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        if (s <= 0f) return
        val ox = b.exactCenterX() - s * 0.5f
        val oy = b.exactCenterY() - s * 0.5f
        if (monochrome) {
            sunPaint.shader = null
            sunPaint.color = 0xddffffff.toInt()
            cloudPaint.shader = null
            cloudPaint.color = Color.WHITE
        } else if (lastBoundsW != s || lastBoundsX != ox || lastBoundsY != oy) {
            lastBoundsW = s
            lastBoundsX = ox
            lastBoundsY = oy
            sunPaint.shader = LinearGradient(
                ox + s * 0.45f, oy + s * 0.12f, ox + s * 0.85f, oy + s * 0.56f,
                intArrayOf(0xffffdf5e.toInt(), 0xffff9b26.toInt()),
                null, Shader.TileMode.CLAMP
            )
            cloudPaint.shader = LinearGradient(
                ox + s * 0.2f, oy + s * 0.4f, ox + s * 0.75f, oy + s * 0.86f,
                intArrayOf(Color.WHITE, 0xffd7e5f7.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(ox + s * 0.62f, oy + s * 0.36f, s * 0.20f, sunPaint)
        cloudPath.rewind()
        cloudPath.addCircle(ox + s * 0.35f, oy + s * 0.62f, s * 0.17f, Path.Direction.CW)
        cloudPath.addCircle(ox + s * 0.52f, oy + s * 0.56f, s * 0.21f, Path.Direction.CW)
        cloudPath.addCircle(ox + s * 0.70f, oy + s * 0.65f, s * 0.14f, Path.Direction.CW)
        cloudPath.addRoundRect(
            RectF(ox + s * 0.20f, oy + s * 0.58f, ox + s * 0.82f, oy + s * 0.79f),
            s * 0.11f, s * 0.11f, Path.Direction.CW
        )
        canvas.drawPath(cloudPath, cloudPaint)
    }

    override fun setAlpha(alpha: Int) {
        sunPaint.alpha = alpha
        cloudPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        sunPaint.colorFilter = colorFilter
        cloudPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

@Composable
fun SearchVectorIcon(color: ComposeColor, size: Dp) {
    ComposeCanvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = min(w, h)
        val stroke = Stroke(width = s * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(
            color = color,
            radius = s * 0.25f,
            center = Offset(s * 0.44f, s * 0.44f),
            style = stroke
        )
        drawLine(
            color = color,
            start = Offset(s * 0.63f, s * 0.63f),
            end = Offset(s * 0.84f, s * 0.84f),
            strokeWidth = s * 0.105f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun WeatherVectorIcon(size: Dp) {
    ComposeCanvas(Modifier.size(size)) {
        val s = min(this.size.width, this.size.height)
        val sunBrush = Brush.linearGradient(
            listOf(ComposeColor(0xFFFFDF5E), ComposeColor(0xFFFF9B26)),
            start = Offset(s * 0.45f, s * 0.12f),
            end = Offset(s * 0.85f, s * 0.56f)
        )
        drawCircle(
            brush = sunBrush,
            radius = s * 0.21f,
            center = Offset(s * 0.62f, s * 0.36f)
        )
        val cloudBrush = Brush.linearGradient(
            listOf(ComposeColor.White, ComposeColor(0xFFD7E5F7)),
            start = Offset(s * 0.2f, s * 0.4f),
            end = Offset(s * 0.75f, s * 0.86f)
        )
        drawCircle(cloudBrush, radius = s * 0.17f, center = Offset(s * 0.35f, s * 0.62f))
        drawCircle(cloudBrush, radius = s * 0.21f, center = Offset(s * 0.52f, s * 0.56f))
        drawCircle(cloudBrush, radius = s * 0.14f, center = Offset(s * 0.70f, s * 0.65f))
        drawRoundRect(
            brush = cloudBrush,
            topLeft = Offset(s * 0.20f, s * 0.58f),
            size = Size(s * 0.62f, s * 0.21f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.11f, s * 0.11f)
        )
    }
}

@Composable
fun SearchBadge() {
    val bg = remember {
        Brush.linearGradient(listOf(ComposeColor(0xFF56A8FF), ComposeColor(0xFF2875F5)))
    }
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(bg),
        contentAlignment = Alignment.Center
    ) {
        SearchVectorIcon(ComposeColor.White, 21.dp)
    }
}

@Composable
fun WeatherBadge() {
    val bg = remember {
        Brush.linearGradient(listOf(ComposeColor(0xFF47B3FF), ComposeColor(0xFF1F78F2)))
    }
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(bg),
        contentAlignment = Alignment.Center
    ) {
        WeatherVectorIcon(25.dp)
    }
}

@Composable
fun ToolBadgeIcon(key: String, size: Dp) {
    when (key) {
        CLOCK_KEY,BATTERY_KEY,PHOTO_PREFIX,DRAWER -> {
            val mark=when(key) {
                CLOCK_KEY -> Mark.WATCH
                BATTERY_KEY -> Mark.POWER
                PHOTO_PREFIX -> Mark.CALENDAR
                else -> Mark.APPS
            }
            Box(Modifier.size(size).clip(RoundedCornerShape(size*.28f))
                .background(Brush.linearGradient(listOf(ComposeColor(0xff58b6ff),ComposeColor(0xff3764f8)))),
                contentAlignment=Alignment.Center) { Symbol(mark,ComposeColor.White,size*.58f) }
        }
        QUICK_SEARCH_KEY -> {
            val bg = remember {
                Brush.linearGradient(listOf(ComposeColor(0xFF56A8FF), ComposeColor(0xFF2875F5)))
            }
            Box(
                Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(bg),
                contentAlignment = Alignment.Center
            ) {
                SearchVectorIcon(ComposeColor.White, size * 0.58f)
            }
        }
        WEATHER_KEY -> {
            val bg = remember {
                Brush.linearGradient(listOf(ComposeColor(0xFF47B3FF), ComposeColor(0xFF1F78F2)))
            }
            Box(
                Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(bg),
                contentAlignment = Alignment.Center
            ) {
                WeatherVectorIcon(size * 0.72f)
            }
        }
        ROTATION_KEY -> {
            val bg = remember {
                Brush.linearGradient(listOf(ComposeColor(0xFF7B70FF), ComposeColor(0xFF5249DC)))
            }
            Box(
                Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(bg),
                contentAlignment = Alignment.Center
            ) {
                RotationVectorIcon(ComposeColor.White, size * 0.58f)
            }
        }
    }
}
