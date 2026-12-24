package studio.evk.islandlab

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.UserManager
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import androidx.compose.ui.unit.DpSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.drawToBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private val XIAOMI_WIDGET_PACKAGES = listOf(
    "com.android.deskclock",
    "com.miui.deskclock",
    "com.miui.clock",
    "com.miui.weather2",
    "com.xiaomi.weather",
    "com.miui.notes",
    "com.miui.calendar",
    "com.android.calendar",
    "com.miui.player",
    "com.miui.gallery",
    "com.miui.securitycenter",
    "com.miui.cleaner",
    "com.miui.compass",
    "com.miui.calculator",
    "com.miui.voiceassist",
    "com.miui.personalassistant",
    "com.xiaomi.smarthome",
    "com.mi.health",
    "com.miui.mediaeditor",
    "com.miui.home"
)

fun AppWidgetProviderInfo.gridSpan(density: Float): Pair<Int, Int> {
    val w = if (targetCellWidth > 0) targetCellWidth else ceil(minWidth / (72 * density)).toInt()
    val h = if (targetCellHeight > 0) targetCellHeight else ceil(minHeight / (86 * density)).toInt()
    return w.coerceIn(1, COLUMNS) to h.coerceIn(1, ROWS)
}

private fun isXiaomiDevice(): Boolean {
    val vendor = Build.MANUFACTURER.lowercase()
    val brand = Build.BRAND.lowercase()
    return listOf("xiaomi", "redmi", "poco").any { it in vendor || it in brand }
}

private fun isClockWidget(info: AppWidgetProviderInfo): Boolean {
    val pkg = info.provider.packageName.lowercase()
    val cls = info.provider.className.lowercase()
    return pkg == "com.android.deskclock" ||
        pkg == "com.miui.deskclock" ||
        pkg == "com.miui.clock" ||
        pkg.endsWith(".deskclock") ||
        pkg.endsWith(".clock") ||
        cls.contains("deskclock") ||
        cls.contains("digitalclock") ||
        cls.contains("analogclock") ||
        cls.contains("dualclock") ||
        cls.contains("miuiclock") ||
        cls.contains("clockwidget")
}

private fun isXiaomiWidgetPackage(context: Context, pkg: String, onXiaomi: Boolean): Boolean {
    val lower = pkg.lowercase()
    if (lower.startsWith("com.miui.") ||
        lower.startsWith("com.xiaomi.") ||
        lower.startsWith("com.mi.") ||
        lower.startsWith("miui.")
    ) return true
    if (onXiaomi && (lower == "com.android.deskclock" || lower == "com.android.calendar")) return true
    if (onXiaomi) {
        val dir = runCatching { context.packageManager.getApplicationInfo(pkg, 0).sourceDir.orEmpty().lowercase() }
            .getOrDefault("")
        if ("/mi_ext/" in dir || "/miuideskclock" in dir || "/miui" in dir) return true
    }
    return false
}

private data class Variant(
    val info: AppWidgetProviderInfo,
    val label: String,
    val description: String,
    val width: Int,
    val height: Int,
    val hidden: Boolean,
    val xiaomi: Boolean,
    val clock: Boolean,
    val hasConfigure: Boolean,
    val optionalConfigure: Boolean
)

private data class Family(
    val id: String,
    val packageName: String,
    val title: String,
    val xiaomi: Boolean,
    val hasClock: Boolean,
    val variants: List<Variant>
)

private fun catalogue(
    context: Context,
    manager: AppWidgetManager,
    density: Float,
    showAllHidden: Boolean
): List<Family> {
    val pm = context.packageManager
    val onXiaomi = isXiaomiDevice()
    val allProviders = LinkedHashMap<String, AppWidgetProviderInfo>()
    val profiles = runCatching { context.getSystemService(UserManager::class.java).userProfiles }
        .getOrNull().orEmpty()

    fun addInfo(info: AppWidgetProviderInfo) {
        allProviders.putIfAbsent("${info.provider.flattenToString()}/${info.profile}", info)
    }

    if (profiles.isNotEmpty()) {
        for (profile in profiles) {
            runCatching { manager.getInstalledProvidersForProfile(profile) }.getOrNull().orEmpty().forEach(::addInfo)
            for (pkg in XIAOMI_WIDGET_PACKAGES) {
                runCatching { manager.getInstalledProvidersForPackage(pkg, profile) }.getOrNull().orEmpty().forEach(::addInfo)
            }
        }
    }
    runCatching { manager.installedProviders }.getOrNull().orEmpty().forEach(::addInfo)

    return allProviders.values
        .filter { info ->
            val hidden = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0
            val xiaomiPkg = isXiaomiWidgetPackage(context, info.provider.packageName, onXiaomi)
            val exposedClock = xiaomiPkg && isClockWidget(info)
            !hidden || showAllHidden || xiaomiPkg || exposedClock
        }
        .groupBy { it.provider.packageName to it.profile }
        .map { (key, infos) ->
            val pkg = key.first
            val xiaomiPkg = isXiaomiWidgetPackage(context, pkg, onXiaomi)
            val name = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrElse {
                runCatching { infos.first().loadLabel(pm) }.getOrNull() ?: pkg
            }
            val variants = infos.map { info ->
                val (w, h) = info.gridSpan(density)
                val hidden = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0
                val hasCfg = info.configure != null
                val optCfg = hasCfg && (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0)
                val clock = isClockWidget(info)
                Variant(
                    info = info,
                    label = runCatching { info.loadLabel(pm) }.getOrNull() ?: name,
                    description = runCatching { info.loadDescription(context)?.toString() }.getOrNull().orEmpty(),
                    width = w,
                    height = h,
                    hidden = hidden,
                    xiaomi = xiaomiPkg,
                    clock = clock,
                    hasConfigure = hasCfg,
                    optionalConfigure = optCfg
                )
            }.sortedWith(
                compareBy(
                    { !it.clock },
                    { it.hidden },
                    { it.width * it.height },
                    { it.label.lowercase() },
                    { it.info.provider.className }
                )
            )
            Family(
                id = "${pkg}/${key.second}",
                packageName = pkg,
                title = name,
                xiaomi = xiaomiPkg,
                hasClock = variants.any { it.clock },
                variants = variants
            )
        }
        .sortedWith(
            compareBy(
                { !it.xiaomi },
                { !it.hasClock },
                { it.variants.all { v -> v.hidden } },
                { it.title.lowercase() }
            )
        )
}

private fun Drawable.bitmap(limit: Int): ImageBitmap {
    val w = intrinsicWidth.coerceAtLeast(1)
    val h = intrinsicHeight.coerceAtLeast(1)
    val ratio = limit.toFloat() / max(w, h)
    return toBitmap((w * ratio).roundToInt().coerceAtLeast(1), (h * ratio).roundToInt().coerceAtLeast(1)).asImageBitmap()
}

@Composable
private fun FamilyIcon(family: Family, side: Int) {
    val info = family.variants.first().info
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, family.id) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(info.provider.packageName).bitmap(128) }.getOrNull()
                ?: runCatching { info.loadIcon(context, 0)?.bitmap(128) }.getOrNull()
        }
    }
    image?.let {
        Image(it, family.title, Modifier.size(side.dp).clip(RoundedCornerShape((side * 0.24f).dp)))
    } ?: Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Symbol(Mark.WINDOW, MiuixTheme.colorScheme.primary, (side * .7f).dp)
    }
}

private suspend fun preview(context: Context, manager: AppWidgetManager, v: Variant, density: Float): ImageBitmap? {
    val info = v.info
    val views = withContext(Dispatchers.IO) {
        val home = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        val generated = if (Build.VERSION.SDK_INT >= 35 && info.generatedPreviewCategories and home != 0)
            runCatching { manager.getWidgetPreview(info.provider, info.profile, home) }.getOrNull() else null
        generated ?: if (info.previewLayout != 0) RemoteViews(info.provider.packageName, info.previewLayout) else null
    }
    if (views != null) {
        val image = runCatching {
            val view = views.apply(context, FrameLayout(context))
            val width = (72 * density * v.width).roundToInt().coerceIn(1, 1440)
            val height = (86 * density * v.height).roundToInt().coerceIn(1, 1440)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, width, height)
            view.drawToBitmap().asImageBitmap()
        }.getOrNull()
        if (image != null) return image
    }
    return withContext(Dispatchers.IO) {
        runCatching { info.loadPreviewImage(context, 0)?.bitmap(760) }.getOrNull()
    }
}

@Composable
fun GridWidgetImage(id: Int, title: String, side: Int) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val revision = app.widgetRevision
    val image by produceState<ImageBitmap?>(null, id, density, revision) {
        val manager = AppWidgetManager.getInstance(context)
        val info = manager.getAppWidgetInfo(id) ?: return@produceState
        val (w, h) = info.gridSpan(density)
        if (revision > 0) delay(220)
        value = runCatching {
            val host = AppWidgetHost(context, HOST_ID)
            val view = host.createView(context, id, info)
            val width = (72 * density * w).roundToInt().coerceIn(1, 1024)
            val height = (86 * density * h).roundToInt().coerceIn(1, 1024)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, width, height)
            view.drawToBitmap().asImageBitmap()
        }.getOrNull() ?: preview(
            context, manager,
            Variant(
                info = info,
                label = title,
                description = "",
                width = w,
                height = h,
                hidden = false,
                xiaomi = false,
                clock = false,
                hasConfigure = false,
                optionalConfigure = false
            ),
            density
        ) ?: withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(info.provider.packageName).bitmap(120) }.getOrNull()
        }
    }
    val bitmap = image
    if (bitmap != null) Image(bitmap, title, Modifier.fillMaxWidth().height(side.dp), contentScale = ContentScale.Fit)
    else Symbol(Mark.WINDOW, Color.White, 26.dp)
}

@Composable
private fun VariantCard(
    family: Family,
    v: Variant,
    index: Int,
    manager: AppWidgetManager,
    select: () -> Unit
) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current.density
    val image by produceState<ImageBitmap?>(null, v.info.provider, density) {
        value = preview(context, manager, v, density)
    }
    val title = if (family.variants.count { it.label == v.label } > 1) "${v.label} · ${index + 1}" else v.label
    val previewBg = if (dark) Color(0xFF161616) else Color(0xFFF1F1F1)

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.fillMaxWidth()
                .height((84 + 30 * v.height).dp)
                .clip(RoundedCornerShape(14.dp))
                .background(previewBg)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val picture = image
            if (picture != null) {
                Image(picture, title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    repeat(v.height) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(v.width) {
                                Box(
                                    Modifier.size(18.dp)
                                        .background(Color(0xFF009AFF).copy(alpha = 0.28f), RoundedCornerShape(5.dp))
                                )
                            }
                        }
                    }
                    Text(
                        tr(R.string.lab_no_preview),
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariantSummary
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FamilyIcon(family,34)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${v.width} × ${v.height}", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                }
            }
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(colors.primary.copy(alpha=.12f))
                    .clickable(onClickLabel=tr(R.string.lab_add,title),onClick=select),
                contentAlignment = Alignment.Center
            ) {
                Symbol(Mark.ADD,colors.primary,23.dp)
            }
        }
        if (v.description.isNotBlank()) {
            Text(
                v.description,
                color = colors.onSurfaceVariantSummary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal val LocalCatalogueBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable
fun WidgetCatalogue(
    manager: AppWidgetManager,
    close: () -> Unit,
    choose: (AppWidgetProviderInfo) -> Unit,
    onBuiltIn: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val keyboard = LocalSoftwareKeyboardController.current

    var search by rememberSaveable { mutableStateOf("") }
    val showAllHidden = true
    var category by rememberSaveable { mutableIntStateOf(-1) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Family?>(null) }
    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    val apps by produceState<List<Family>?>(null, density, showAllHidden) {
        value = withContext(Dispatchers.IO) {
            runCatching { catalogue(context, manager, density, showAllHidden) }.getOrDefault(emptyList())
        }
    }

    val query = search.trim()
    fun filterFamilies(list: List<Family>): List<Family> {
        if (query.isEmpty()) return list
        return list.mapNotNull { family ->
            val familyMatch = family.title.contains(query, true) || family.packageName.contains(query, true)
            val matchedVariants = family.variants.filter {
                it.label.contains(query, true) || it.description.contains(query, true)
            }
            when {
                familyMatch -> family
                matchedVariants.isNotEmpty() -> family.copy(variants = matchedVariants)
                else -> null
            }
        }
    }

    val xiaomiAll = remember(apps) { apps.orEmpty().filter { it.xiaomi } }
    val androidAll = remember(apps) { apps.orEmpty().filterNot { it.xiaomi } }
    val xiaomiMatches = remember(query, xiaomiAll) { filterFamilies(xiaomiAll) }
    val androidMatches = remember(query, androidAll) { filterFamilies(androidAll) }

    val configuration = LocalConfiguration.current
    val listState = rememberLazyListState()
    LaunchedEffect(query,category) { listState.scrollToItem(0) }
    val categories = listOf(tr(R.string.ui_cat_island_lab),tr(R.string.ui_cat_xiaomi),tr(R.string.ui_cat_android))
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown=true }
    val compact=if(configuration.screenHeightDp<520) .76f else .66f
    val screen=configuration.screenHeightDp
    val extent=(screen*(.94f-compact)*density).coerceAtLeast(1f)
    var dragging by remember { mutableStateOf(false) }
    val fraction by animateFloatAsState(
        if(dragging) (dragAccumulator/extent).coerceIn(0f,1f) else if(fullscreen) 1f else 0f,
        if(dragging) androidx.compose.animation.core.snap() else spring(dampingRatio=.89f,stiffness=345f),
        label="sheetHeight"
    )
    val progress by rememberUpdatedState(fraction)
    val handle=Modifier.pointerInput(extent) {
        awaitEachGesture {
            val down=awaitFirstDown(false,PointerEventPass.Initial)
            if(down.position.y>28.dp.toPx() || kotlin.math.abs(down.position.x-size.width/2f)>48.dp.toPx())
                return@awaitEachGesture
            down.consume()
            val initial=progress
            var dy=0f
            try {
                while(true) {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    val change=event.changes.firstOrNull { it.id==down.id } ?: break
                    dy+=change.position.y-change.previousPosition.y
                    change.consume()
                    if(!change.pressed) {
                        if(dragging) when {
                            initial<.1f && dy>56.dp.toPx() -> shown=false
                            dy< -18.dp.toPx() -> fullscreen=true
                            dy>18.dp.toPx() -> fullscreen=false
                        }
                        break
                    }
                    if(kotlin.math.abs(dy)>viewConfiguration.touchSlop || dragging) {
                        dragAccumulator=(initial*extent-dy).coerceIn(0f,extent)
                        dragging=true
                    }
                }
            } finally { dragging=false }
        }
    }
    fun back() {
        keyboard?.hide()
        when {
            selected!=null -> selected=null
            category>=0 -> { category=-1; search="" }
            else -> shown=false
        }
    }
    val source=LocalCatalogueBackdrop.current
    val sheetShape=RoundedCornerShape(topStart=30.dp,topEnd=30.dp)
    val sheet=handle.clip(sheetShape)
        .then(if(source!=null) Modifier.textureBlur(backdrop=source,shape=sheetShape,
            blurRadius=18f,noiseCoefficient=.012f) else Modifier)
        .background(colors.surface.copy(alpha=if(source==null) 1f else if(dark) .82f else .79f))
        .border(1.dp,Brush.verticalGradient(listOf(Color.White.copy(alpha=if(dark) .31f else .86f),
            Color.Transparent)),sheetShape)
    WindowBottomSheet(
        show=shown, modifier=sheet, onDismissRequest={shown=false}, onDismissFinished=close,
        backgroundColor=Color.Transparent, insideMargin=DpSize.Zero, outsideMargin=DpSize.Zero,
        enableNestedScroll=false, cornerRadius=30.dp, sheetMaxWidth=680.dp
    ) {
        androidx.activity.compose.BackHandler(enabled=category>=0) { back() }
        val ease=CubicBezierEasing(.17f,.84f,.19f,1f)
        AnimatedContent(
            targetState=category to selected,
            modifier=Modifier.fillMaxWidth().height((screen*compact+extent*fraction/density).dp).clipToBounds(),
            transitionSpec={
                val returning=targetState.first<initialState.first || initialState.second!=null
                val enter=slideInHorizontally(tween(435,easing=ease)) { if(returning) -it/5 else it*3/4 } +
                    scaleIn(tween(455,easing=ease),initialScale=if(returning) .92f else .955f) +
                    fadeIn(tween(165))
                val exit=slideOutHorizontally(tween(395,easing=ease)) { if(returning) it else -it/5 } +
                    scaleOut(tween(380,easing=ease),targetScale=if(returning) .965f else .91f) +
                    fadeOut(tween(230,delayMillis=45))
                (enter togetherWith exit).apply { targetContentZIndex=if(returning) -1f else 1f }
            },label="cataloguePage"
        ) { (tab,family) ->
            val softness by transition.animateFloat(
                transitionSpec={tween(300,easing=ease)},label="focus"
            ) { if(it==EnterExitState.Visible) 0f else 1f }
            Column(Modifier.fillMaxSize().graphicsLayer {
                val radius=softness*3.dp.toPx()
                renderEffect=if(radius>.5f) BlurEffect(radius,radius,TileMode.Clamp) else null
            }.padding(horizontal=14.dp)) {
                Box(Modifier.fillMaxWidth().height(52.dp),contentAlignment=Alignment.Center) {
                    if(tab>=0) Box(Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape)
                        .clickable(onClickLabel=tr(R.string.lab_back)) { back() },contentAlignment=Alignment.Center) {
                        Symbol(Mark.BACK,colors.onSurface,23.dp)
                    }
                    Text(family?.title ?: categories.getOrNull(tab) ?: tr(R.string.lab_widgets),
                        modifier=Modifier.padding(horizontal=46.dp),fontSize=19.sp,fontWeight=FontWeight.Bold,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                if(tab<0) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(top=6.dp,bottom=16.dp),
                        verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        categories.forEachIndexed { i,name ->
                            val accent=Color(listOf(0xff7656e8,0xffff781c,0xff15b87a)[i])
                            top.yukonga.miuix.kmp.basic.Card(modifier=Modifier.weight(1f).fillMaxWidth()
                                .border(1.4.dp,Brush.linearGradient(listOf(accent.copy(alpha=.68f),
                                    colors.onSurface.copy(alpha=if(dark) .27f else .18f),
                                    accent.copy(alpha=.42f))),RoundedCornerShape(24.dp)),cornerRadius=24.dp) {
                                BoxWithConstraints(Modifier.fillMaxSize().clickable {category=i}) {
                                    val side=(maxHeight*.56f).coerceAtMost(64.dp)
                                    Row(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                                        accent.copy(alpha=.12f),Color.Transparent))).padding(horizontal=20.dp),
                                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                                        Box(Modifier.size(side).background(Brush.linearGradient(listOf(
                                            androidx.compose.ui.graphics.lerp(accent,Color.White,.22f),accent)),RoundedCornerShape(side*.29f)),
                                            contentAlignment=Alignment.Center) {
                                            Symbol(listOf(Mark.WINDOW,Mark.WATCH,Mark.APPS)[i],Color.White,side*.58f)
                                        }
                                        Text(name,Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.SemiBold)
                                        Symbol(Mark.NEXT,colors.onSurfaceVariantSummary,17.dp)
                                    }
                                }
                            }
                        }
                    }
                } else if(family!=null) {
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(top=8.dp,bottom=28.dp)) {
                        items(family.variants.size) { index ->
                            val v=family.variants[index]
                            VariantCard(family,v,index,manager) { choose(v.info) }
                        }
                    }
                } else if(tab==0) {
                    WidgetGallery() { key -> onBuiltIn?.invoke(key) }
                } else {
                    SettingsSearch(search,tr(R.string.lab_search_widgets_apps)) {search=it}
                    Spacer(Modifier.height(12.dp))
                    val matches=if(tab==1) xiaomiMatches else androidMatches
                    LazyColumn(state=listState,modifier=Modifier.weight(1f).clip(RoundedCornerShape(22.dp)),
                        contentPadding=PaddingValues(bottom=24.dp)) {
                        items(matches,key={it.id}) { entry ->
                                val shape=RoundedCornerShape(bottomStart=if(entry==matches.last()) 22.dp else 0.dp,
                                    bottomEnd=if(entry==matches.last()) 22.dp else 0.dp)
                                Row(Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainer)
                                    .clickable { keyboard?.hide(); selected=entry }
                                    .padding(horizontal=16.dp,vertical=16.dp),
                                    verticalAlignment=Alignment.CenterVertically) {
                                    FamilyIcon(entry,40)
                                    Text(entry.title,modifier=Modifier.weight(1f).padding(horizontal=12.dp),
                                        fontSize=17.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    Text(entry.variants.size.toString(),fontSize=16.sp,color=colors.onSurfaceVariantSummary)
                                    Symbol(Mark.NEXT,colors.onSurfaceVariantSummary,16.dp)
                                }
                            }
                        if(matches.isEmpty()) item {
                            Hint(tr(if(apps==null) R.string.ui_loading_widgets else R.string.ui_empty_category))
                        }
                    }
                }
            }
        }
    }
}
