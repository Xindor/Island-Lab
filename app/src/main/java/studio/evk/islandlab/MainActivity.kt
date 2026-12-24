package studio.evk.islandlab

import android.content.*
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.animateScrollBy
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import top.yukonga.miuix.kmp.blur.*
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.*
import studio.evk.islandlab.windowui.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.preference.*
import top.yukonga.miuix.kmp.theme.*

enum class Page(private val labelText: () -> String) {
    HOME({ "Island Lab" }), ANIM({ tr(R.string.lab_events_animations) }), EVENTS({ tr(R.string.lab_events_animations) }), APPS({ tr(R.string.lab_island_panel) }),
    WINDOW({ tr(R.string.lab_windows) }), PICK({ tr(R.string.lab_choose_app) }), ACCESS({ tr(R.string.lab_permissions) }),
    WELCOME({ tr(R.string.lab_welcome) }), ABOUT({ tr(R.string.lab_about) }), LICENSES({ tr(R.string.lab_licenses) });

    val label: String get() = labelText()
}
class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Pair<Long,String>?>(null)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming = System.nanoTime() to intent.getStringExtra("target").orEmpty()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incoming = 0L to intent.getStringExtra("target").orEmpty()
        setContent {
            LabTheme {
                val firstRun = rememberSaveable { !lab.config.b("welcomed") && "enabled" !in lab.config.data }
                var page by rememberSaveable { mutableStateOf(if(firstRun) Page.WELCOME else Page.HOME) }
                var introduction by rememberSaveable { mutableStateOf(firstRun) }
                var windowOrigin by rememberSaveable { mutableStateOf(Page.HOME) }
                var id by rememberSaveable { mutableStateOf(lab.config.s("lastTarget", lab.config.favorites.firstOrNull().orEmpty())) }
                var targets by remember { mutableStateOf<List<Target>?>(null) }
                LaunchedEffect(incoming) {
                    val value = incoming?.second ?: return@LaunchedEffect
                    incoming = null
                    windowOrigin=Page.HOME
                    page = when (value) {
                        "favorites" -> Page.APPS
                        "" -> if(introduction) Page.WELCOME else Page.HOME
                        else -> { id = value; Page.WINDOW }
                    }
                }
                LaunchedEffect(page) {
                    if (page in listOf(Page.APPS, Page.PICK, Page.WINDOW) && targets == null)
                        targets = withContext(Dispatchers.IO) { launchTargets() }
                }
                fun back() {
                    page=when(page) {
                        Page.LICENSES -> Page.ABOUT
                        Page.WELCOME -> {
                            lab.set("welcomed",true)
                            lab.set("welcomeStep",0)
                            if(introduction) { introduction=false; Page.HOME } else Page.ABOUT
                        }
                        Page.PICK -> Page.WINDOW
                        Page.WINDOW -> windowOrigin
                        else -> Page.HOME
                    }
                }
                BackHandler(page != Page.HOME) { back() }
                val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                AnimatedContent(page, transitionSpec = {
                    val returning = targetState==Page.HOME || initialState==Page.PICK ||
                        (initialState==Page.WINDOW && targetState==Page.APPS)
                    val ease = CubicBezierEasing(.2f,.78f,.18f,1f)
                    val enter = slideInHorizontally(tween(345,easing=ease)) { if(returning) -it/4 else it }
                    val exit = slideOutHorizontally(tween(345,easing=ease)) { if(returning) it else -it/4 }
                    (enter togetherWith exit).apply { targetContentZIndex=if(returning) -1f else 1f }
                }) { here ->
                    val softness by transition.animateFloat(
                        transitionSpec={tween(300,easing=FastOutSlowInEasing)},label=tr(R.string.lab_page_sharpness)
                    ) { phase -> if(phase==EnterExitState.Visible) 0f else 1f }
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val radius=softness*2.dp.toPx()
                        renderEffect=if(radius>.5f) BlurEffect(radius,radius,TileMode.Clamp) else null
                    }) {
                    holder.SaveableStateProvider(if (here==Page.WINDOW) here.name+id else here.name) {
                        if (here == Page.WELCOME) {
                            Welcome(isFirstRun = introduction, done = ::back)
                        } else {
                            SettingsPage(here,targets,::back,{ chosen ->
                                if(here==Page.APPS) windowOrigin=Page.APPS
                                id=chosen
                                lab.set("lastTarget",id)
                                page=Page.WINDOW
                            }) {
                                when (here) {
                                    Page.HOME -> Home { windowOrigin=Page.HOME; page=it }
                                    Page.ANIM, Page.EVENTS -> Rules()
                                    Page.ABOUT -> About { next ->
                                        if (next == Page.WELCOME) lab.set("welcomeStep", 0)
                                        page = next
                                    }
                                    Page.LICENSES -> Credits()
                                    Page.ACCESS -> Access()
                                    Page.WINDOW -> Windows(id,targets) { page=Page.PICK }
                                    else -> Unit
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable private fun SettingsPage(page: Page, targets: List<Target>?, back: ()->Unit,
    select: (String)->Unit, content: @Composable ()->Unit) {
    val colors=MiuixTheme.colorScheme
    val isList=page==Page.PICK || page==Page.APPS
    val scroll=rememberScrollState()
    val list=rememberLazyListState()
    val distance=with(LocalDensity.current) { 62.dp.toPx() }
    val progress by remember(page,distance) { derivedStateOf {
        val offset=when {
            !isList -> scroll.value
            list.firstVisibleItemIndex>0 -> Int.MAX_VALUE
            else -> list.firstVisibleItemScrollOffset
        }
        (offset/distance).coerceIn(0f,1f)
    } }
    val host=LocalView.current
    val step=with(LocalDensity.current) { 104.dp.toPx() }
    LaunchedEffect(page,step) {
        var previous=-1
        var lastTick=0L
        snapshotFlow {
            if(isList) list.firstVisibleItemIndex / 2 else (scroll.value/step).toInt()
        }.collect { current ->
            val moving=if(isList) list.isScrollInProgress else scroll.isScrollInProgress
            val now=android.os.SystemClock.uptimeMillis()
            if(previous>=0 && previous!=current && moving && now-lastTick>95L) {
                host.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                lastTick=now
            }
            previous=current
        }
    }
    val backdrop=rememberLayerBackdrop()
    val top=WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val bottom=WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    val ink=colors.onSurface
    val neutral=colors.surface
    val shade=remember(neutral) { Brush.verticalGradient(
        0f to neutral.copy(alpha=.92f),.24f to neutral.copy(alpha=.86f),
        .42f to neutral.copy(alpha=.70f),.55f to neutral.copy(alpha=.51f),
        .68f to neutral.copy(alpha=.31f),.8f to neutral.copy(alpha=.14f),
        .92f to neutral.copy(alpha=.025f),1f to Color.Transparent
    ) }
    val large: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(top=top+56.dp,start=12.dp,bottom=6.dp)) {
            Text(page.label,color=ink, modifier=Modifier.graphicsLayer {
                alpha=(1f-progress*1.5f).coerceIn(0f,1f)
                transformOrigin=TransformOrigin(0f,0.5f)
                scaleX=1f-.2f*progress
                scaleY=scaleX
            },fontSize=31.sp,fontWeight=FontWeight.SemiBold)
        }
    }
    Box(Modifier.fillMaxSize().background(colors.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding(),
        contentAlignment=Alignment.TopCenter) {
        Box(Modifier.widthIn(max=640.dp).fillMaxSize().layerBackdrop(backdrop)
            .background(colors.surface).padding(horizontal=12.dp)) {
            if(isList) Column { Applications(page==Page.PICK,targets,list,large,select) }
            else Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom=bottom+30.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                large()
                CompositionLocalProvider(LocalCatalogueBackdrop provides backdrop) { content() }
            }
        }
        Box(Modifier.fillMaxWidth().height(top+96.dp)
            .graphicsLayer { alpha=progress*progress*(3f-2f*progress) }
            .progressiveTextureBlur(backdrop=backdrop,shape=RectangleShape,blurRadius=10f,
                gradient=ProgressiveBlur.Top.copy(startFraction=.19f,endFraction=.94f),noiseCoefficient=0f)
            .background(shade))
        Box(Modifier.fillMaxWidth().padding(top=top).height(54.dp)) {
            if(page!=Page.HOME) NavigationButton(Modifier.align(Alignment.CenterStart).padding(start=11.dp),back,backplate={progress})
            Text(page.label,color=ink,modifier=Modifier.align(Alignment.Center).padding(horizontal=58.dp)
                .graphicsLayer { alpha=((progress-.45f)/.55f).coerceIn(0f,1f)
                    translationY=(1-progress)*14.dp.toPx() },
                maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,fontSize=18.sp)
        }
    }
}

@Composable fun NavigationButton(modifier:Modifier=Modifier, onClick:()->Unit, close:Boolean=false,backplate:()->Float={1f}) {
    val dark=isSystemInDarkTheme()
    val color=if(dark) Color(0xfff4f4f4) else Color(0xff17181b)
    val bg=if(dark) Color(0xe6222428) else Color(0xedffffff)
    val stroke=if(dark) Color.White.copy(.13f) else Color.Black.copy(.07f)
    Box(modifier.size(46.dp),contentAlignment=Alignment.Center) {
        Box(Modifier.size(42.dp).graphicsLayer {
            val t=backplate()
            alpha=t*t*(3f-2f*t)
            scaleX=.84f+.16f*t
            scaleY=scaleX
        }.shadow(if(dark) 2.dp else 6.dp,CircleShape)
            .background(bg,CircleShape)
            .border(.8.dp,Brush.linearGradient(listOf(stroke,stroke.copy(alpha=.02f),stroke)),CircleShape))
        IconButton(onClick=onClick,backgroundColor=Color.Transparent,cornerRadius=22.dp,
            minHeight=42.dp,minWidth=42.dp,modifier=Modifier.size(42.dp)) {
            if(close) Icon(imageVector=MiuixIcons.Basic.Close,contentDescription=tr(R.string.lab_close),tint=color,
                modifier=Modifier.size(22.dp))
            else Icon(imageVector=MiuixIcons.Basic.ArrowRight,contentDescription=tr(R.string.lab_back),tint=color,
                modifier=Modifier.size(15.dp,24.dp).graphicsLayer { scaleX=-1f })
        }
    }
}

@Composable fun LabTheme(content: @Composable () -> Unit) {
    val dark=isSystemInDarkTheme()
    val colors=remember(dark) {
        if(!dark) lightColorScheme() else darkColorScheme(
            surface=Color.Black,background=Color(0xff242424),surfaceContainer=Color(0xff242424),
            onSurface=Color(0xfff4f4f4),onBackground=Color(0xfff4f4f4),onSurfaceContainer=Color(0xfff4f4f4),
            onSurfaceVariantSummary=Color(0xff929292),onSurfaceVariantActions=Color(0xff686868),
            onBackgroundVariant=Color(0xff7a7f95),primary=Color(0xff267af7),primaryVariant=Color(0xff4788fe))
    }
    MiuixTheme(colors=colors) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface,content=content)
    }
}
val app: IslandApp @Composable get() = LocalContext.current.lab
@Composable fun Group(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier=Modifier.fillMaxWidth(),cornerRadius=22.dp) { Column(content=content) }
}
@Composable fun Hint(value: String) {
    Text(value,modifier=Modifier.padding(horizontal=12.dp,vertical=2.dp),
        color=MiuixTheme.colorScheme.onSurfaceVariantSummary,fontSize=14.sp)
}
@Composable fun Lead(value: String) {
    Text(value,modifier=Modifier.padding(start=16.dp,top=9.dp),
        color=MiuixTheme.colorScheme.onBackgroundVariant,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
}
@Composable fun Action(label: String, secondary: Boolean=false, enabled: Boolean=true, click: () -> Unit) {
    TextButton(text=label,onClick=click,modifier=Modifier.fillMaxWidth(),enabled=enabled,
        colors=if(secondary) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColorsPrimary(),
        insideMargin=PaddingValues(horizontal=12.dp,vertical=12.dp))
}
@Composable fun Strip(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    if (labels.isEmpty()) return
    val dark = isSystemInDarkTheme()
    val host = LocalView.current
    val safeIndex = selected.coerceIn(labels.indices)
    val listState = rememberLazyListState()
    val activeBrush = remember {
        Brush.horizontalGradient(listOf(Color(0xFF009AFF), Color(0xFF00B5FF)))
    }
    val activeRim = remember {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.22f), Color.Transparent)
        )
    }
    val inactiveFill = if (dark) Color(0xFF2B2F37).copy(alpha = 0.78f) else Color(0xFFE7EBF2).copy(alpha = 0.92f)
    val inactiveBorder = remember(dark) {
        Brush.verticalGradient(
            if (dark) listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))
            else listOf(Color.White.copy(alpha = 0.90f), Color.Black.copy(alpha = 0.08f))
        )
    }
    val inactiveText = if (dark) Color(0xFFE4E7EE) else Color(0xFF1E2430)

    LaunchedEffect(safeIndex, labels.size) {
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == safeIndex }
        if (item == null) {
            listState.animateScrollToItem(safeIndex)
        } else {
            val pad = 16
            val start = info.viewportStartOffset + pad
            val end = info.viewportEndOffset - pad
            val delta = when {
                item.offset < start -> (item.offset - start).toFloat()
                item.offset + item.size > end -> (item.offset + item.size - end).toFloat()
                else -> 0f
            }
            if (delta != 0f) listState.animateScrollBy(delta)
        }
    }

    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(labels) { index, label ->
            val active = index == safeIndex
            val progress by animateFloatAsState(
                targetValue = if (active) 1f else 0f,
                animationSpec = tween(240, easing = FastOutSlowInEasing),
                label = "stripPill"
            )
            val ink = lerp(inactiveText, Color.White, progress)
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .wrapContentWidth()
                    .clip(CircleShape)
                    .background(inactiveFill, CircleShape)
                    .border(0.75.dp, inactiveBorder, CircleShape)
                    .clickable {
                        if (!active) {
                            host.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            change(index)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = progress }
                        .background(activeBrush, CircleShape)
                        .drawWithContent {
                            drawContent()
                            val stroke = 1.dp.toPx()
                            val radius = size.height / 2f
                            drawRoundRect(
                                brush = activeRim,
                                cornerRadius = CornerRadius(radius, radius),
                                style = Stroke(width = stroke)
                            )
                        }
                )
                Text(
                    text = label,
                    color = ink,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable fun Adjust(title: String, value: Int, range: IntRange, suffix: String=tr(R.string.lab_ms), change: (Int) -> Unit) {
    Column(Modifier.padding(horizontal=20.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(title,modifier=Modifier.weight(1f),fontSize=16.sp)
            Text("$value$suffix",color=MiuixTheme.colorScheme.primaryVariant,fontSize=15.sp)
        }
        Slider(colors=SliderDefaults.sliderColors(foregroundColor=MiuixTheme.colorScheme.primaryVariant),value=value.toFloat(),onValueChange={ change(it.toInt()) },modifier=Modifier.fillMaxWidth(),
            valueRange=range.first.toFloat()..range.last.toFloat())
    }
}
@Composable fun Home(go: (Page) -> Unit) {
    val model=app
    val c=model.config
    val missing=listOfNotNull(
        if(model.overlay==null) tr(R.string.lab_enable_the_capsule_service_in_accessibility) else null,
        if(model.listener==null) tr(R.string.lab_allow_notification_access) else null
    )
    var preview by remember { mutableIntStateOf(0) }
    if(c.enabled && missing.isNotEmpty()) {
        val dark=isSystemInDarkTheme()
        val warnColor=if(dark) Color(0xffff6b6b) else Color(0xffc81e1e)
        val warnBg=if(dark) Color(0xff3a1719) else Color(0xffffecec)
        val warnBorder=warnColor.copy(alpha=if(dark) .45f else .30f)
        Row(Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(warnBg)
            .border(1.dp,warnBorder,RoundedCornerShape(22.dp))
            .clickable { go(Page.ACCESS) }
            .padding(horizontal=18.dp,vertical=14.dp),
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Badge(Mark.SHIELD,0xffe53935)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(if(model.overlay==null) tr(R.string.lab_island_isn_t_running) else tr(R.string.lab_check_system_permissions),color=warnColor,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                Text(missing.joinToString(" "),
                    color=warnColor.copy(alpha=.88f),fontSize=13.sp)
            }
            Symbol(Mark.NEXT,warnColor,18.dp)
        }
    }
    Compatibility()
    PreviewCapsule(if (preview==0) 0 else 2,preview) { preview++ }
    Group {
        SwitchPreference(checked=c.enabled,onCheckedChange={
            model.set("enabled",it)
            if(it && (model.overlay==null || model.listener==null)) go(Page.ACCESS)
        },title=tr(R.string.lab_show_island),summary=if (!c.enabled) tr(R.string.lab_off) else model.overlay?.status ?: tr(R.string.lab_accessibility_needed))
        ArrowPreference(title=tr(R.string.lab_system_permissions),
            summary=listOfNotNull(if(model.overlay==null) tr(R.string.lab_capsule) else null,if(model.listener==null) tr(R.string.lab_events) else null)
                .joinToString(" · ").ifEmpty { tr(R.string.lab_services_connected) },
            startAction={ Badge(Mark.SHIELD,0xff16b77a) },onClick={go(Page.ACCESS)})
    }
    Lead(tr(R.string.lab_setup))
    Group {
        ArrowPreference(title=tr(R.string.lab_events_animations),summary=tr(R.string.lab_cards_animations_position),startAction={Badge(Mark.BELL,0xffff365f)},onClick={go(Page.EVENTS)})
        ArrowPreference(title=tr(R.string.lab_island_panel),summary=tr(R.string.lab_apps_widgets_windows_style),startAction={Badge(Mark.APPS,0xff9754f9)},onClick={go(Page.APPS)})
        SwitchPreference(checked=c.b("landscape",true),onCheckedChange={model.set("landscape",it)},
            title=tr(R.string.lab_show_in_landscape),summary=tr(R.string.lab_keep_the_island_near_the_camera_when))
    }
    Hint(tr(R.string.lab_on_lock_screen_and_aod_a_touch))
    Group {
        ArrowPreference(title=tr(R.string.lab_about),summary="Xindor · EVK Studio",startAction={Badge(Mark.APPS,0xff267af7)},onClick={go(Page.ABOUT)})
    }
}
@Composable fun Access() {
    val model = app
    val context = LocalContext.current
    val bt = android.Manifest.permission.BLUETOOTH_CONNECT
    var granted by remember { mutableStateOf(context.checkSelfPermission(bt)==android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted=it }
    fun open(action: String) {
        runCatching { context.startActivity(Intent(action)) }.onFailure {
            Toast.makeText(context,tr(R.string.lab_open_this_section_manually_in_system_settings),Toast.LENGTH_LONG).show()
        }
    }
    fun details()=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,("package:"+context.packageName).toUri())
    fun launch(vararg options:Intent) {
        for(intent in options) if(runCatching {context.startActivity(intent)}.isSuccess) return
        open(Settings.ACTION_SETTINGS)
    }
    Hint(tr(R.string.lab_for_background_operation_enable_autostart_and_set))
    Group {
        ArrowPreference(title=tr(R.string.lab_xiaomi_autostart),summary=tr(R.string.lab_allow_island_lab_to_run_in_the),
            startAction={Badge(Mark.MOTION,0xff2494ff)},onClick={
                launch(Intent().setClassName("com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"),details())
            })
        ArrowPreference(title=tr(R.string.lab_xiaomi_battery_saver),summary=tr(R.string.lab_battery_no_restrictions),
            startAction={Badge(Mark.POWER,0xff29b886)},
            onClick={launch(Intent().setClassName("com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                .putExtra("package_name",context.packageName).putExtra("package_label","Island Lab"),details())})
    }
    Lead(tr(R.string.lab_event_detection))
    Group {
        ArrowPreference(title=tr(R.string.lab_accessibility),summary=if(model.overlay!=null)tr(R.string.lab_connected_152) else tr(R.string.lab_open_settings),
            startAction={Badge(Mark.ACCESS,0xff2184ff)},onClick={open(Settings.ACTION_ACCESSIBILITY_SETTINGS)})
    }
    Hint(tr(R.string.lab_shows_the_island_over_apps_doesn_t))
    Group {
        ArrowPreference(title=tr(R.string.lab_notification_access),summary=if(model.listener!=null)tr(R.string.lab_connected_152) else tr(R.string.lab_for_music_and_live_events),
            startAction={Badge(Mark.BELL,0xfffa3457)},onClick={open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)})
    }
    Hint(tr(R.string.lab_android_provides_notifications_and_media_sessions_we))
    Group {
        ArrowPreference(title=tr(R.string.lab_nearby_devices),summary=if(granted)tr(R.string.lab_access_granted) else tr(R.string.lab_optional_for_bluetooth_audio),
            startAction={Badge(Mark.BLUETOOTH,0xff236bff)},onClick={
                if (!granted) permission.launch(bt) else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    ("package:"+context.packageName).toUri()))
            })
    }
    Hint(tr(R.string.lab_the_main_toggle_stops_processing_revoke_permissions))
}
