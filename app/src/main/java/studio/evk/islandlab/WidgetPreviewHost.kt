package studio.evk.islandlab

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

fun widgetSizeOptions(spanW: Int, spanH: Int): Bundle {
    val minW = (spanW * 64).coerceAtLeast(48)
    val maxW = (spanW * 80).coerceAtLeast(minW)
    val minH = (spanH * 72).coerceAtLeast(48)
    val maxH = (spanH * 94).coerceAtLeast(minH)
    return Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, maxW)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minH)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, maxH)
    }
}

class WidgetHostHub(private val appContext: Context) {
    val host: AppWidgetHost = AppWidgetHost(appContext, HOST_ID)
    private val leases = mutableSetOf<String>()
    private var listening = false

    val isListening: Boolean get() = listening

    @Synchronized
    fun acquire(owner: String): Boolean {
        leases.add(owner)
        if (!listening) {
            listening = runCatching { host.startListening() }.isSuccess
        }
        return listening
    }

    @Synchronized
    fun release(owner: String) {
        leases.remove(owner)
        if (leases.isEmpty() && listening) {
            runCatching { host.stopListening() }
            listening = false
        }
    }

    fun deleteId(id: Int) {
        if (id > 0) runCatching { host.deleteAppWidgetId(id) }
    }

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun createView(context: Context, id: Int, info: AppWidgetProviderInfo) =
        host.createView(context, id, info)
}

@Composable
fun WidgetLivePreview(
    id: Int,
    info: AppWidgetProviderInfo,
    spanW: Int,
    spanH: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val model = app
    val density = LocalDensity.current.density
    val colors = MiuixTheme.colorScheme
    val systemDark = isSystemInDarkTheme()
    val revision = model.widgetRevision
    var failed by remember(id, revision) { mutableStateOf(false) }
    var hostReady by remember(id) { mutableStateOf(true) }
    var darkStage by remember(id) { mutableStateOf(systemDark) }

    DisposableEffect(id) {
        val leaseKey = "preview:$id"
        hostReady = model.widgetHost.acquire(leaseKey)
        onDispose {
            model.widgetHost.release(leaseKey)
            model.overlay?.refreshWidget(id)
        }
    }

    val stageBg = if (darkStage) Color(0xFF1A1D24) else Color(0xFFEEF2F7)
    val stageBorder = if (darkStage) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val fallbackInk = if (darkStage) Color(0xFFE5E7EB) else Color(0xFF1E2430)
    val fallbackSub = if (darkStage) Color(0xFFA6B0C0) else Color(0xFF525D6E)

    val reconfigurable = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
    val infoBg = if (systemDark) Color(0xFF2B2F37).copy(alpha = 0.65f) else Color(0xFFE7EFFA)
    val infoBorder = if (systemDark) Color.White.copy(alpha = 0.10f) else Color(0xFF009AFF).copy(alpha = 0.18f)
    val ratio = ((spanW * 72f) / (spanH * 86f).coerceAtLeast(1f)).coerceIn(0.65f, 3.6f)

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                tr(R.string.lab_live_preview),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface.copy(alpha = 0.85f)
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (systemDark) Color(0xFF2B2F37) else Color(0xFFE4EAF2))
                    .border(
                        0.75.dp,
                        if (systemDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                        CircleShape
                    )
                    .clickable { darkStage = !darkStage }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (darkStage) tr(R.string.ui_preview_bg_dark) else tr(R.string.ui_preview_bg_light),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface.copy(alpha = 0.88f)
                )
            }
        }

        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = 104.dp, max = 272.dp)
                .aspectRatio(ratio, matchHeightConstraintsFirst = false)
                .clip(RoundedCornerShape(20.dp))
                .background(stageBg)
                .border(0.8.dp, stageBorder, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (failed || !hostReady) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Symbol(Mark.WINDOW, Color(0xFF009AFF), 26.dp)
                    Text(
                        tr(R.string.ui_preview_unavailable_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = fallbackInk,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        tr(R.string.ui_preview_unavailable_body),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = fallbackSub,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    factory = { viewContext ->
                        FrameLayout(viewContext).also { holder ->
                            holder.clipChildren = true
                            holder.clipToPadding = true
                        }
                    },
                    update = { holder ->
                        val tag = "$id:$revision:${spanW}x$spanH"
                        if (holder.tag == tag) return@AndroidView
                        holder.tag = tag
                        holder.removeAllViews()
                        runCatching {
                            val manager = AppWidgetManager.getInstance(context)
                            val liveInfo = manager.getAppWidgetInfo(id) ?: info
                            val options = widgetSizeOptions(spanW, spanH)
                            runCatching { manager.updateAppWidgetOptions(id, options) }
                            val view = model.widgetHost.createView(context, id, liveInfo)
                            runCatching { view.updateAppWidgetOptions(options) }
                            holder.addView(view, FrameLayout.LayoutParams(-1, -1))
                            holder.post {
                                val wDp = (view.width / density).roundToInt().coerceAtLeast(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH))
                                val hDp = (view.height / density).roundToInt().coerceAtLeast(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
                                if (wDp > 0 && hDp > 0) {
                                    runCatching {
                                        view.updateAppWidgetSize(
                                            options,
                                            listOf(SizeF(wDp.toFloat(), hDp.toFloat()))
                                        )
                                    }
                                }
                            }
                            failed = false
                        }.onFailure {
                            failed = true
                        }
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(infoBg)
                .border(0.75.dp, infoBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Symbol(Mark.SHIELD, Color(0xFF009AFF), 18.dp)
            Text(
                text = when {
                    info.configure == null -> tr(R.string.ui_preview_hint_no_config)
                    reconfigurable -> tr(R.string.ui_preview_hint_reconfig)
                    else -> tr(R.string.ui_preview_hint_restricted)
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurface.copy(alpha = 0.88f),
                modifier = Modifier.weight(1f)
            )
        }
    }
}
