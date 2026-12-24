package studio.evk.islandlab.windowui

import studio.evk.islandlab.tr
import studio.evk.islandlab.R

import android.graphics.Rect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

@Composable
fun WindowDiagram(
    displayWidth: Int,
    displayHeight: Int,
    bounds: Rect?,
    dark: Boolean
) {
    val hasValidDisplay = displayWidth > 0 && displayHeight > 0
    val safeDisplayW = if (hasValidDisplay) displayWidth.toFloat() else 1080f
    val safeDisplayH = if (hasValidDisplay) displayHeight.toFloat() else 2400f
    val rawAspect = (safeDisplayW / safeDisplayH).coerceIn(0.35f, 3.0f)
    val isLandscape = rawAspect > 1.1f

    val rawLeft = if (bounds != null) min(bounds.left.toLong(), bounds.right.toLong()) else 0L
    val rawRight = if (bounds != null) max(bounds.left.toLong(), bounds.right.toLong()) else 0L
    val rawTop = if (bounds != null) min(bounds.top.toLong(), bounds.bottom.toLong()) else 0L
    val rawBottom = if (bounds != null) max(bounds.top.toLong(), bounds.bottom.toLong()) else 0L
    val rawWindowW = rawRight - rawLeft
    val rawWindowH = rawBottom - rawTop
    val hasPositiveBounds = bounds != null && rawWindowW > 0L && rawWindowH > 0L
    val hasDrawableBounds = hasPositiveBounds && hasValidDisplay

    val targetLeft = when {
        hasDrawableBounds -> (rawLeft.toFloat() / safeDisplayW).coerceIn(0f, 1f)
        isLandscape -> 0.22f
        else -> 0.15f
    }
    val targetTop = when {
        hasDrawableBounds -> (rawTop.toFloat() / safeDisplayH).coerceIn(0f, 1f)
        isLandscape -> 0.16f
        else -> 0.22f
    }
    val targetRight = when {
        hasDrawableBounds -> (rawRight.toFloat() / safeDisplayW).coerceIn(0f, 1f)
        isLandscape -> 0.78f
        else -> 0.85f
    }
    val targetBottom = when {
        hasDrawableBounds -> (rawBottom.toFloat() / safeDisplayH).coerceIn(0f, 1f)
        isLandscape -> 0.84f
        else -> 0.78f
    }

    val rectSpring = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMediumLow
    )
    val animAspect by animateFloatAsState(
        targetValue = rawAspect,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
    )
    val animLeft by animateFloatAsState(
        targetValue = targetLeft,
        animationSpec = rectSpring
    )
    val animTop by animateFloatAsState(
        targetValue = targetTop,
        animationSpec = rectSpring
    )
    val animRight by animateFloatAsState(
        targetValue = targetRight,
        animationSpec = rectSpring
    )
    val animBottom by animateFloatAsState(
        targetValue = targetBottom,
        animationSpec = rectSpring
    )
    val animCustom by animateFloatAsState(
        targetValue = if (hasDrawableBounds) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
    )

    val accentBlue = Color(0xFF3482FF)
    val bgTop = if (dark) Color(0xFF1B1F27) else Color(0xFFF3F6FB)
    val bgBottom = if (dark) Color(0xFF14171D) else Color(0xFFE9EFF8)
    val tonePlane = if (dark) Color(0xFF232936) else Color(0xFFDDE7F6)
    val containerBorder = if (dark) Color(0x1FFFFFFF) else Color(0x14102448)
    val primaryText = if (dark) Color(0xFFE8ECF4) else Color(0xFF1F242E)
    val secondaryText = if (dark) Color(0xFF9AA3B5) else Color(0xFF667085)

    val bezelFill = if (dark) Color(0xFF2A303B) else Color(0xFFFFFFFF)
    val bezelStroke = if (dark) Color(0xFF434C5C) else Color(0xFFC8D2E2)
    val deviceShadow = if (dark) Color(0x40000000) else Color(0x1416284A)
    val screenTopColor = if (dark) Color(0xFF181D26) else Color(0xFFF5F8FD)
    val screenBottomColor = if (dark) Color(0xFF11151C) else Color(0xFFE8EEF7)
    val cameraOuter = if (dark) Color(0xFF0A0C10) else Color(0xFF27303F)
    val cameraInner = if (dark) Color(0xFF26334A) else Color(0xFF536B94)
    val statusMark = if (dark) Color(0x47FFFFFF) else Color(0x3D1F2A40)
    val homePill = if (dark) Color(0x66FFFFFF) else Color(0x4D1F2A40)

    val windowLabel = when {
        hasPositiveBounds -> tr(R.string.lab_window_px, rawWindowW, rawWindowH)
        bounds == null -> tr(R.string.lab_system_size)
        else -> tr(R.string.lab_bounds_not_set)
    }
    val displayLabel = if (hasValidDisplay) {
        tr(R.string.lab_px, displayWidth, displayHeight)
    } else {
        tr(R.string.lab_screen_not_set)
    }
    val spokenDescription = buildString {
        append(tr(R.string.lab_window_preview))
        when {
            hasPositiveBounds -> append(tr(R.string.lab_window_by_pixels, rawWindowW, rawWindowH))
            bounds == null -> append(tr(R.string.lab_system_size_378))
            else -> append(tr(R.string.lab_bounds_not_set_379))
        }
        append(", ")
        if (hasValidDisplay) {
            append(tr(R.string.lab_screen_by_pixels, displayWidth, displayHeight))
        } else {
            append(tr(R.string.lab_screen_size_not_set))
        }
    }

    val invalidIndicator = if (dark) Color(0xFF7D879A) else Color(0xFF98A2B3)
    val dotFillColor = when {
        hasPositiveBounds -> accentBlue
        bounds == null -> accentBlue.copy(alpha = 0.22f)
        else -> invalidIndicator.copy(alpha = 0.35f)
    }
    val dotStrokeColor = when {
        hasPositiveBounds -> accentBlue
        bounds == null -> accentBlue.copy(alpha = 0.8f)
        else -> invalidIndicator
    }

    val screenPath = remember { Path() }
    val containerShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(184.dp)
            .heightIn(max = 195.dp)
            .clip(containerShape)
            .background(Brush.linearGradient(colors = listOf(bgTop, bgBottom)))
            .border(width = 1.dp, color = containerBorder, shape = containerShape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clearAndSetSemantics { contentDescription = spokenDescription },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val canvasW = size.width
            val canvasH = size.height
            if (canvasW <= 2f || canvasH <= 2f) return@Canvas

            val backdropRadius = min(canvasW, canvasH) * 0.72f
            drawCircle(
                color = tonePlane.copy(alpha = if (dark) 0.45f else 0.55f),
                radius = backdropRadius,
                center = Offset(canvasW * 0.22f, canvasH * 0.12f)
            )
            drawCircle(
                color = accentBlue.copy(alpha = if (dark) 0.09f else 0.07f),
                radius = backdropRadius * 0.78f,
                center = Offset(canvasW * 0.84f, canvasH * 0.90f)
            )

            val outerPadX = 10.dp.toPx()
            val outerPadY = 6.dp.toPx()
            val availW = (canvasW - outerPadX * 2f).coerceAtLeast(1f)
            val availH = (canvasH - outerPadY * 2f).coerceAtLeast(1f)
            val safeAspect = animAspect.coerceIn(0.35f, 3.0f)

            val deviceW: Float
            val deviceH: Float
            if (availW / availH > safeAspect) {
                deviceH = availH
                deviceW = deviceH * safeAspect
            } else {
                deviceW = availW
                deviceH = deviceW / safeAspect
            }

            val deviceLeft = (canvasW - deviceW) * 0.5f
            val deviceTop = (canvasH - deviceH) * 0.5f
            val minDeviceDim = min(deviceW, deviceH)
            val outerCorner = (minDeviceDim * 0.16f).coerceIn(7.dp.toPx(), 15.dp.toPx())
            val shadowOffset = 2.dp.toPx()

            drawRoundRect(
                color = deviceShadow,
                topLeft = Offset(deviceLeft - 1.dp.toPx(), deviceTop + shadowOffset),
                size = Size(deviceW + 2.dp.toPx(), deviceH + 1.dp.toPx()),
                cornerRadius = CornerRadius(outerCorner + 1.dp.toPx(), outerCorner + 1.dp.toPx())
            )

            drawRoundRect(
                color = bezelFill,
                topLeft = Offset(deviceLeft, deviceTop),
                size = Size(deviceW, deviceH),
                cornerRadius = CornerRadius(outerCorner, outerCorner)
            )

            val screenInset = (minDeviceDim * 0.045f).coerceIn(2.dp.toPx(), 3.5.dp.toPx())
            val screenLeft = deviceLeft + screenInset
            val screenTop = deviceTop + screenInset
            val screenW = (deviceW - screenInset * 2f).coerceAtLeast(1f)
            val screenH = (deviceH - screenInset * 2f).coerceAtLeast(1f)
            val screenRight = screenLeft + screenW
            val screenBottom = screenTop + screenH
            val screenCorner = (outerCorner - screenInset * 0.7f).coerceAtLeast(4.dp.toPx())

            screenPath.reset()
            screenPath.addRoundRect(
                RoundRect(
                    left = screenLeft,
                    top = screenTop,
                    right = screenRight,
                    bottom = screenBottom,
                    cornerRadius = CornerRadius(screenCorner, screenCorner)
                )
            )

            clipPath(screenPath) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(screenTopColor, screenBottomColor),
                        startY = screenTop,
                        endY = screenBottom
                    ),
                    topLeft = Offset(screenLeft, screenTop),
                    size = Size(screenW, screenH)
                )

                val cameraRadius = (min(screenW, screenH) * 0.036f)
                    .coerceIn(1.8.dp.toPx(), 3.2.dp.toPx())
                val statusTopY = screenTop + (cameraRadius + 3.dp.toPx())
                if (safeAspect > 1.1f) {
                    val camX = screenLeft + cameraRadius + 4.dp.toPx()
                    val camY = screenTop + screenH * 0.5f
                    drawCircle(color = cameraOuter, radius = cameraRadius, center = Offset(camX, camY))
                    drawCircle(
                        color = cameraInner,
                        radius = cameraRadius * 0.42f,
                        center = Offset(camX - cameraRadius * 0.16f, camY - cameraRadius * 0.16f)
                    )
                    if (screenW >= 54.dp.toPx()) {
                        val barY = screenTop + 4.5.dp.toPx()
                        val barH = 1.6.dp.toPx()
                        drawRoundRect(
                            color = statusMark,
                            topLeft = Offset(screenLeft + 10.dp.toPx(), barY),
                            size = Size(10.dp.toPx(), barH),
                            cornerRadius = CornerRadius(barH, barH)
                        )
                        drawRoundRect(
                            color = statusMark,
                            topLeft = Offset(screenRight - 19.dp.toPx(), barY),
                            size = Size(9.dp.toPx(), barH),
                            cornerRadius = CornerRadius(barH, barH)
                        )
                    }
                } else {
                    val camX = screenLeft + screenW * 0.5f
                    val camY = statusTopY
                    drawCircle(color = cameraOuter, radius = cameraRadius, center = Offset(camX, camY))
                    drawCircle(
                        color = cameraInner,
                        radius = cameraRadius * 0.42f,
                        center = Offset(camX - cameraRadius * 0.16f, camY - cameraRadius * 0.16f)
                    )
                    if (screenW >= 42.dp.toPx()) {
                        val barH = 1.6.dp.toPx()
                        val barY = camY - barH * 0.5f
                        val barW = (screenW * 0.13f).coerceIn(5.dp.toPx(), 10.dp.toPx())
                        drawRoundRect(
                            color = statusMark,
                            topLeft = Offset(screenLeft + 7.dp.toPx(), barY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barH, barH)
                        )
                        drawRoundRect(
                            color = statusMark,
                            topLeft = Offset(screenRight - 7.dp.toPx() - barW, barY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barH, barH)
                        )
                    }
                }

                if (screenW >= 24.dp.toPx() && screenH >= 24.dp.toPx()) {
                    val homeW = (screenW * 0.34f).coerceIn(12.dp.toPx(), 36.dp.toPx())
                    val homeH = 1.8.dp.toPx()
                    drawRoundRect(
                        color = homePill,
                        topLeft = Offset(
                            screenLeft + (screenW - homeW) * 0.5f,
                            screenBottom - 4.dp.toPx() - homeH
                        ),
                        size = Size(homeW, homeH),
                        cornerRadius = CornerRadius(homeH, homeH)
                    )
                }

                val winAreaInset = 1.5.dp.toPx()
                val innerLeft = screenLeft + winAreaInset
                val innerTop = screenTop + winAreaInset
                val innerW = (screenW - winAreaInset * 2f).coerceAtLeast(1f)
                val innerH = (screenH - winAreaInset * 2f).coerceAtLeast(1f)
                val minWinW = 14.dp.toPx().coerceAtMost(innerW)
                val minWinH = 14.dp.toPx().coerceAtMost(innerH)

                val mappedLeft = innerLeft + innerW * animLeft.coerceIn(0f, 1f)
                val mappedTop = innerTop + innerH * animTop.coerceIn(0f, 1f)
                val mappedRight = innerLeft + innerW * animRight.coerceIn(0f, 1f)
                val mappedBottom = innerTop + innerH * animBottom.coerceIn(0f, 1f)

                val winW = (mappedRight - mappedLeft).coerceIn(minWinW, innerW)
                val winH = (mappedBottom - mappedTop).coerceIn(minWinH, innerH)
                val winLeft = mappedLeft.coerceIn(innerLeft, innerLeft + innerW - winW)
                val winTop = mappedTop.coerceIn(innerTop, innerTop + innerH - winH)
                val winCorner = (min(winW, winH) * 0.16f).coerceIn(3.5.dp.toPx(), 9.dp.toPx())

                val fillTopAlpha = if (dark) {
                    lerpDiagramFloat(0.18f, 0.34f, animCustom)
                } else {
                    lerpDiagramFloat(0.13f, 0.27f, animCustom)
                }
                val fillBottomAlpha = if (dark) {
                    lerpDiagramFloat(0.10f, 0.20f, animCustom)
                } else {
                    lerpDiagramFloat(0.08f, 0.17f, animCustom)
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accentBlue.copy(alpha = fillTopAlpha),
                            accentBlue.copy(alpha = fillBottomAlpha)
                        ),
                        startY = winTop,
                        endY = winTop + winH
                    ),
                    topLeft = Offset(winLeft, winTop),
                    size = Size(winW, winH),
                    cornerRadius = CornerRadius(winCorner, winCorner)
                )

                val strokeW = lerpDiagramFloat(1.25.dp.toPx(), 1.6.dp.toPx(), animCustom)
                val dashEffect = if (animCustom < 0.5f) {
                    PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)
                } else {
                    null
                }
                drawRoundRect(
                    color = accentBlue.copy(alpha = lerpDiagramFloat(0.68f, 0.96f, animCustom)),
                    topLeft = Offset(winLeft + strokeW * 0.5f, winTop + strokeW * 0.5f),
                    size = Size(
                        (winW - strokeW).coerceAtLeast(1f),
                        (winH - strokeW).coerceAtLeast(1f)
                    ),
                    cornerRadius = CornerRadius(winCorner, winCorner),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, pathEffect = dashEffect)
                )

                val handleW = (winW * 0.34f).coerceIn(8.dp.toPx(), 24.dp.toPx())
                    .coerceAtMost((winW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                val handleH = (min(winW, winH) * 0.08f).coerceIn(1.8.dp.toPx(), 2.6.dp.toPx())
                val handleTopOffset = (winH * 0.12f).coerceIn(3.dp.toPx(), 5.5.dp.toPx())
                if (winH >= 11.dp.toPx() && winW >= 10.dp.toPx()) {
                    val handleColor = lerp(
                        start = accentBlue,
                        stop = Color.White,
                        fraction = if (dark) 0.52f else 0.16f
                    ).copy(alpha = lerpDiagramFloat(0.65f, 0.92f, animCustom))
                    drawRoundRect(
                        color = handleColor,
                        topLeft = Offset(
                            winLeft + (winW - handleW) * 0.5f,
                            winTop + handleTopOffset
                        ),
                        size = Size(handleW, handleH),
                        cornerRadius = CornerRadius(handleH, handleH)
                    )
                }

                if (winW >= 24.dp.toPx() && winH >= 24.dp.toPx() && animCustom > 0.2f) {
                    val arcSize = (min(winW, winH) * 0.24f).coerceIn(6.dp.toPx(), 10.dp.toPx())
                    val arcInset = 2.5.dp.toPx()
                    drawArc(
                        color = accentBlue.copy(alpha = 0.72f * animCustom),
                        startAngle = 0f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(
                            winLeft + winW - arcSize - arcInset,
                            winTop + winH - arcSize - arcInset
                        ),
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            val bezelStrokeW = 1.1.dp.toPx()
            drawRoundRect(
                color = bezelStroke,
                topLeft = Offset(deviceLeft, deviceTop),
                size = Size(deviceW, deviceH),
                cornerRadius = CornerRadius(outerCorner, outerCorner),
                style = Stroke(width = bezelStrokeW)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotFillColor)
                    .border(width = 1.dp, color = dotStrokeColor, shape = CircleShape)
            )
            BasicText(
                text = windowLabel,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = primaryText,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            BasicText(
                text = displayLabel,
                style = TextStyle(
                    color = secondaryText,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun lerpDiagramFloat(start: Float, stop: Float, fraction: Float): Float {
    return start + (stop - start) * fraction
}
