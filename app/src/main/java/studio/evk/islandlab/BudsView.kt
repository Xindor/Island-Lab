package studio.evk.islandlab

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class BudsView(context: Context) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokeBrush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arc = RectF()
    private val earCup = RectF()
    private val bandRect = RectF()
    private var phase = 0f
    private var level: Int? = null
    private var fill = 0f
    private var meter: ValueAnimator? = null
    private var shape: HeadsetShape = HeadsetShape.STEM
    private var colorStyle: HeadsetColor = HeadsetColor.WHITE
    private var percentText = ""

    private data class Palette(
        val body: RadialGradient,
        val shaft: LinearGradient,
        val cupOuter: RadialGradient,
        val cupCushion: LinearGradient,
        val headband: LinearGradient,
        val tipColor: Int,
        val rimColor: Int,
        val sensorColor: Int,
        val highlightColor: Int,
        val seamColor: Int
    )

    private fun buildPalette(style: HeadsetColor): Palette = when (style) {
        HeadsetColor.WHITE -> Palette(
            body = RadialGradient(
                -1.8f, -3.7f, 9.2f,
                intArrayOf(Color.WHITE, 0xFFEDF2FA.toInt(), 0xFFB0BCCF.toInt(), 0xFF535D6B.toInt()),
                floatArrayOf(0f, 0.42f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            ),
            shaft = LinearGradient(
                -2.1f, 0f, 2.1f, 0f,
                intArrayOf(0xFF6B7584.toInt(), 0xFFD0D9E8.toInt(), Color.WHITE, 0xFF939DAC.toInt()),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            ),
            cupOuter = RadialGradient(
                -1.6f, -2.5f, 7.6f,
                intArrayOf(Color.WHITE, 0xFFE6ECF6.toInt(), 0xFFADB8C9.toInt(), 0xFF566070.toInt()),
                floatArrayOf(0f, 0.44f, 0.80f, 1f),
                Shader.TileMode.CLAMP
            ),
            cupCushion = LinearGradient(
                0f, -6f, 0f, 6f,
                intArrayOf(0xFF525A66.toInt(), 0xFF282D35.toInt(), 0xFF424A56.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            ),
            headband = LinearGradient(
                -9f, -10f, 9f, 2f,
                intArrayOf(0xFF7D8796.toInt(), 0xFFEAF0F8.toInt(), Color.WHITE, 0xFF8C97A7.toInt()),
                floatArrayOf(0f, 0.32f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            ),
            tipColor = 0xFF8E97A6.toInt(),
            rimColor = 0x55FFFFFF,
            sensorColor = 0xFF151B24.toInt(),
            highlightColor = 0xE6FFFFFF.toInt(),
            seamColor = 0x403E4A5C
        )
        HeadsetColor.BLACK -> Palette(
            body = RadialGradient(
                -2.0f, -3.9f, 9.4f,
                intArrayOf(0xFF737C8B.toInt(), 0xFF393F4A.toInt(), 0xFF1A1E25.toInt(), 0xFF0A0C10.toInt()),
                floatArrayOf(0f, 0.36f, 0.74f, 1f),
                Shader.TileMode.CLAMP
            ),
            shaft = LinearGradient(
                -2.1f, 0f, 2.1f, 0f,
                intArrayOf(0xFF12151B.toInt(), 0xFF4A515E.toInt(), 0xFF747D8C.toInt(), 0xFF20242C.toInt()),
                floatArrayOf(0f, 0.32f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            ),
            cupOuter = RadialGradient(
                -1.8f, -2.6f, 7.6f,
                intArrayOf(0xFF6B7382.toInt(), 0xFF343943.toInt(), 0xFF181B21.toInt(), 0xFF0B0D11.toInt()),
                floatArrayOf(0f, 0.38f, 0.76f, 1f),
                Shader.TileMode.CLAMP
            ),
            cupCushion = LinearGradient(
                0f, -6f, 0f, 6f,
                intArrayOf(0xFF2C313A.toInt(), 0xFF0D0F13.toInt(), 0xFF20242B.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            ),
            headband = LinearGradient(
                -9f, -10f, 9f, 2f,
                intArrayOf(0xFF1E2229.toInt(), 0xFF565E6C.toInt(), 0xFF788294.toInt(), 0xFF1F242B.toInt()),
                floatArrayOf(0f, 0.34f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            ),
            tipColor = 0xFF565F6D.toInt(),
            rimColor = 0x4594A2B8,
            sensorColor = 0xFF050608.toInt(),
            highlightColor = 0x80DDE8F8.toInt(),
            seamColor = 0x60697383
        )
        HeadsetColor.PINK -> Palette(
            body = RadialGradient(
                -1.8f, -3.7f, 9.2f,
                intArrayOf(0xFFFFF0F5.toInt(), 0xFFFAC0D4.toInt(), 0xFFD97B9F.toInt(), 0xFF74304B.toInt()),
                floatArrayOf(0f, 0.42f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            ),
            shaft = LinearGradient(
                -2.1f, 0f, 2.1f, 0f,
                intArrayOf(0xFF9F4E6E.toInt(), 0xFFF6C2D5.toInt(), 0xFFFFEEF4.toInt(), 0xFFC56C8E.toInt()),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            ),
            cupOuter = RadialGradient(
                -1.6f, -2.5f, 7.6f,
                intArrayOf(0xFFFFEFF5.toInt(), 0xFFF8BDD2.toInt(), 0xFFD37497.toInt(), 0xFF6E2D47.toInt()),
                floatArrayOf(0f, 0.42f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            ),
            cupCushion = LinearGradient(
                0f, -6f, 0f, 6f,
                intArrayOf(0xFF7A3A54.toInt(), 0xFF3E1928.toInt(), 0xFF632B42.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            ),
            headband = LinearGradient(
                -9f, -10f, 9f, 2f,
                intArrayOf(0xFFA85475.toInt(), 0xFFF7C4D7.toInt(), 0xFFFFF0F6.toInt(), 0xFFBE6487.toInt()),
                floatArrayOf(0f, 0.34f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            ),
            tipColor = 0xFFD994AE.toInt(),
            rimColor = 0x60FFE2EC,
            sensorColor = 0xFF2B101C.toInt(),
            highlightColor = 0xE6FFF5F9.toInt(),
            seamColor = 0x558F4260
        )
    }

    private val palettes = HeadsetColor.entries.associateWith { buildPalette(it) }
    private val activePalette get() = palettes[colorStyle] ?: palettes.getValue(HeadsetColor.WHITE)

    private val light = LinearGradient(-8f, 6f, 7f, -7f, 0xFF00C785.toInt(), 0xFF91FF82.toInt(), Shader.TileMode.CLAMP)
    private val low = LinearGradient(-8f, 6f, 7f, -7f, 0xFFFF4934.toInt(), 0xFFFFA451.toInt(), Shader.TileMode.CLAMP)
    private val halo = RadialGradient(0f, 0f, 14f, 0x4223F997, 0x0000C785, Shader.TileMode.CLAMP)
    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val rotationAnim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3200
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    fun setStyle(nextShape: HeadsetShape, nextColor: HeadsetColor) {
        if (shape == nextShape && colorStyle == nextColor) return
        shape = nextShape
        colorStyle = nextColor
        invalidate()
    }

    fun setLevel(percent: Int?) {
        val next = percent?.takeIf { it in 0..100 }
        if (next == level) return
        level = next
        percentText = next?.toString().orEmpty()
        digits.textSize = if (next == 100) 6.4f else 8.2f
        meter?.cancel()
        meter = ValueAnimator.ofFloat(fill, (next ?: 0) / 100f).apply {
            duration = 420
            addUpdateListener { fill = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!rotationAnim.isRunning) rotationAnim.start()
    }

    override fun onDetachedFromWindow() {
        rotationAnim.cancel()
        meter?.cancel()
        super.onDetachedFromWindow()
    }

    private fun drawStemBud(canvas: Canvas, pal: Palette, side: Int, turn: Float, depth: Float) {
        canvas.withTranslation(side * 7.2f * turn, -2f + depth * 1.25f) {
            val scale = 1f + depth * 0.15f
            scale(side * scale, scale)
            rotate(12f * turn)
            brush.style = Paint.Style.FILL
            brush.shader = pal.shaft
            drawRoundRect(-1.9f, -1f, 1.9f, 10.9f, 1.9f, 1.9f, brush)
            brush.shader = null
            brush.color = pal.tipColor
            drawOval(-1.45f, 9.65f, 1.45f, 10.9f, brush)
            brush.shader = pal.body
            drawOval(-5.3f, -6f, 5.1f, 4.2f, brush)
            brush.shader = null
            strokeBrush.strokeWidth = 0.45f
            strokeBrush.color = pal.rimColor
            drawOval(-5.1f, -5.8f, 4.9f, 4.0f, strokeBrush)
            brush.color = pal.sensorColor
            val center = turn * 2.75f
            val width = 1.55f - abs(turn) * 0.62f
            drawOval(center - width, -3.9f, center + width, 0.3f, brush)
            drawCircle(-1.65f * turn, 1.65f, 0.63f, brush)
            brush.color = pal.highlightColor
            drawOval(-3.7f, -4.3f, -1.9f, -3.25f, brush)
        }
    }

    private fun drawCompactBud(canvas: Canvas, pal: Palette, side: Int, turn: Float, depth: Float) {
        canvas.withTranslation(side * 6.8f * turn, 0.3f + depth * 1.25f) {
            val scale = 1.02f + depth * 0.16f
            scale(side * scale, scale)
            rotate(-16f + 10f * turn)
            brush.style = Paint.Style.FILL
            brush.shader = pal.body
            drawOval(-6.0f, -4.7f, 6.0f, 4.7f, brush)
            brush.shader = null
            strokeBrush.strokeWidth = 0.7f
            strokeBrush.color = pal.seamColor
            arc.set(-4.3f, -3.3f, 4.3f, 3.3f)
            drawArc(arc, -150f, 120f, false, strokeBrush)
            strokeBrush.strokeWidth = 0.45f
            strokeBrush.color = pal.rimColor
            drawOval(-5.7f, -4.4f, 5.7f, 4.4f, strokeBrush)
            brush.color = pal.sensorColor
            val portX = turn * 2.5f
            val portW = 1.6f - abs(turn) * 0.55f
            drawOval(portX - portW, -1.6f, portX + portW, 1.9f, brush)
            brush.color = pal.tipColor
            drawCircle(-2.2f, -1.0f, 1.15f, brush)
            brush.color = pal.highlightColor
            drawOval(-3.9f, -3.3f, -1.5f, -2.2f, brush)
            drawCircle(1.8f, -2.5f, 0.55f, brush)
        }
    }

    private fun drawFullHeadphones(canvas: Canvas, pal: Palette, turn: Float, depth: Float) {
        val foreshorten = (0.62f + 0.38f * abs(turn)).coerceIn(0.62f, 1f)
        val tilt = turn * 11f
        val cupSpread = 8.4f * foreshorten
        canvas.withTranslation(0f, 0.8f) {
            rotate(tilt * 0.45f)
            strokeBrush.shader = pal.headband
            strokeBrush.strokeWidth = 2.65f
            bandRect.set(-cupSpread, -10.8f, cupSpread, 7.6f)
            drawArc(bandRect, 180f, 180f, false, strokeBrush)
            strokeBrush.shader = null
            strokeBrush.strokeWidth = 1.45f
            strokeBrush.color = pal.sensorColor
            bandRect.set(-cupSpread * 0.72f, -9.2f, cupSpread * 0.72f, 5.2f)
            drawArc(bandRect, 212f, 116f, false, strokeBrush)
            strokeBrush.strokeWidth = 0.65f
            strokeBrush.color = pal.highlightColor
            bandRect.set(-cupSpread + 0.4f, -11.3f, cupSpread - 0.4f, 6.8f)
            drawArc(bandRect, 222f, 96f, false, strokeBrush)

            strokeBrush.shader = pal.shaft
            strokeBrush.strokeWidth = 1.4f
            drawLine(-cupSpread, -1.6f, -cupSpread + 0.3f, 2.2f, strokeBrush)
            drawLine(cupSpread, -1.6f, cupSpread - 0.3f, 2.2f, strokeBrush)
            strokeBrush.shader = null

            val drawCup = { side: Int, cupDepth: Float ->
                canvas.withTranslation(side * cupSpread, 4.1f + cupDepth * 0.65f) {
                    val scale = 0.96f + cupDepth * 0.08f
                    scale(scale, scale)
                    rotate(side * -9f)
                    brush.style = Paint.Style.FILL
                    brush.shader = pal.cupCushion
                    earCup.set(-side * 1.1f - 2.6f, -5.0f, -side * 1.1f + 2.6f, 5.0f)
                    drawRoundRect(earCup, 2.5f, 2.5f, brush)
                    brush.shader = pal.cupOuter
                    earCup.set(-3.1f, -4.6f, 3.1f, 4.6f)
                    drawRoundRect(earCup, 2.9f, 2.9f, brush)
                    brush.shader = null
                    strokeBrush.strokeWidth = 0.48f
                    strokeBrush.color = pal.rimColor
                    drawRoundRect(earCup, 2.9f, 2.9f, strokeBrush)
                    brush.color = pal.highlightColor
                    drawOval(-1.8f, -3.2f, 0.4f, -1.6f, brush)
                }
            }
            if (depth >= 0f) {
                drawCup(-1, -0.5f)
                drawCup(1, 0.5f)
            } else {
                drawCup(1, -0.5f)
                drawCup(-1, 0.5f)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val factor = height / 32f
        if (factor <= 0f) return
        val pal = activePalette
        canvas.withScale(factor, factor, 0f, 0f) {
            translate(19f, 16f)
            val angle = phase * 2f * PI
            val turn = cos(angle).toFloat()
            val depth = sin(angle).toFloat()
            val far = if (depth > 0) -1 else 1
            when (shape) {
                HeadsetShape.STEM -> {
                    drawStemBud(this, pal, far, turn, -abs(depth))
                    drawStemBud(this, pal, -far, turn, abs(depth))
                }
                HeadsetShape.BUD -> {
                    drawCompactBud(this, pal, far, turn, -abs(depth))
                    drawCompactBud(this, pal, -far, turn, abs(depth))
                }
                HeadsetShape.FULL -> drawFullHeadphones(this, pal, turn, depth)
            }
            translate(this@BudsView.width / factor - 37f, 0f)
            if ((level ?: 100) > 15) {
                brush.shader = halo
                drawCircle(0f, 0f, 14f, brush)
                brush.shader = null
            }
            brush.style = Paint.Style.STROKE
            brush.strokeCap = Paint.Cap.ROUND
            brush.strokeWidth = 2.25f
            brush.color = 0xFF303236.toInt()
            drawCircle(0f, 0f, 8.2f, brush)
            brush.shader = if ((level ?: 100) <= 15) low else light
            arc.set(-8.2f, -8.2f, 8.2f, 8.2f)
            if (level != null) {
                drawArc(arc, -90f, 360f * fill, false, brush)
                drawText(percentText, 0f, -(digits.ascent() + digits.descent()) * 0.5f, digits)
            } else {
                drawArc(arc, phase * 720f, 82f + turn * 25f, false, brush)
                brush.strokeWidth = 1.6f
                drawLine(-3f, 0f, -0.8f, 2.2f, brush)
                drawLine(-0.8f, 2.2f, 3.4f, -2.3f, brush)
            }
            brush.shader = null
        }
    }
}
