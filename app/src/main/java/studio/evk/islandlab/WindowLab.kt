package studio.evk.islandlab

import androidx.compose.foundation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.basic.Close
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.selection.selectable
import top.yukonga.miuix.kmp.basic.InputField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val appIcons=android.util.LruCache<String,ImageBitmap>(72)

@Composable fun AppIcon(id:String, label:String, size:Int=40) {
    val context=LocalContext.current.applicationContext
    val bitmap by produceState(appIcons.get(id),id) {
        value=appIcons.get(id)
        if(value==null) value=withContext(Dispatchers.IO) {
            runCatching {
                val component=android.content.ComponentName.unflattenFromString(id) ?: return@runCatching null
                context.packageManager.getActivityIcon(component).toBitmap(128,128).asImageBitmap()
                    .also { appIcons.put(id,it) }
            }.getOrNull()
        }
    }
    val icon=bitmap
    if(icon!=null) Image(icon,label,Modifier.size(size.dp))
    else Box(Modifier.size(size.dp).background(MiuixTheme.colorScheme.onSurface.copy(.06f),
        RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
        Symbol(Mark.APPS,MiuixTheme.colorScheme.onSurfaceVariantSummary,19.dp)
    }
}

@Composable fun SettingsSearch(query:String,label:String,modifier:Modifier=Modifier,change:(String)->Unit) {
    val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val colors=MiuixTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val idle=!focused && query.isEmpty()
    Box(modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
        InputField(query=query,onQueryChange=change,onSearch={keyboard?.hide()},
            expanded=focused,onExpandedChange={focused=it},label="",
            modifier=Modifier.fillMaxWidth(),
            leadingIcon={
                Box(Modifier.padding(start=14.dp,end=8.dp),contentAlignment=Alignment.Center) {
                    if(!idle) Icon(MiuixIcons.Basic.Search,null,Modifier.size(20.dp),tint=colors.onSurfaceVariantSummary)
                }
            },
            trailingIcon={
                if(query.isNotEmpty()) Box(Modifier.padding(end=6.dp).size(38.dp).clip(CircleShape).clickable {change("")},
                    contentAlignment=Alignment.Center) {
                    Icon(MiuixIcons.Basic.Close,tr(R.string.lab_clear),Modifier.size(18.dp),tint=colors.onSurfaceVariantSummary)
                }
            })
        if(idle) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Icon(MiuixIcons.Basic.Search,null,Modifier.size(18.dp),tint=colors.onSurfaceVariantSummary)
            Text(label,fontSize=16.sp,color=colors.onSurfaceVariantSummary)
        }
    }
}

@Composable fun Applications(pick:Boolean,targets:List<Target>?,state:LazyListState,
    header:@Composable ()->Unit,choose:(String)->Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val model=app
    val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val favorites=model.config.favorites
    val colors=MiuixTheme.colorScheme
    val view=LocalView.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var selectedKey by rememberSaveable { mutableStateOf("") }
    var panelReplay by remember { mutableIntStateOf(0) }
    val c=model.config
    val context=LocalContext.current
    val byId=remember(targets){ targets.orEmpty().associateBy { it.id } }
    val matches=remember(targets,text) {
        val query=text.trim()
        targets.orEmpty().filter { it.name.contains(query,true) || it.id.contains(query,true) }
    }
    fun toggle(id:String) {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        val grid=model.config.grid
        val changed=if(id in favorites) grid.remove(id) else grid.add(id,page=page)
        model.layout(changed)
        selectedKey=changed.find(id)?.key.orEmpty()
        page=changed.find(id)?.page ?: page.coerceAtMost(changed.pages-1)
    }
    LazyColumn(Modifier.fillMaxSize(),state=state) {
        item("title") { header() }
        if(!pick) {
            item("panelSettings") {
                Column(verticalArrangement=Arrangement.spacedBy(12.dp),modifier=Modifier.padding(bottom=6.dp)) {
                    PreviewCapsule(2,panelReplay) { panelReplay++ }
                    Group {
                        SwitchPreference(checked=c.expand,onCheckedChange={model.set("expand",it)},
                            title=tr(R.string.lab_island_expansion),summary=tr(R.string.lab_tap_hold_or_swipe_down))
                        Adjust(tr(R.string.lab_expand_344),c.panelMs,0..1200) { model.set("panel",it) }
                        ArrowPreference(title=tr(R.string.lab_windows),summary=tr(R.string.lab_window_size_recenter),
                            startAction={ Badge(Mark.WINDOW,0xffff9320) },
                            onClick={ choose(c.s("lastTarget",favorites.firstOrNull().orEmpty())) })
                    }
                }
            }
            item("panel") {
                GridEditor(page,{page=it},selectedKey,{selectedKey=it},byId,choose)
            }
            item("widget") { WidgetPicker(page) { page=it.page; selectedKey=it.key } }
            item("appearance") { Appearance() }
        }
        item("search") {
            SettingsSearch(text,tr(R.string.lab_search_apps),Modifier.padding(vertical=14.dp)) { text=it }
        }
        if(matches.isEmpty()) item("empty") {
            Box(Modifier.fillMaxWidth().padding(vertical=32.dp),contentAlignment=Alignment.Center) {
                Text(if(targets==null) tr(R.string.lab_loading) else tr(R.string.lab_no_matches),
                    color=colors.onSurfaceVariantSummary,fontSize=14.sp,textAlign=TextAlign.Center)
            }
        }
        itemsIndexed(matches,key={_,t->t.id}) { index,t ->
            val has=t.id in favorites
            val top=if(index==0) 22.dp else 0.dp
            val bottom=if(index==matches.lastIndex) 22.dp else 0.dp
            val shape=RoundedCornerShape(top,top,bottom,bottom)
            Row(Modifier.animateItem().fillMaxWidth().clip(shape).background(colors.surfaceContainer)
                .clickable { if(pick) choose(t.id) else toggle(t.id) }
                .padding(horizontal=16.dp,vertical=9.dp).heightIn(min=48.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                AppIcon(t.id,t.name)
                Text(t.name,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,
                    fontSize=17.sp,fontWeight=FontWeight.Medium,color=colors.onSurface)
                if(pick) Symbol(Mark.NEXT,colors.onSurfaceVariantActions,18.dp)
                else {
                    if(has) Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel=tr(R.string.lab_choose_window)) { choose(t.id) },
                        contentAlignment=Alignment.Center) { Symbol(Mark.WINDOW,colors.primaryVariant,22.dp) }
                    val check by animateFloatAsState(if(has) 1f else 0f,spring(.72f,520f),label=tr(R.string.lab_select))
                    Box(Modifier.size(25.dp).semantics { selected=has }
                        .border(1.6.dp,lerp(colors.onSurfaceVariantActions,colors.primary,check.coerceIn(0f,1f)),CircleShape)
                        .background(colors.primary.copy(alpha=check.coerceIn(0f,1f)),CircleShape),
                        contentAlignment=Alignment.Center) {
                        Box(Modifier.graphicsLayer { scaleX=check;scaleY=check }) { Symbol(Mark.CHECK,Color.White,17.dp) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()+24.dp)) }
    }
}

@Composable fun Windows(id: String, targets: List<Target>?, pick: () -> Unit) {
    val model=app
    val context=LocalContext.current
    val key="launch.$id"
    val target=targets?.firstOrNull { it.id==id }
    val saved=WindowSize.saved(model.config.s(key))
    var size by rememberSaveable(id) { mutableStateOf(saved ?: WindowSize.PHONE) }
    var message by rememberSaveable(id) { mutableStateOf("") }
    val available=context.floatingLauncher()!=null
    Group {
        ArrowPreference(title=target?.name ?: tr(R.string.lab_choose_app_350),
            summary=if (target==null) null else tr(R.string.lab_change_app),
            startAction={
                if(target!=null) AppIcon(id,target.name)
                else Badge(Mark.ADD,0xff2286ff)
            },onClick=pick)
    }
    val canLaunch=available || size==WindowSize.APP
    if(!available) Hint(tr(R.string.lab_floating_window_service_unavailable_choose_open_as))
    Lead(tr(R.string.lab_window_size))
    val colors=MiuixTheme.colorScheme
    Group {
        WindowSize.entries.forEach { option ->
            Row(Modifier.fillMaxWidth().selectable(selected=option==size,
                role=androidx.compose.ui.semantics.Role.RadioButton,onClick={size=option;message=""})
                .padding(horizontal=20.dp,vertical=17.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(option.label,fontSize=17.sp,modifier=Modifier.weight(1f),
                    color=if(option==size) colors.primaryVariant else colors.onSurface)
                if(option==size) Symbol(Mark.CHECK,colors.primaryVariant,22.dp)
            }
        }
    }
    Action(if(size==WindowSize.APP) tr(R.string.lab_open_app) else tr(R.string.lab_open_window),enabled=target!=null && canLaunch) {
        message=context.launchTarget(id,size)
    }
    if(target!=null) {
        val favorites=model.config.favorites
        val configured=id in favorites && (saved ?: WindowSize.PHONE)==size
        Action(if(configured) tr(R.string.lab_saved_for_panel) else tr(R.string.lab_save_for_panel),
            secondary=true,enabled=canLaunch && !configured) {
            model.set(key,size.name)
            if(id !in favorites) model.layout(model.config.grid.add(id))
            message=""
        }
        if(saved!=null) Action(tr(R.string.lab_reset_size),secondary=true) {
            model.set(key,"")
            size=WindowSize.PHONE
            message=tr(R.string.lab_large_selected)
        }
    }
    if(message.isNotBlank()) Hint(message)
    if (target!=null) {
        Group {
            ArrowPreference(title=tr(R.string.lab_recenter_window),summary=tr(R.string.lab_ask_android_for_a_new_window_within),
                startAction={Badge(Mark.WINDOW,0xff2977ff)}, onClick={ message=context.recoverWindow(id) })
        }
    }
}
