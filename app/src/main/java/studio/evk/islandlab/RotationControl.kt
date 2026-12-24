package studio.evk.islandlab

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.min

enum class RotationMode(val code: String, private val labelText: () -> String, private val shortLabelText: () -> String, val orientation: Int) {
    SYSTEM("system", { tr(R.string.lab_follow_system) }, { tr(R.string.lab_system) }, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    PORTRAIT("portrait", { tr(R.string.lab_portrait) }, { tr(R.string.lab_portrait) }, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    LANDSCAPE("landscape", { tr(R.string.lab_landscape) }, { tr(R.string.lab_landscape) }, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE),
    REVERSE_LANDSCAPE("rev_land", { tr(R.string.lab_landscape_180) }, { tr(R.string.lab_land_180) }, ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE),
    REVERSE_PORTRAIT("rev_port", { tr(R.string.lab_portrait_180) }, { tr(R.string.lab_port_180) }, ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT);

    val label: String get() = labelText()
    val shortLabel: String get() = shortLabelText()

    companion object {
        fun fromCode(code: String): RotationMode =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

class RotationOverlay(private val context: Context, private val wm: WindowManager) {
    private var anchor: View? = null
    private var currentMode: RotationMode = RotationMode.SYSTEM

    fun apply(mode: RotationMode): Boolean {
        if (mode == RotationMode.SYSTEM) {
            clear()
            return true
        }
        val params = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            alpha = 0f
            screenOrientation = mode.orientation
            title = "Island Lab Rotation"
        }
        val existing = anchor
        return runCatching {
            if (existing == null) {
                val view = View(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    alpha = 0f
                }
                wm.addView(view, params)
                anchor = view
            } else {
                wm.updateViewLayout(existing, params)
            }
            currentMode = mode
            true
        }.getOrElse {
            clear()
            false
        }
    }

    fun clear() {
        val view = anchor
        anchor = null
        currentMode = RotationMode.SYSTEM
        if (view != null) {
            runCatching { wm.removeViewImmediate(view) }
        }
    }

    val activeMode: RotationMode get() = currentMode
}

class RotationIconDrawable(
    private val mode: RotationMode = RotationMode.SYSTEM,
    tint: Int = Color.WHITE
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val arc = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        if (s <= 0f) return
        val ox = b.exactCenterX() - s * 0.5f
        val oy = b.exactCenterY() - s * 0.5f
        paint.strokeWidth = s * 0.088f
        arc.set(ox + s * 0.14f, oy + s * 0.14f, ox + s * 0.86f, oy + s * 0.86f)
        canvas.drawArc(arc, -42f, 225f, false, paint)
        val tipX = ox + s * 0.78f
        val tipY = oy + s * 0.25f
        canvas.drawLine(tipX, tipY, tipX - s * 0.14f, tipY - s * 0.02f, paint)
        canvas.drawLine(tipX, tipY, tipX + s * 0.01f, tipY + s * 0.14f, paint)
        val landscape = mode == RotationMode.LANDSCAPE || mode == RotationMode.REVERSE_LANDSCAPE
        if (landscape) {
            rect.set(ox + s * 0.29f, oy + s * 0.37f, ox + s * 0.71f, oy + s * 0.65f)
        } else {
            rect.set(ox + s * 0.37f, oy + s * 0.29f, ox + s * 0.63f, oy + s * 0.71f)
        }
        canvas.drawRoundRect(rect, s * 0.06f, s * 0.06f, paint)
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

@Composable
fun RotationVectorIcon(color: ComposeColor, size: Dp, mode: RotationMode = RotationMode.SYSTEM) {
    ComposeCanvas(Modifier.size(size)) {
        val s = min(this.size.width, this.size.height)
        val sw = s * 0.09f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = color,
            startAngle = -42f,
            sweepAngle = 225f,
            useCenter = false,
            topLeft = Offset(s * 0.14f, s * 0.14f),
            size = Size(s * 0.72f, s * 0.72f),
            style = stroke
        )
        drawLine(color, Offset(s * 0.78f, s * 0.25f), Offset(s * 0.64f, s * 0.23f), sw, StrokeCap.Round)
        drawLine(color, Offset(s * 0.78f, s * 0.25f), Offset(s * 0.79f, s * 0.39f), sw, StrokeCap.Round)
        val landscape = mode == RotationMode.LANDSCAPE || mode == RotationMode.REVERSE_LANDSCAPE
        val left = if (landscape) s * 0.29f else s * 0.37f
        val top = if (landscape) s * 0.37f else s * 0.29f
        val w = if (landscape) s * 0.42f else s * 0.26f
        val h = if (landscape) s * 0.28f else s * 0.42f
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(s * 0.06f, s * 0.06f),
            style = stroke
        )
    }
}
