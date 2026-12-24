package studio.evk.islandlab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val WELCOME_STEPS = 5

@Composable
fun Welcome(isFirstRun: Boolean = true, done: () -> Unit) {
    val model = app
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val host = LocalView.current
    val scope = rememberCoroutineScope()

    val initialStep = remember { model.config.i("welcomeStep", 0).coerceIn(0, WELCOME_STEPS - 1) }
    val pagerState = rememberPagerState(initialPage = initialStep, pageCount = { WELCOME_STEPS })

    LaunchedEffect(Unit) {
        val saved = model.config.i("welcomeStep", 0).coerceIn(0, WELCOME_STEPS - 1)
        if (pagerState.currentPage != saved) pagerState.scrollToPage(saved)
    }

    LaunchedEffect(pagerState.currentPage) {
        model.set("welcomeStep", pagerState.currentPage)
    }

    fun finish() {
        host.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        model.set("welcomed", true)
        model.set("welcomeStep", 0)
        done()
    }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val topPad = safeInsets.calculateTopPadding()
    val bottomPad = safeInsets.calculateBottomPadding()
    val baseBg = if (dark) Color(0xFF06090F) else Color(0xFFF3F7FC)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
            .imePadding()
    ) {
        val compactLandscape = maxWidth > maxHeight && maxHeight < 520.dp

        Canvas(Modifier.fillMaxSize()) {
            val glowColor = if (dark) Color(0xFF009AFF).copy(alpha = 0.24f) else Color(0xFF00B5FF).copy(alpha = 0.16f)
            val secondaryGlow = if (dark) Color(0xFF3B82F6).copy(alpha = 0.12f) else Color(0xFF60A5FA).copy(alpha = 0.10f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.08f),
                    radius = size.maxDimension * 0.65f
                ),
                radius = size.maxDimension * 0.65f,
                center = Offset(size.width * 0.5f, size.height * 0.08f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.92f),
                    radius = size.maxDimension * 0.55f
                ),
                radius = size.maxDimension * 0.55f,
                center = Offset(size.width * 0.9f, size.height * 0.92f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(top = topPad, bottom = bottomPad)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compactLandscape) 40.dp else 50.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr(R.string.ui_step_indicator, pagerState.currentPage + 1, WELCOME_STEPS),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface.copy(alpha = 0.65f)
                )
                AnimatedVisibility(
                    visible = pagerState.currentPage == 0,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(160))
                ) {
                    val skipBg = if (dark) Color(0xFF2B2F37).copy(alpha = 0.72f) else Color(0xFFE2E8F0).copy(alpha = 0.85f)
                    val skipBorder = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(skipBg, CircleShape)
                            .border(0.75.dp, skipBorder, CircleShape)
                            .clickable { finish() }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr(R.string.ui_skip),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface.copy(alpha = 0.90f),
                            maxLines = 1
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                beyondViewportPageCount = 1
            ) { step ->
                when (step) {
                    0 -> HeroLanguageStep(compactLandscape)
                    1 -> CustomizationStep(compactLandscape)
                    2 -> ChargingMotionStep(compactLandscape)
                    3 -> AccessStep(compactLandscape)
                    else -> ReadyStep(compactLandscape)
                }
            }

            WizardBottomBar(
                currentStep = pagerState.currentPage,
                totalSteps = WELCOME_STEPS,
                compact = compactLandscape,
                onPrevious = {
                    if (pagerState.currentPage > 0) {
                        host.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    }
                },
                onNext = {
                    host.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (pagerState.currentPage < WELCOME_STEPS - 1) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        finish()
                    }
                }
            )
        }
    }
}

@Composable
private fun WizardBottomBar(
    currentStep: Int,
    totalSteps: Int,
    compact: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val dark = isSystemInDarkTheme()
    val colors = MiuixTheme.colorScheme
    val isLast = currentStep >= totalSteps - 1
    val primaryBrush = remember {
        Brush.horizontalGradient(listOf(Color(0xFF009AFF), Color(0xFF00B5FF)))
    }
    val primaryRim = remember {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.22f), Color.Transparent)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = if (compact) 6.dp else 10.dp, bottom = if (compact) 8.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(totalSteps) { index ->
                val active = index == currentStep
                val dotWidth by animateDpAsState(
                    targetValue = if (active) 24.dp else 7.dp,
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    label = "dotWidth"
                )
                val inactiveDot = if (dark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.16f)
                Box(
                    modifier = Modifier
                        .size(width = dotWidth, height = 7.dp)
                        .clip(CircleShape)
                        .then(
                            if (active) Modifier.background(primaryBrush, CircleShape)
                            else Modifier.background(inactiveDot, CircleShape)
                        )
                )
            }
        }

        Row(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = currentStep > 0,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                val backBg = if (dark) Color(0xFF2B2F37).copy(alpha = 0.78f) else Color(0xFFE4EAF3).copy(alpha = 0.92f)
                val backBorder = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
                Box(
                    modifier = Modifier
                        .height(if (compact) 42.dp else 48.dp)
                        .clip(CircleShape)
                        .background(backBg, CircleShape)
                        .border(0.75.dp, backBorder, CircleShape)
                        .clickable(onClick = onPrevious)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tr(R.string.ui_previous),
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(if (compact) 42.dp else 48.dp)
                    .clip(CircleShape)
                    .background(primaryBrush, CircleShape)
                    .drawWithContent {
                        drawContent()
                        val r = size.height / 2f
                        drawRoundRect(
                            brush = primaryRim,
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    .clickable(onClick = onNext),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isLast,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "nextLabel"
                ) { last ->
                    Text(
                        text = if (last) tr(R.string.ui_finish) else tr(R.string.ui_next),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StepScaffold(
    compactLandscape: Boolean,
    title: String,
    subtitle: String,
    hero: @Composable () -> Unit,
    controls: @Composable () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    if (compactLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                hero()
                Text(
                    text = title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )
            }
            Column(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
            ) {
                controls()
            }
        }
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                hero()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Text(
                        text = subtitle,
                        fontSize = 15.sp,
                        color = colors.onSurfaceVariantSummary
                    )
                }
                controls()
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun HeroLanguageStep(compactLandscape: Boolean) {
    var previewReplay by remember { mutableIntStateOf(0) }
    StepScaffold(
        compactLandscape = compactLandscape,
        title = tr(R.string.ui_welcome_hero_title),
        subtitle = tr(R.string.ui_welcome_hero_subtitle),
        hero = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewCapsule(
                    mode = if (previewReplay == 0) 0 else 2,
                    replay = previewReplay
                ) { previewReplay++ }
                Text(
                    text = tr(R.string.ui_welcome_tap_hint),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        controls = {
            Compatibility()
            Lead(tr(R.string.lab_app_language))
            LanguageSelector(compact = compactLandscape)
        }
    )
}

@Composable
private fun CustomizationStep(compactLandscape: Boolean) {
    val model = app
    val c = model.config
    var previewMode by rememberSaveable { mutableIntStateOf(2) }
    var previewReplay by remember { mutableIntStateOf(0) }

    StepScaffold(
        compactLandscape = compactLandscape,
        title = tr(R.string.ui_welcome_custom_title),
        subtitle = tr(R.string.ui_welcome_custom_subtitle),
        hero = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PreviewCapsule(mode = previewMode, replay = previewReplay) { previewReplay++ }
                Strip(
                    labels = listOf(tr(R.string.lab_yield), tr(R.string.lab_expand), tr(R.string.lab_earbuds)),
                    selected = previewMode - 1
                ) {
                    previewMode = it + 1
                    previewReplay++
                }
            }
        },
        controls = {
            Group {
                Adjust(tr(R.string.lab_capsule_width), c.width, 48..180, " dp") { model.set("width", it) }
                Adjust(tr(R.string.lab_edge_offset), c.i("offset", 0), -20..60, " dp") { model.set("offset", it) }
                SwitchPreference(
                    title = tr(R.string.lab_show_in_landscape),
                    checked = c.b("landscape", true),
                    onCheckedChange = { model.set("landscape", it) }
                )
            }
        }
    )
}

@Composable
private fun ChargingMotionStep(compactLandscape: Boolean) {
    val model = app
    val c = model.config
    var previewReplay by remember { mutableIntStateOf(0) }

    StepScaffold(
        compactLandscape = compactLandscape,
        title = tr(R.string.ui_welcome_motion_title),
        subtitle = tr(R.string.ui_welcome_motion_subtitle),
        hero = {
            PreviewCapsule(mode = 2, replay = previewReplay) { previewReplay++ }
        },
        controls = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Lead(tr(R.string.ui_charging_mode))
                Strip(
                    labels = listOf(tr(R.string.lab_auto), tr(R.string.lab_normal), tr(R.string.lab_fast), "MAX"),
                    selected = c.chargeMode
                ) { model.set("chargeMode", it) }
                if (c.chargeMode == 0) {
                    Hint(tr(R.string.lab_if_wattage_is_unknown))
                    val fallback = c.i("chargeFallback", 1).coerceIn(1, 3)
                    Strip(
                        labels = listOf(tr(R.string.lab_normal), tr(R.string.lab_fast), "MAX"),
                        selected = fallback - 1
                    ) { model.set("chargeFallback", it + 1) }
                }
                Lead(tr(R.string.ui_animation_curve))
                Strip(
                    labels = listOf(tr(R.string.lab_linear), tr(R.string.lab_smooth), tr(R.string.lab_spring)),
                    selected = c.curve
                ) {
                    model.set("curve", it)
                    previewReplay++
                }
            }
        }
    )
}

@Composable
private fun StatusPill(label: String, positive: Boolean, optional: Boolean = false) {
    val dark = isSystemInDarkTheme()
    val tint = when {
        positive -> if (dark) Color(0xFF34D399) else Color(0xFF059669)
        optional -> if (dark) Color(0xFF94A3B8) else Color(0xFF64748B)
        else -> if (dark) Color(0xFFFBBF24) else Color(0xFFD97706)
    }
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = if (dark) 0.18f else 0.12f))
            .border(0.75.dp, tint.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun AccessItemRow(
    mark: Mark,
    badgeColor: Long,
    title: String,
    subtitle: String,
    pillLabel: String,
    positive: Boolean,
    optional: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Badge(mark, badgeColor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colors.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        StatusPill(pillLabel, positive, optional)
    }
}

@Composable
private fun AccessStep(compactLandscape: Boolean) {
    val model = app
    val context = LocalContext.current
    val view = LocalView.current
    val btPermission = Manifest.permission.BLUETOOTH_CONNECT
    var btGranted by remember {
        mutableStateOf(context.checkSelfPermission(btPermission) == PackageManager.PERMISSION_GRANTED)
    }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        btGranted = it
    }
    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) {
                btGranted = context.checkSelfPermission(btPermission) == PackageManager.PERMISSION_GRANTED
                refreshTick++
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)
        }
    }
    val accessibilityOn = remember(model.overlay, refreshTick) { model.overlay != null }
    val notificationOn = remember(model.listener, refreshTick) { model.listener != null }

    fun open(action: String) {
        runCatching { context.startActivity(Intent(action)) }.onFailure {
            Toast.makeText(context, tr(R.string.lab_open_this_section_manually_in_system_settings), Toast.LENGTH_LONG).show()
        }
    }
    fun details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + context.packageName).toUri())
    fun launch(vararg options: Intent) {
        for (intent in options) if (runCatching { context.startActivity(intent) }.isSuccess) return
        open(Settings.ACTION_SETTINGS)
    }

    StepScaffold(
        compactLandscape = compactLandscape,
        title = tr(R.string.ui_welcome_access_title),
        subtitle = tr(R.string.ui_welcome_access_subtitle),
        hero = {
            if (!compactLandscape) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF009AFF), Color(0xFF00B5FF)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Symbol(Mark.SHIELD, Color.White, 38.dp)
                }
            }
        },
        controls = {
            Group {
                AccessItemRow(
                    mark = Mark.ACCESS,
                    badgeColor = 0xff2184ff,
                    title = tr(R.string.lab_accessibility),
                    subtitle = tr(R.string.lab_shows_the_island_over_apps_doesn_t),
                    pillLabel = if (accessibilityOn) tr(R.string.ui_status_connected) else tr(R.string.ui_status_needed),
                    positive = accessibilityOn,
                    onClick = { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                )
                AccessItemRow(
                    mark = Mark.BELL,
                    badgeColor = 0xfffa3457,
                    title = tr(R.string.lab_notification_access),
                    subtitle = tr(R.string.lab_for_music_and_live_events),
                    pillLabel = if (notificationOn) tr(R.string.ui_status_connected) else tr(R.string.ui_status_needed),
                    positive = notificationOn,
                    onClick = { open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                )
                AccessItemRow(
                    mark = Mark.BLUETOOTH,
                    badgeColor = 0xff236bff,
                    title = tr(R.string.lab_nearby_devices),
                    subtitle = tr(R.string.lab_optional_for_bluetooth_audio),
                    pillLabel = if (btGranted) tr(R.string.ui_status_connected) else tr(R.string.ui_status_optional),
                    positive = btGranted,
                    optional = !btGranted,
                    onClick = {
                        if (!btGranted) btLauncher.launch(btPermission)
                        else context.startActivity(details())
                    }
                )
            }
            Group {
                AccessItemRow(
                    mark = Mark.MOTION,
                    badgeColor = 0xff2494ff,
                    title = tr(R.string.lab_xiaomi_autostart),
                    subtitle = tr(R.string.lab_allow_island_lab_to_run_in_the),
                    pillLabel = tr(R.string.ui_open_short),
                    positive = false,
                    optional = true,
                    onClick = {
                        launch(
                            Intent().setClassName(
                                "com.miui.securitycenter",
                                "com.miui.permcenter.autostart.AutoStartManagementActivity"
                            ),
                            details()
                        )
                    }
                )
                AccessItemRow(
                    mark = Mark.POWER,
                    badgeColor = 0xff29b886,
                    title = tr(R.string.lab_xiaomi_battery_saver),
                    subtitle = tr(R.string.lab_battery_no_restrictions),
                    pillLabel = tr(R.string.ui_open_short),
                    positive = false,
                    optional = true,
                    onClick = {
                        launch(
                            Intent().setClassName(
                                "com.miui.powerkeeper",
                                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                            )
                                .putExtra("package_name", context.packageName)
                                .putExtra("package_label", "Island Lab"),
                            details()
                        )
                    }
                )
            }
        }
    )
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color? = null) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = colors.onSurfaceVariantSummary, modifier = Modifier.weight(1f))
        Text(
            value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor ?: colors.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun ReadyStep(compactLandscape: Boolean) {
    val model = app
    val c = model.config
    val dark = isSystemInDarkTheme()
    val okColor = if (dark) Color(0xFF34D399) else Color(0xFF059669)
    val warnColor = if (dark) Color(0xFFFBBF24) else Color(0xFFD97706)
    var previewReplay by remember { mutableIntStateOf(0) }
    val chargeLabel = when (c.chargeMode) {
        1 -> tr(R.string.lab_normal)
        2 -> tr(R.string.lab_fast)
        3 -> "MAX"
        else -> tr(R.string.lab_auto)
    }

    StepScaffold(
        compactLandscape = compactLandscape,
        title = tr(R.string.ui_welcome_ready_title),
        subtitle = tr(R.string.ui_welcome_ready_subtitle),
        hero = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewCapsule(
                    mode = if (previewReplay == 0) 0 else 2,
                    replay = previewReplay
                ) { previewReplay++ }
                Text(
                    text = tr(R.string.ui_welcome_tap_hint),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        controls = {
            Group {
                SwitchPreference(
                    title = tr(R.string.ui_enable_now),
                    summary = tr(R.string.ui_enable_now_summary),
                    checked = c.enabled,
                    onCheckedChange = { model.set("enabled", it) }
                )
            }
            Group {
                SummaryRow(
                    tr(R.string.ui_checklist_accessibility),
                    if (model.overlay != null) tr(R.string.ui_status_connected) else tr(R.string.ui_status_needed),
                    if (model.overlay != null) okColor else warnColor
                )
                SummaryRow(
                    tr(R.string.ui_checklist_notifications),
                    if (model.listener != null) tr(R.string.ui_status_connected) else tr(R.string.ui_status_needed),
                    if (model.listener != null) okColor else warnColor
                )
                SummaryRow(tr(R.string.ui_checklist_capsule), "${c.width} × ${c.height} dp")
                SummaryRow(tr(R.string.ui_checklist_charging), chargeLabel)
            }
        }
    )
}
