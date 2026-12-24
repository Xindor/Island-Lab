package studio.evk.islandlab

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.LocaleList
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue


import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun knownHyperOS(): Boolean {
    val vendor = Build.MANUFACTURER.lowercase()
    return listOf("xiaomi", "redmi", "poco").any { it in vendor } &&
        (Build.VERSION.INCREMENTAL.startsWith("OS", true) || Build.DISPLAY.contains("HyperOS", true))
}

private fun appVersionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.PackageInfoFlags.of(0)
    ).versionName.orEmpty()
}.getOrDefault("").ifBlank { "—" }

@Composable
fun Compatibility() {
    if (!knownHyperOS()) Hint(tr(R.string.lab_island_lab_is_designed_for_xiaomi_hyperos))
}

private val languageScope=kotlinx.coroutines.CoroutineScope(Dispatchers.IO.limitedParallelism(1))
private var languageChange:kotlinx.coroutines.Job?=null

@Composable
fun LanguageSelector(compact: Boolean = false) {
    val context = LocalContext.current
    val host = LocalView.current
    val dark = isSystemInDarkTheme()
    val manager = remember(context) { context.getSystemService(LocaleManager::class.java) }
    val configuration = LocalConfiguration.current
    var currentTag by remember(configuration, manager) {
        mutableStateOf(manager.applicationLocales.toLanguageTags().substringBefore(',').substringBefore('-'))
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            for(tag in listOf("en","ru","uk")) {
                val localized=context.createConfigurationContext(android.content.res.Configuration().apply {
                    setLocale(java.util.Locale.forLanguageTag(tag))
                })
                localized.getString(R.string.lab_follow_system)
            }
        }
    }
    val choices = listOf(
        "" to tr(R.string.lab_follow_system),
        "en" to "English",
        "ru" to "Русский",
        "uk" to "Українська"
    )
    fun selectLocale(tag: String) {
        if(currentTag == tag) return
        currentTag=tag
        host.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        val target=LocaleList.forLanguageTags(tag)
        languageChange?.cancel()
        languageChange=languageScope.launch {
            kotlinx.coroutines.delay(175)
            manager.applicationLocales=target
        }
    }

    val activeBrush = remember {
        Brush.horizontalGradient(listOf(Color(0xFF009AFF), Color(0xFF00B5FF)))
    }
    val activeRim = remember {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.22f), Color.Transparent)
        )
    }
    val inactiveFill = if (dark) Color(0xFF2B2F37).copy(alpha = 0.72f) else Color(0xFFE7EBF2).copy(alpha = 0.90f)
    val inactiveBorder = remember(dark) {
        Brush.verticalGradient(
            if (dark) listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f))
            else listOf(Color.White.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.08f))
        )
    }
    val inactiveText = if (dark) Color(0xFFE6E9F0) else Color(0xFF1E2430)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val rows = choices.chunked(2)
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { (tag, name) ->
                    val selected = currentTag == tag
                    val progress by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        label = "langTile"
                    )
                    val shape = RoundedCornerShape(16.dp)
                    val ink = lerp(inactiveText, Color.White, progress)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (compact) 42.dp else 48.dp)
                            .clip(shape)
                            .background(inactiveFill, shape)
                            .border(0.75.dp, inactiveBorder, shape)
                            .clickable { selectLocale(tag) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = progress }
                                .background(activeBrush, shape)
                                .drawWithContent {
                                    drawContent()
                                    val r = 16.dp.toPx()
                                    drawRoundRect(
                                        brush = activeRim,
                                        cornerRadius = CornerRadius(r, r),
                                        style = Stroke(width = 1.dp.toPx())
                                    )
                                }
                        )
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = name,
                                color = ink,
                                fontSize = if (compact) 13.sp else 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (progress > 0.02f) {
                                Box(
                                    Modifier.graphicsLayer {
                                        alpha = progress
                                        scaleX = 0.6f + 0.4f * progress
                                        scaleY = scaleX
                                    }
                                ) {
                                    Symbol(Mark.CHECK, Color.White, 15.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIdentityIcon(size: Int) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, context.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(context.packageName)
                    .toBitmap(192, 192).asImageBitmap()
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape((size * 0.27f).dp)
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = "Island Lab",
            modifier = Modifier
                .size(size.dp)
                .shadow(10.dp, shape)
                .clip(shape)
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), shape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .background(
                    Brush.linearGradient(listOf(Color(0xFF009AFF), Color(0xFF00B5FF))),
                    shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Symbol(Mark.APPS, Color.White, (size * 0.5f).dp)
        }
    }
}

@Composable
fun About(go: (Page) -> Unit) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val version = remember(context) { appVersionName(context) }
    val heroShape = RoundedCornerShape(26.dp)
    val heroBg = if (dark) {
        Brush.verticalGradient(listOf(Color(0xFF1E293B).copy(alpha = 0.72f), colors.surfaceContainer))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE6F4FF), colors.surfaceContainer))
    }
    val heroBorder = if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF009AFF).copy(alpha = 0.18f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(heroBg)
            .border(0.8.dp, heroBorder, heroShape)
            .padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AppIdentityIcon(72)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Island Lab",
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF009AFF).copy(alpha = if (dark) 0.22f else 0.14f))
                .border(0.75.dp, Color(0xFF00B5FF).copy(alpha = 0.42f), CircleShape)
                .padding(horizontal = 13.dp, vertical = 4.dp)
        ) {
            Text(
                text = tr(R.string.ui_version_format, version),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (dark) Color(0xFF7CD0FF) else Color(0xFF0077CC)
            )
        }
        Text(
            text = tr(R.string.lab_a_camera_side_panel_for_xiaomi_hyperos),
            fontSize = 14.sp,
            color = colors.onSurface.copy(alpha = 0.84f),
            textAlign = TextAlign.Center
        )
        Text(
            text = tr(R.string.lab_animations_tested_on_xiaomi_14t_pro_with),
            fontSize = 12.sp,
            color = colors.onSurfaceVariantSummary,
            textAlign = TextAlign.Center
        )
    }

    Compatibility()

    Group {
        ArrowPreference(
            title = "Xindor",
            summary = "${tr(R.string.ui_author_site)} · EVK Studio",
            startAction = {
                Box(
                    Modifier
                        .size(36.dp)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFFAE76FF), Color(0xFF662CDD))),
                            RoundedCornerShape(11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("X", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            },
            onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://evkstudio.com".toUri())) }
                    .onFailure {
                        Toast.makeText(context, tr(R.string.lab_couldn_t_open_website), Toast.LENGTH_SHORT).show()
                    }
            }
        )
        ArrowPreference(
            title = "GitHub",
            summary = "Xindor/Island-Lab",
            startAction = { Badge(Mark.CODEX, 0xff35353c) },
            onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://github.com/Xindor/Island-Lab".toUri())) }
                    .onFailure { Toast.makeText(context,tr(R.string.lab_couldn_t_open_website),Toast.LENGTH_SHORT).show() }
            }
        )
        ArrowPreference(
            title = tr(R.string.ui_initial_setup),
            summary = tr(R.string.ui_initial_setup_summary),
            startAction = { Badge(Mark.MOTION, 0xff2494ff) },
            onClick = { go(Page.WELCOME) }
        )
        ArrowPreference(
            title = tr(R.string.lab_licenses_credits),
            summary = tr(R.string.ui_open_licenses_summary),
            startAction = { Badge(Mark.SHIELD, 0xff16b77a) },
            onClick = { go(Page.LICENSES) }
        )
    }

    Lead(tr(R.string.lab_app_language))
    LanguageSelector()

    SettingsTransfer()
}

@Composable
fun Credits() {
    val context = LocalContext.current
    Lead(tr(R.string.lab_credits))
    Hint(tr(R.string.lab_dynamic_motion_2_5_behavior_was_studied))
    Lead("Apache License 2.0")
    Hint("Island Lab · Xindor (EVK Studio)\nMiuix 0.9.4 · compose-miuix-ui\nAndroidX, Jetpack Compose · Android Open Source Project\nKotlin, kotlinx.coroutines, Compose Multiplatform · JetBrains\nGuava ListenableFuture · Google\nPoko · Drew Hamilton\nJSpecify · JSpecify contributors")
    val license = remember {
        listOf("Apache-2.0.txt", "MaterialKolor-MIT.txt").joinToString("\n\nMaterialKolor 5.0.1\n\n") { file ->
            context.assets.open(file).bufferedReader().use { it.readText().trimEnd() }
        }
    }
    Group { Text(license, modifier = Modifier.padding(18.dp), fontSize = 13.sp) }
}
