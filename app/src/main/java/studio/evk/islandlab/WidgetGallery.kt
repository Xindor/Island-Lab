package studio.evk.islandlab

import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Date

@Composable
internal fun WidgetGallery(add:(String)->Unit) {
    val colors=MiuixTheme.colorScheme
    val grid=app.config.grid
    LazyVerticalGrid(columns=GridCells.Fixed(4),modifier=Modifier.fillMaxSize(),
        contentPadding=PaddingValues(horizontal=4.dp,vertical=12.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(23.dp)) {
        items(builtIns,key={it.key},span={ spec ->
            val width=grid.find(spec.key)?.w ?: spec.w
            GridItemSpan(if(width>2) 4 else 2)
        }) { spec ->
            val key=spec.key
            val placed=grid.find(key)
            val w=placed?.w ?: spec.w
            val h=placed?.h ?: spec.h
            val icon=panelIconSide(false,app.config.labels,app.config.iconScale,62).dp
            val title=toolLabel(key)
            val label=if(placed!=null) tr(R.string.lab_panel) else tr(R.string.widget_gallery_add)
            Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth()) {
                Box(Modifier.widthIn(max=(w*62+8).dp).fillMaxWidth().aspectRatio(w.toFloat()/h)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if(key==DRAWER || key==QUICK_SEARCH_KEY) Color(0xff202024) else Color.Transparent)
                    .padding(4.dp)
                    .clickable(onClickLabel=label+" "+title) {add(key)},
                    contentAlignment=Alignment.Center) {
                    when(key) {
                        PHOTO_PREFIX -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(15.dp))) { LandscapeSample() }
                        DRAWER -> Symbol(Mark.APPS,Color.White,icon)
                        else -> TilePreview(key,if(w==1 && h==1) Modifier.size(icon) else Modifier.fillMaxSize())
                    }
                }
                Text(title,modifier=Modifier.padding(top=9.dp),fontWeight=FontWeight.SemiBold,
                    fontSize=14.sp,textAlign=TextAlign.Center,color=colors.onSurface)
                Text("$w × $h",fontSize=12.sp,color=colors.onSurfaceVariantSummary)
                Box(Modifier.padding(top=7.dp).clip(CircleShape).background(colors.primary.copy(alpha=.12f))
                    .clickable(onClickLabel=label+" "+title) {add(key)}
                    .padding(horizontal=14.dp,vertical=9.dp)) {
                    Text(label,color=colors.primary,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun LandscapeSample() {
    Canvas(Modifier.fillMaxSize()) {
        val w=size.width
        val h=size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xff76bce2),Color(0xffffdfa3),Color(0xffec916f))))
        drawCircle(Color(0xfffff5cb),w*.125f,Offset(w*.7f,h*.35f))
        for((index,tone) in listOf(0xff879caf,0xff43798c,0xff17475d).withIndex()) {
            val base=h*(.52f+index*.15f)
            val ridge=Path().apply {
                moveTo(0f,base)
                if(index==1) cubicTo(w*.44f,base+h*.26f,w*.55f,base-h*.25f,w,base-h*.12f)
                else cubicTo(w*.22f,base-h*.26f,w*.65f,base+h*.28f,w,base)
                lineTo(w,h); lineTo(0f,h); close()
            }
            drawPath(ridge,Color(tone))
        }
    }
}
