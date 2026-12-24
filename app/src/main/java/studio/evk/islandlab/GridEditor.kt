package studio.evk.islandlab

import android.appwidget.AppWidgetManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable private fun rememberTileLabel(t:Tile,targets:Map<String,Target>):String {
    val model=app
    return remember(t.key,targets) {
        when {
            t.key==DRAWER -> tr(R.string.lab_all_apps)
            t.photo!=null -> tr(R.string.lab_photo)
            t.tool!=null -> toolLabel(t.key)
            t.app -> targets[t.key]?.name.orEmpty()
            else -> runCatching { AppWidgetManager.getInstance(model).getAppWidgetInfo(t.widget!!)
                ?.loadLabel(model.packageManager) }.getOrNull() ?: tr(R.string.lab_widget)
        }
    }
}

@Composable private fun GridTileContent(t:Tile,info:String,w:Dp,h:Dp,c:Options) {
    val photoId=t.photo
    if(!t.singleCell && photoId!=null) {
        PhotoTileImage(photoId,Modifier.fillMaxSize())
        return
    }
    if(!t.singleCell && t.tool!=null) {
        TilePreview(t.key,Modifier.fillMaxSize())
        return
    }
    Column(horizontalAlignment=Alignment.CenterHorizontally) {
        val side=panelIconSide(false,c.labels,c.iconScale,
            minOf(w.value.toInt()-8,h.value.toInt()-if(c.labels) 23 else 8))
        if(t.app) AppIcon(t.key,info,side)
        else if(t.key==DRAWER) Symbol(Mark.APPS,Color.White,side.dp)
        else if(photoId!=null) PhotoTileImage(photoId,Modifier.size(side.dp).clip(RoundedCornerShape(26)))
        else if(t.tool!=null) TilePreview(t.key,Modifier.size(side.dp))
        else if(t.singleCell) Box(Modifier.size(side.dp)) { GridWidgetImage(requireNotNull(t.widget),info,side) }
        else GridWidgetImage(requireNotNull(t.widget),info,if(t.h>1) 58 else 26)
        if(c.labels || t.widget!=null && !t.singleCell) Text(info,color=Color.White,fontSize=10.sp,maxLines=1,
            overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(horizontal=3.dp))
        if(t.widget!=null && t.h>1) Text("${t.w} × ${t.h}",color=Color.White.copy(.66f),fontSize=12.sp)
    }
}

@Composable fun GridEditor(page:Int,navigate:(Int)->Unit,selected:String,select:(String)->Unit,
                           targets:Map<String,Target>,choose:(String)->Unit) {
    val model=app
    val c=model.config
    val grid=c.grid
    val tile=grid.find(selected)?.takeIf { it.page==page }
    val shape=RoundedCornerShape(24.dp)
    val accent=MiuixTheme.colorScheme.primary
    val view=LocalView.current
    val density=LocalDensity.current
    val scope=rememberCoroutineScope()
    var replacePhotoId by rememberSaveable { mutableStateOf("") }
    var replacingPhoto by remember { mutableStateOf(false) }
    val replacePicker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id=replacePhotoId
        replacePhotoId=""
        if(uri==null || !id.isSafePhotoId() || replacingPhoto) return@rememberLauncherForActivityResult
        replacingPhoto=true
        scope.launch {
            try {
                val ok=withContext(Dispatchers.IO) { PhotoTiles.importFromUri(model,uri,id) }
                if(ok) PhotoTiles.markUpdated(id)
                else Toast.makeText(model,tr(R.string.lab_couldn_t_replace_photo),Toast.LENGTH_SHORT).show()
            } finally {
                replacingPhoto=false
            }
        }
    }
    var draggingTile by remember { mutableStateOf<Tile?>(null) }
    var dragPointer by remember { mutableStateOf(Offset.Zero) }
    var dragGrabOffset by remember { mutableStateOf(Offset.Zero) }
    var dragOriginPage by remember { mutableIntStateOf(0) }
    var latchedDir by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        onDispose {
            draggingTile=null
            latchedDir=0
        }
    }
    val currentGrid by rememberUpdatedState(grid)
    val currentPage by rememberUpdatedState(page)
    val currentNavigate by rememberUpdatedState(navigate)
    val currentSelect by rememberUpdatedState(select)
    fun place(moved:Tile) {
        val result=grid.place(moved)
        if(result==null) {
            Toast.makeText(model,tr(R.string.lab_not_enough_space_here),Toast.LENGTH_SHORT).show()
        } else {
            model.layout(result)
            navigate(moved.page)
        }
    }
    fun transfer(t:Tile,to:Int,x:Int?=null,y:Int?=null) {
        val result=grid.transfer(t.key,to,x,y)
        if(result==null) {
            Toast.makeText(model,tr(R.string.lab_no_free_space_of_that_size_on),Toast.LENGTH_SHORT).show()
        } else {
            model.layout(result)
            select("")
            navigate(to)
        }
    }
    fun remove(t:Tile) {
        val next=grid.remove(t.key)
        model.layout(next)
        t.widget?.let { model.widgetHost.deleteId(it) }
        t.photo?.let { id ->
            PhotoTiles.evict(id)
            scope.launch(Dispatchers.IO) { PhotoTiles.delete(model,id) }
        }
        select("")
        navigate(page.coerceAtMost(next.pages-1))
    }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.padding(vertical=12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).clickable(enabled=page>0) {select(""); navigate(page-1)},
                contentAlignment=Alignment.Center) { Symbol(Mark.BACK,if(page>0) accent else Color.Gray,22.dp) }
            Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                Text(if(page>=grid.pages) tr(R.string.lab_new_page) else tr(R.string.lab_page_of, page+1, grid.pages),fontSize=16.sp)
            }
            Box(Modifier.size(46.dp).clip(CircleShape).clickable(enabled=page<grid.pages) {select(""); navigate(page+1)},
                contentAlignment=Alignment.Center) {
                Symbol(if(page>=grid.pages-1) Mark.ADD else Mark.NEXT,if(page<grid.pages) accent else Color.Gray,22.dp)
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1.18f)) {
            Box(Modifier.matchParentSize().clip(shape).panelSurface(c,24f))
            BoxWithConstraints(Modifier.matchParentSize().padding(10.dp)) {
                val w=maxWidth/COLUMNS
                val h=maxHeight/ROWS
                val cellWPx=with(density) { w.toPx() }
                val cellHPx=with(density) { h.toPx() }
                val gridWPx=cellWPx*COLUMNS
                val edgePx=with(density) { 28.dp.toPx() }
                val currentCellW by rememberUpdatedState(cellWPx)
                val currentCellH by rememberUpdatedState(cellHPx)
                val cell=RoundedCornerShape(15.dp)
                val activeDrag=draggingTile
                val edgeDir=if(activeDrag==null || gridWPx<=0f) 0 else when {
                    dragPointer.x < edgePx -> -1
                    dragPointer.x > gridWPx - edgePx -> 1
                    else -> 0
                }
                LaunchedEffect(activeDrag?.key,edgeDir,page) {
                    if(activeDrag==null || edgeDir==0) {
                        latchedDir=0
                        return@LaunchedEffect
                    }
                    if(latchedDir==edgeDir) return@LaunchedEffect
                    val destination=currentPage+edgeDir
                    if(destination !in 0..currentGrid.pages) return@LaunchedEffect
                    delay(480L)
                    val live=draggingTile ?: return@LaunchedEffect
                    val liveDest=currentPage+edgeDir
                    if(live.key==activeDrag.key && liveDest in 0..currentGrid.pages && latchedDir!=edgeDir) {
                        latchedDir=edgeDir
                        currentNavigate(liveDest)
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                val floatTopLeft=dragPointer-dragGrabOffset
                val previewTarget=activeDrag?.let { active ->
                    val tx=(floatTopLeft.x/cellWPx).roundToInt().coerceIn(0,COLUMNS-active.w)
                    val ty=(floatTopLeft.y/cellHPx).roundToInt().coerceIn(0,ROWS-active.h)
                    val candidate=active.copy(page=page,x=tx,y=ty)
                    candidate to (grid.place(candidate)!=null)
                }
                Box(Modifier.matchParentSize().pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart={ start ->
                            val cw=currentCellW
                            val ch=currentCellH
                            if(cw<=0f || ch<=0f) return@detectDragGesturesAfterLongPress
                            val col=(start.x/cw).toInt().coerceIn(0,COLUMNS-1)
                            val row=(start.y/ch).toInt().coerceIn(0,ROWS-1)
                            val hit=currentGrid.tiles.firstOrNull {
                                it.page==currentPage && col in it.x until (it.x+it.w) && row in it.y until (it.y+it.h)
                            } ?: return@detectDragGesturesAfterLongPress
                            val origin=Offset(hit.x*cw,hit.y*ch)
                            dragOriginPage=currentPage
                            dragGrabOffset=start-origin
                            dragPointer=start
                            latchedDir=0
                            draggingTile=hit
                            currentSelect(hit.key)
                        },
                        onDragCancel={
                            val origin=dragOriginPage
                            draggingTile=null
                            dragPointer=Offset.Zero
                            dragGrabOffset=Offset.Zero
                            latchedDir=0
                            currentNavigate(origin.coerceAtMost(currentGrid.pages-1))
                        },
                        onDragEnd={
                            val active=draggingTile ?: return@detectDragGesturesAfterLongPress
                            val targetPage=currentPage
                            val origin=dragOriginPage
                            val g=currentGrid
                            val cw=currentCellW
                            val ch=currentCellH
                            val topLeft=dragPointer-dragGrabOffset
                            val tx=if(cw>0f) (topLeft.x/cw).roundToInt().coerceIn(0,COLUMNS-active.w) else active.x
                            val ty=if(ch>0f) (topLeft.y/ch).roundToInt().coerceIn(0,ROWS-active.h) else active.y
                            draggingTile=null
                            dragPointer=Offset.Zero
                            dragGrabOffset=Offset.Zero
                            latchedDir=0
                            val candidate=active.copy(page=targetPage,x=tx,y=ty)
                            val result=g.place(candidate)
                            if(result!=null) {
                                model.layout(result)
                                currentNavigate(targetPage)
                                currentSelect("")
                            } else {
                                Toast.makeText(model,tr(R.string.lab_not_enough_space_here),Toast.LENGTH_SHORT).show()
                                currentNavigate(origin.coerceAtMost(g.pages-1))
                            }
                        }
                    ) { change, _ ->
                        if(draggingTile!=null) {
                            change.consume()
                            dragPointer=change.position
                        }
                    }
                }) {
                    for(y in 0 until ROWS) for(x in 0 until COLUMNS) {
                        Box(Modifier.offset(w*x,h*y).size(w,h).padding(3.dp).clip(cell)
                            .background(Color.White.copy(.065f)).clickable(enabled=tile!=null && activeDrag==null) {
                                tile?.let { transfer(it,page,x,y) }
                            })
                    }
                    if(previewTarget!=null) {
                        val (cand,valid)=previewTarget
                        val hl=if(valid) accent else Color(0xffef4444)
                        Box(Modifier.offset(w*cand.x,h*cand.y).size(w*cand.w,h*cand.h).zIndex(2f)
                            .padding(3.dp).clip(cell)
                            .background(hl.copy(alpha=.24f))
                            .border(2.dp,hl,cell))
                    }
                    grid.tiles.filter { it.page==page }.forEach { t -> key(t.key) {
                        val active=selected==t.key
                        val isDragged=activeDrag?.key==t.key
                        val info=rememberTileLabel(t,targets)
                        Box(Modifier.offset(w*t.x,h*t.y).size(w*t.w,h*t.h).zIndex(if(active) 1f else 0f)
                            .graphicsLayer { alpha=if(isDragged) .2f else 1f }
                            .padding(3.dp).clip(cell).background(if(active) accent.copy(.4f) else Color.White.copy(.04f))
                            .then(if(active && !isDragged) Modifier.border(2.dp,accent,cell) else Modifier)
                            .clickable(enabled=activeDrag==null) {
                                select(if(active) "" else t.key)
                            },contentAlignment=Alignment.Center) {
                            GridTileContent(t,info,w,h,c)
                        }
                    } }
                    if(activeDrag!=null) {
                        if(page>0) {
                            val activeEdge=edgeDir==-1 && latchedDir!=-1
                            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight(.62f).width(5.dp).zIndex(8f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if(activeEdge) accent else Color.White.copy(.28f)))
                        }
                        if(page<grid.pages) {
                            val activeEdge=edgeDir==1 && latchedDir!=1
                            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight(.62f).width(5.dp).zIndex(8f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if(activeEdge) accent else Color.White.copy(.28f)))
                        }
                        val info=rememberTileLabel(activeDrag,targets)
                        Box(Modifier.size(w*activeDrag.w,h*activeDrag.h).zIndex(10f)
                            .graphicsLayer {
                                translationX=floatTopLeft.x
                                translationY=floatTopLeft.y
                                scaleX=1.06f
                                scaleY=1.06f
                                shadowElevation=12.dp.toPx()
                                this.shape=cell
                                clip=false
                            }
                            .padding(3.dp).clip(cell)
                            .background(accent.copy(.55f))
                            .border(2.dp,Color.White.copy(.85f),cell),
                            contentAlignment=Alignment.Center) {
                            GridTileContent(activeDrag,info,w,h,c)
                        }
                    }
                }
            }
        }
        Column(Modifier.animateContentSize(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            if(tile==null) Hint(tr(R.string.lab_hold_an_icon_to_move_it_pause))
            else {
                val id=tile.widget
                val photoId=tile.photo
                val manager=remember { AppWidgetManager.getInstance(model) }
                val provider=remember(id) { id?.let { manager.getAppWidgetInfo(it) } }
                val name=when {
                    photoId!=null -> tr(R.string.lab_photo)
                    tile.tool!=null -> toolLabel(tile.key)
                    provider!=null -> provider.loadLabel(model.packageManager)
                    else -> targets[tile.key]?.name ?: tr(R.string.lab_all_apps)
                }
                Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=17.sp)
                    Text(tr(R.string.lab_done),color=accent,fontSize=16.sp,modifier=Modifier.clip(CircleShape)
                        .clickable { select("") }.padding(horizontal=16.dp,vertical=12.dp))
                }
                Group {
                    if(id!=null && provider!=null) WidgetSettings(id,provider)
                    if(id!=null && provider!=null) WidgetLivePreview(id,provider,tile.w,tile.h)
                    if(tile.isQuickSearch) {
                        Column(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(tr(R.string.lab_search_engine),fontSize=13.sp,color=MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier=Modifier.padding(horizontal=4.dp))
                            Strip(SearchEngine.entries.map { it.label },c.searchEngine.ordinal) { idx ->
                                model.set("searchEngine",SearchEngine.entries[idx].code)
                            }
                        }
                    }
                    if(tile.isRotation) {
                        Column(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(tr(R.string.lab_orientation_mode),fontSize=13.sp,color=MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier=Modifier.padding(horizontal=4.dp))
                            RotationMode.entries.forEach { mode ->
                                ArrowPreference(title=mode.label,
                                    summary=if(mode==model.rotationMode) tr(R.string.lab_selected) else null,
                                    onClick={ model.requestRotation(mode) })
                            }
                        }
                    }
                    if(id!=null || photoId!=null || tile.tool!=null) {
                        fun resize(width:Int,height:Int) {
                            val moved=tile.copy(w=width,h=height,x=minOf(tile.x,COLUMNS-width),y=minOf(tile.y,ROWS-height))
                            val resized=grid.place(moved)
                            if(resized==null) {
                                Toast.makeText(model,tr(R.string.lab_not_enough_space_here),Toast.LENGTH_SHORT).show()
                                return
                            }
                            model.layout(resized)
                        }
                        if(tile.tool!=null) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(14.dp),
                                horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                for((w,h) in tileSizes(tile.key)) {
                                    val active=w==tile.w && h==tile.h
                                    Text("$w × $h",fontSize=14.sp,color=if(active) Color.White else accent,
                                        modifier=Modifier.clip(CircleShape)
                                            .background(if(active) accent else accent.copy(alpha=.12f))
                                            .clickable { resize(w,h) }.padding(horizontal=14.dp,vertical=12.dp))
                                }
                            }
                        } else {
                            Adjust(tr(R.string.lab_width),tile.w,1..COLUMNS,"") {resize(it,tile.h)}
                            Adjust(tr(R.string.lab_height),tile.h,1..ROWS,"") {resize(tile.w,it)}
                        }
                    }
                    if(id!=null && provider!=null) {
                        val (w,h)=provider.gridSpan(density.density)
                        ArrowPreference(title=tr(R.string.lab_original_size),summary="$w × $h",onClick={
                            place(tile.copy(w=w,h=h,x=minOf(tile.x,COLUMNS-w),y=minOf(tile.y,ROWS-h)))
                        })
                    }
                    if(photoId!=null) {
                        ArrowPreference(title=tr(R.string.lab_replace_photo),onClick={
                            if(replacingPhoto) return@ArrowPreference
                            replacePhotoId=photoId
                            runCatching {
                                replacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }.onFailure {
                                replacePhotoId=""
                                Toast.makeText(model,tr(R.string.lab_photo_picker_unavailable),Toast.LENGTH_SHORT).show()
                            }
                        })
                    }
                    if(tile.app) ArrowPreference(title=tr(R.string.lab_window_size),onClick={ choose(tile.key) })
                    if(page>0) ArrowPreference(title=tr(R.string.lab_to_page, page),onClick={transfer(tile,page-1)})
                    ArrowPreference(title=if(page==grid.pages-1) tr(R.string.lab_to_new_page) else tr(R.string.lab_to_page, page+2),
                        onClick={transfer(tile,page+1)})
                    ArrowPreference(title=tr(R.string.lab_remove_from_panel),onClick={ remove(tile) })
                }
                if(tile.isRotation) {
                    Hint(tr(R.string.lab_rotation_uses_a_transparent_touch_through_overlay))
                }
            }
        }
        if(grid.find(DRAWER)==null) Action(tr(R.string.lab_add_all_apps),secondary=true) {
            val next=grid.add(DRAWER,page=page)
            model.layout(next)
            navigate(next.find(DRAWER)!!.page)
        }
    }
}

@Composable fun Appearance() {
    val model=app
    val c=model.config
    Lead(tr(R.string.lab_panel_appearance))
    Group {
        SwitchPreference(checked=c.labels,onCheckedChange={model.set("labels",it)},title=tr(R.string.lab_panel_labels))
        SwitchPreference(checked=c.drawerLabels,onCheckedChange={model.set("drawerLabels",it)},title=tr(R.string.lab_all_apps_labels))
        Adjust(tr(R.string.lab_icon_size),c.iconScale,85..135,"%") {model.set("iconScale",it)}
        SwitchPreference(checked=c.glass,onCheckedChange={model.set("glass",it)},title=tr(R.string.lab_tinted_background),
            summary=if(c.glass) tr(R.string.lab_soft_tint_below_and_subtle_highlight_above) else tr(R.string.lab_black_background_with_no_blur_or_highlights))
        if(c.glass) {
            Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                for(tone in listOf(0xffb8404e,0xff738393,0xff485e94,0xff8460ad,0xffae5369,0xffae7249,0xff3c9083)) {
                    Box(Modifier.weight(1f).padding(horizontal=3.dp).aspectRatio(1f).clip(CircleShape).background(Color(tone))
                        .clickable {model.set("tint",tone.toInt())},contentAlignment=Alignment.Center) {
                        if(c.tint==tone.toInt()) Symbol(Mark.CHECK,Color.White,21.dp)
                    }
                }
            }
            var picking by remember { mutableStateOf(false) }
            var draft by remember(c.tint) { mutableStateOf(Color(c.tint)) }
            ArrowPreference(title=tr(R.string.custom_tint),summary="#%06X".format(c.tint and 0xffffff),
                startAction={Box(Modifier.size(30.dp).background(draft,CircleShape))},
                onClick={draft=Color(c.tint); picking=!picking})
            androidx.compose.animation.AnimatedVisibility(visible=picking) {
                Column(Modifier.padding(horizontal=16.dp)) {
                    top.yukonga.miuix.kmp.basic.ColorPicker(color=draft,
                        onColorChanged={draft=it.copy(alpha=1f)},showPreview=true)
                    Action(tr(R.string.lab_apply)) { model.set("tint",draft.toArgb()); picking=false }
                }
            }
            Adjust(tr(R.string.lab_intensity),c.amount,0..100,"%") {model.set("amount",it)}
            SwitchPreference(checked=c.panelBlur,onCheckedChange={model.set("panelBlur",it)},title=tr(R.string.lab_panel_blur))
            if(c.panelBlur) Adjust(tr(R.string.lab_blur_radius),c.blur.coerceAtLeast(1),1..52," dp") {model.set("blur",it)}
        }
    }
    if(c.panelBlur) Hint(tr(R.string.lab_blur_is_limited_to_the_panel_if))
    Lead(tr(R.string.lab_apps))
}
