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
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.*
import studio.evk.islandlab.windowui.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.preference.*
import top.yukonga.miuix.kmp.theme.*

import top.yukonga.miuix.kmp.blur.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign

@Composable fun PreviewCapsule(mode: Int=0, replay: Int=0, change: (() -> Unit)?=null) {
    val c=app.config
    var state by remember { mutableIntStateOf(0) }
    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(mode,replay) {
        dismissed=false
        val restarting=state!=0
        state=0
        if(restarting) delay(110)
        when(mode) {
            1 -> { state=1; delay(c.outMs+750L+c.waitMs); state=0 }
            2 -> { state=2; delay(1600L+c.panelMs); state=0 }
            3 -> { state=3; delay(c.headsetMs.toLong()); state=0 }
        }
    }
    val open=state==2 && !dismissed
    val hidden=state==1
    val card=state==3
    val ms=when {
        hidden -> c.outMs
        open -> c.panelMs
        mode==2 -> closeDuration(c.panelMs)
        else -> c.inMs
    }
    val reveal by animateFloatAsState(if(open) 1f else 0f,tween(ms,easing=Easing {
        if(open) revealProgress(it*1.07f) else revealProgress(it*1.18f)
    }),label=tr(R.string.lab_panel_icons))
    val curve=remember(c.curve,hidden,mode,open) {
        val interpolator=if(hidden) android.view.animation.AccelerateInterpolator() else if(mode==2 && !open && c.curve==2) morphCurve(1)
            else if(mode==2 || mode==3) morphCurve(c.curve) else easing(c.curve)
        Easing { interpolator.getInterpolation(it) }
    }
    val width by animateDpAsState(when {open -> 278.dp; card -> c.headsetWidth.dp; hidden -> 15.dp; else -> c.width.dp},tween(ms,easing=curve))
    val height by animateDpAsState(when {open -> 118.dp; hidden -> 15.dp; else -> c.height.dp},tween(ms,easing=curve))
    val previewBackground=rememberLayerBackdrop()
    val pane=RoundedCornerShape(30.dp)
    val extent=((height.value-c.height)/(118f-c.height)).coerceIn(0f,1f)
    val strength=if(mode!=2) 0f else if(open) extent else extent*extent
    val blur=c.glass && c.blur>0 && strength>.01f
    Box(Modifier.fillMaxWidth().height(174.dp).clip(RoundedCornerShape(26.dp))
        .then(if(change!=null) Modifier.clickable { if(open) { dismissed=true; state=0 } else change() } else Modifier)) {
        Box(Modifier.fillMaxSize().layerBackdrop(previewBackground)
            .background(Brush.linearGradient(listOf(Color(0xffc7f0ff),Color(0xff94baff),Color(0xff5963f1))))) {
            Canvas(Modifier.fillMaxSize()) {
                val w=size.width
                val h=size.height
                val arc=Path().apply {
                    moveTo(-w*.1f,h*1.15f)
                    cubicTo(w*.48f,h*1.17f,w*.63f,h*.21f,w*1.05f,h*.29f)
                    lineTo(w*1.05f,h*1.3f); close()
                }
                drawPath(arc,Brush.linearGradient(listOf(Color(0xffe2ffff),Color(0xff52c6fd),Color(0xff3c62ed))))
                drawPath(arc,Color.White.copy(.52f),style=Stroke(1.4.dp.toPx()))
                drawCircle(Brush.radialGradient(listOf(Color(0xffb9ebff),Color(0x00a9baff)),Offset(w*.32f,h*1.55f),h),
                    h,Offset(w*.32f,h*1.55f))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=24.dp).padding(top=21.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text(remember(replay){java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))},
                    fontSize=14.sp,color=Color(0xff111733),fontWeight=FontWeight.SemiBold)
                Canvas(Modifier.size(60.dp,14.dp)) {
                    val ink=Color(0xff111733)
                    val r=androidx.compose.ui.geometry.CornerRadius(1.dp.toPx())
                    for(i in 0..3) drawRoundRect(ink,Offset((i*3.7f).dp.toPx(),(9-i*2).dp.toPx()),
                        Size(2.6.dp.toPx(),(4+i*2).dp.toPx()),r)
                    for(d in listOf(5,9,13)) drawArc(ink,226f,88f,false,
                        Offset((26-d).dp.toPx(),(15-d).dp.toPx()),Size((2*d).dp.toPx(),(2*d).dp.toPx()),
                        style=Stroke(2.2.dp.toPx(),cap=StrokeCap.Round))
                    drawCircle(ink,1.4.dp.toPx(),Offset(26.dp.toPx(),12.dp.toPx()))
                    drawRoundRect(ink,Offset(39.dp.toPx(),2.dp.toPx()),Size(19.dp.toPx(),11.dp.toPx()),
                        androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),style=Stroke(1.dp.toPx()))
                    drawRoundRect(ink,Offset(40.5.dp.toPx(),3.5.dp.toPx()),Size(12.dp.toPx(),8.dp.toPx()),r)
                    drawRoundRect(ink,Offset(59.dp.toPx(),5.5.dp.toPx()),Size(1.dp.toPx(),4.dp.toPx()),r)
                }
            }
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top=13.dp).size(width,height)
            .clip(pane)
            .then(if(blur) Modifier.textureBlur(previewBackground,pane,blurRadius=c.blur*strength,noiseCoefficient=0f) else Modifier)
            .then(if(mode==2) Modifier.panelSurface(c,30f,strength,blur) else Modifier.background(Color.Black)),
            contentAlignment=Alignment.Center) {
            if(open || reveal>0f) Column(modifier=Modifier.requiredWidth(248.dp).wrapContentHeight(unbounded=true).graphicsLayer {
                alpha=reveal
                scaleX=.89f+.11f*reveal
                scaleY=scaleX
                translationY=(reveal-1f)*17.dp.toPx()

            },horizontalAlignment=Alignment.CenterHorizontally) {
                Row(horizontalArrangement=Arrangement.spacedBy(17.dp)) {
                    Badge(Mark.MUSIC,0xffff2851); Badge(Mark.WATCH,0xfffa9821)
                    Badge(Mark.APPS,0xff8073ff); Badge(Mark.WINDOW,0xff1a83ff)
                }
                Spacer(Modifier.height(9.dp))
                Box(Modifier.width(248.dp).height(43.dp).background(
                    Brush.linearGradient(listOf(Color(0xff222c42),Color(0xff141621))),
                    RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center) {
                    Symbol(Mark.LIVE,Color(0xff85adff),24.dp)
                }
            }
            if(card) androidx.compose.ui.viewinterop.AndroidView(
                factory={ BudsView(it).apply { setStyle(c.headsetDefaultShape,c.headsetDefaultColor) } },
                update={ it.setStyle(c.headsetDefaultShape,c.headsetDefaultColor) },
                modifier=Modifier.fillMaxSize().graphicsLayer {
                    alpha=(if(c.headsetWidth==c.width) 1f else (width.value-c.width)/(c.headsetWidth-c.width).toFloat()).coerceIn(0f,1f)
                })
        }
        if (state==0) Text(if(mode==0)tr(R.string.lab_tap_to_expand) else tr(R.string.lab_replay_animation),
            modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=18.dp),color=Color.White,fontWeight=FontWeight.Medium,fontSize=14.sp)
    }
}

@Composable fun AnimationLab() = Rules()

private fun eventIconColor(kind: Kind): Long = when (kind) {
    Kind.MUSIC, Kind.RECORD, Kind.VOICE -> 0xfffa3159
    Kind.TIMER, Kind.WATCH, Kind.POWER, Kind.ALARM -> 0xffff9517
    Kind.CALL, Kind.DOWNLOAD -> 0xff16bb7e
    Kind.CODEX, Kind.LIVE -> 0xff7773ed
    else -> 0xff1583ff
}

private fun powerModeLabel(mode: Int): String = when (mode.coerceIn(0, 3)) {
    1 -> tr(R.string.lab_normal)
    2 -> tr(R.string.lab_fast)
    3 -> "MAX"
    else -> tr(R.string.lab_auto)
}

private fun defaultWaitFor(kind: Kind, c: Options): Int =
    when(kind) { Kind.POWER,Kind.TORCH,Kind.SILENT -> 0; Kind.MUSIC -> minOf(90,c.waitMs); else -> c.waitMs }

private fun hasCustomEventAnim(kind: Kind, c: Options): Boolean =
    c.i("in.${kind.name}", c.inMs) != c.inMs ||
        c.i("out.${kind.name}", c.outMs) != c.outMs ||
        c.i("wait.${kind.name}", defaultWaitFor(kind, c)) != defaultWaitFor(kind, c)

@Composable private fun EventRow(kind: Kind, expanded: Boolean, onToggle: () -> Unit) {
    val model = app
    val c = model.config
    var morePower by rememberSaveable { mutableStateOf(false) }
    val summary = when (kind) {
        Kind.CALL -> {
            val active = c.b("callActive", true)
            val incoming = c.b("callIncoming", true)
            when {
                active && incoming -> tr(R.string.lab_active_incoming)
                active -> tr(R.string.lab_active_only)
                incoming -> tr(R.string.lab_incoming_only)
                else -> tr(R.string.lab_off_205)
            }
        }
        Kind.POWER -> powerModeLabel(c.chargeMode)
        Kind.HEADSET -> if (c.b("enabled.${kind.name}", true)) {
            val count = model.headsetProfiles.size
            if (count > 0) tr(R.string.lab_on_ms_devices, c.headsetMs, count) else tr(R.string.lab_on_ms, c.headsetMs)
        } else tr(R.string.lab_off_205)
        Kind.TORCH -> tr(R.string.lab_delay_ms, c.torchMs)
        Kind.SILENT -> tr(R.string.lab_ms_251, c.pulseMs)
        else -> if (kind.supportsCard) {
            if (c.b("enabled.${kind.name}", true)) tr(R.string.lab_on) else tr(R.string.lab_off_205)
        } else if (hasCustomEventAnim(kind, c)) tr(R.string.lab_custom_animation) else tr(R.string.lab_default)
    }
    ArrowPreference(
        title = kind.title,
        summary = summary,
        startAction = { Badge(kind.icon, eventIconColor(kind)) },
        onClick = onToggle
    )
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(tween(390,easing=FastOutSlowInEasing),expandFrom=Alignment.Top) + fadeIn(tween(290,45)),
        exit = shrinkVertically(tween(295,easing=FastOutSlowInEasing),shrinkTowards=Alignment.Top) + fadeOut(tween(195))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (kind.supportsCard) {
                Adjust(tr(R.string.lab_capsule_width), c.cardWidth(kind),128..260," dp") { model.set("cardWidth.${kind.name}",it) }
            }
            if (kind == Kind.CALL) {
                SwitchPreference(
                    checked = c.b("callActive", true),
                    onCheckedChange = { model.set("callActive", it) },
                    title = tr(R.string.lab_active_calls)
                )
                SwitchPreference(
                    checked = c.b("callIncoming", true),
                    onCheckedChange = { model.set("callIncoming", it) },
                    title = tr(R.string.lab_incoming_calls)
                )
            } else if (kind.supportsCard) {
                SwitchPreference(
                    checked = c.b("enabled.${kind.name}", true),
                    onCheckedChange = { model.set("enabled.${kind.name}", it) },
                    title = tr(R.string.lab_show_card)
                )
            }
            if (kind == Kind.HEADSET) {
                Adjust(tr(R.string.lab_duration), c.headsetMs, 1500..15000) { model.set("headset", it) }
                HeadsetProfileSettings()
            }
            if (kind == Kind.TORCH) {
                Adjust(tr(R.string.lab_flashlight_delay), c.torchMs, 0..500) { model.set("torchStart", it) }
            }
            if (kind == Kind.SILENT) {
                Adjust(tr(R.string.lab_sound_silent), c.pulseMs, 400..7000) { model.set("pulse", it) }
            }
            if (kind == Kind.POWER) {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Strip(listOf(tr(R.string.lab_auto), tr(R.string.lab_normal), tr(R.string.lab_fast), "MAX"), c.chargeMode) {
                        model.set("chargeMode", it)
                    }
                    AnimatedVisibility(
                        visible = c.chargeMode == 0,
                        enter = expandVertically(tween(390,easing=FastOutSlowInEasing),expandFrom=Alignment.Top) + fadeIn(tween(290,45)),
                        exit = shrinkVertically(tween(295,easing=FastOutSlowInEasing),shrinkTowards=Alignment.Top) + fadeOut(tween(195))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                tr(R.string.lab_if_wattage_is_unknown),
                                modifier = Modifier.padding(horizontal = 8.dp),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 14.sp
                            )
                            val fallback = c.i("chargeFallback", 1).coerceIn(1, 3)
                            Strip(listOf(tr(R.string.lab_normal), tr(R.string.lab_fast), "MAX"), fallback - 1) {
                                model.set("chargeFallback", it + 1)
                            }
                        }
                    }
                }
                Hint(tr(R.string.lab_auto_estimates_wattage_from_android_data_if))
                ArrowPreference(
                    title = tr(R.string.lab_more_settings),
                    summary = if (morePower) tr(R.string.lab_hide_charging_durations) else tr(R.string.lab_charging_mode_durations),
                    onClick = { morePower = !morePower }
                )
                AnimatedVisibility(
                    visible = morePower,
                    enter = expandVertically(tween(390,easing=FastOutSlowInEasing),expandFrom=Alignment.Top) + fadeIn(tween(290,45)),
                    exit = shrinkVertically(tween(295,easing=FastOutSlowInEasing),shrinkTowards=Alignment.Top) + fadeOut(tween(195))
                ) {
                    Column {
                        Adjust(tr(R.string.lab_normal), c.chargeMs, 2000..15000) { model.set("charge", it) }
                        Adjust(tr(R.string.lab_fast), c.fastMs, 2000..15000) { model.set("fastCharge", it) }
                        Adjust("MAX", c.maxMs, 2000..15000) { model.set("maxCharge", it) }
                    }
                }
            }
            if (kind == Kind.CODEX) Hint(tr(R.string.lab_only_while_codex_is_running_a_task))
            if (kind == Kind.ALARM) Hint(tr(R.string.lab_only_while_the_alarm_is_ringing))
            if (kind == Kind.HOTSPOT) Hint(tr(R.string.lab_from_hotspot_notification_connected_device_count_is))
            if (kind==Kind.RECORD) {
                Lead(tr(R.string.record_tap))
                Box(Modifier.fillMaxWidth().padding(horizontal=14.dp)) {
                    Strip(listOf(tr(R.string.record_card),tr(R.string.record_panel),tr(R.string.record_original)),
                        c.i("recordTap",0)) { model.set("recordTap",it) }
                }
                Hint(tr(R.string.record_hint))
            }
            if (kind == Kind.RECORD) Hint(tr(R.string.lab_controls_the_on_screen_indicator_recording_capture))
            if (kind == Kind.MUSIC) Hint(tr(R.string.lab_pause_keeps_the_event_until_stopped_or))
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                    .height(0.5.dp).background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            )
            Text(
                tr(R.string.lab_event_animation),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            val inKey = "in.${kind.name}"
            val outKey = "out.${kind.name}"
            val waitKey = "wait.${kind.name}"
            val defaultWait = defaultWaitFor(kind, c)
            Adjust(tr(R.string.lab_enter), c.i(inKey, c.inMs), 0..1200) { model.set(inKey, it) }
            Adjust(tr(R.string.lab_exit), c.i(outKey, c.outMs), 0..600) { model.set(outKey, it) }
            Adjust(tr(R.string.lab_before_return), c.i(waitKey, defaultWait), 0..2000) { model.set(waitKey, it) }
        }
    }
}

@Composable fun Rules() {
    val model=app
    val c=model.config
    var current by rememberSaveable { mutableStateOf<Kind?>(null) }
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var replay by remember { mutableIntStateOf(0) }
    val ownKinds = remember { Kind.entries.filter { it.supportsCard } }
    val xiaomiKinds = remember { Kind.entries.filterNot { it.supportsCard } }
    PreviewCapsule(mode,replay) { replay++ }
    Strip(listOf(tr(R.string.lab_yield),tr(R.string.lab_expand),tr(R.string.lab_earbuds)),mode-1){mode=it+1; replay++}
    Hint(when(mode) {
        1 -> tr(R.string.lab_tests_hiding_and_returning_after_a_system)
        2 -> tr(R.string.lab_how_the_panel_expands_on_hold_or)
        else -> tr(R.string.lab_a_spinning_ring_with_a_check_means)
    })
    Lead(tr(R.string.lab_custom_279))
    Group {
        for(kind in ownKinds) {
            EventRow(kind, current == kind) { current = if (current == kind) null else kind }
        }
    }
    Lead("Xiaomi")
    Group {
        for(kind in xiaomiKinds) {
            EventRow(kind, current == kind) { current = if (current == kind) null else kind }
        }
    }
    Hint(tr(R.string.lab_calls_clock_codex_recording_and_downloads_depend))
    Lead(tr(R.string.lab_global_animation))
    Strip(listOf(tr(R.string.lab_linear),tr(R.string.lab_smooth),tr(R.string.lab_spring)),c.curve){model.set("curve",it); replay++}
    Group {
        Adjust(tr(R.string.lab_enter),c.inMs,0..1200){model.set("in",it)}
        Adjust(tr(R.string.lab_exit),c.outMs,0..600){model.set("out",it)}
        Adjust(tr(R.string.lab_before_return),c.waitMs,0..2000){model.set("wait",it)}
    }
    Lead(tr(R.string.lab_camera_capsule))
    Group {
        Adjust(tr(R.string.lab_length),c.width,48..180," dp"){model.set("width",it)}
        Adjust(tr(R.string.lab_thickness),c.height,18..52," dp"){model.set("height",it)}
        Adjust(tr(R.string.lab_edge_offset),c.i("offset",0),-20..60," dp"){model.set("offset",it)}
        Adjust(tr(R.string.lab_along_edge),c.i("xOffset",0),-90..90," dp"){model.set("xOffset",it)}
    }
    Hint(tr(R.string.lab_offsets_apply_to_the_on_screen_island))
    Action(tr(R.string.lab_reset_animation_size),secondary=true) {
        mapOf(
            "width" to 94,"height" to 32,"offset" to 0,"xOffset" to 0,
            "in" to 410,"out" to 185,"wait" to 280,
            "charge" to 4300,"fastCharge" to 4600,"maxCharge" to 5500,
            "chargeMode" to 0,"chargeFallback" to 1,
            "torchStart" to 100,"headset" to 5000,"curve" to 2,"pulse" to 1700
        ).forEach { (k,v) -> model.set(k,v) }
        for (kind in Kind.entries) {
            val inKey = "in.${kind.name}"
            val outKey = "out.${kind.name}"
            val waitKey = "wait.${kind.name}"
            val defaultWait = defaultWaitFor(kind,Options())
            if ("cardWidth.${kind.name}" in model.config.data) model.set("cardWidth.${kind.name}",Options().cardWidth(kind))
            if (inKey in model.config.data) model.set(inKey, 410)
            if (outKey in model.config.data) model.set(outKey, 185)
            if (waitKey in model.config.data) model.set(waitKey, defaultWait)
        }
        replay++
    }
}
