package studio.evk.islandlab

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser
import androidx.core.graphics.withSave
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.*

enum class Mark(val line:String, val solid:String="") {
    CLOSE("M6 6L18 18M18 6L6 18"),
    BACK("M15.5 3.2 L6.7 12 L15.5 20.8"),
    NEXT("M8 4 L16 12 L8 20"),
    CHECK("M4 12 L9.4 17.4 L20 6.5"),
    ADD("M12 4V20 M4 12H20"),
    BLUETOOTH("M5 6 L18 17 L11.5 22 V2 L18 7 L5 18"),
    MUSIC("M8.5 17V6L20 3.5V15","M8 5L21 2.3V7L8 9.5Z M9.5 17.5a3.9 3.25 -20 1 1 -7.8 0a3.9 3.25 -20 1 1 7.8 0 M21 15a3.9 3.25 -20 1 1 -7.8 0a3.9 3.25 -20 1 1 7.8 0"),
    TIMER("M12 3.2A9 9 0 1 1 4 8 M12 2V6 M12 12L16 8 M3.3 3.7L5.2 5.6"),
    WATCH("M9 2H15 M12 2V5 M19 5L20.5 6.5 M12 5A8.1 8.1 0 1 0 12.01 5 M12 9V13L15 15"),
    ALARM("M12 5A7.8 7.8 0 1 1 11.99 5 M12 9V13L15 15 M3 6L6 3 M18 3L21 6 M7 19L5 21 M17 19L19 21"),
    VOICE("M3 10V14 M7.5 6V18 M12 2.5V21.5 M16.5 7V17 M21 10V14"),
    CODEX("M8 5L2 12L8 19 M16 5L22 12L16 19 M14 4L10 20"),
    CALL("","M6.5 2 Q4 2 2.6 4 Q1 7 4 12 Q8 19 16.4 21.6 Q20 22 22 18.4 L22 16.8 Q22 16 17 13.7 Q16 13.1 15.2 14L13.3 16Q9.2 14.1 7.8 10.5L10 8 Q10.5 7.5 7.7 2.8Q7.4 2 6.5 2Z"),
    CALENDAR("M7 3V7 M17 3V7 M3 10H21 M6 5H18Q21 5 21 8V18Q21 21 18 21H6Q3 21 3 18V8Q3 5 6 5Z M7.5 14H8 M12 14H12.5 M16 14H16.5 M7.5 17.5H8 M12 17.5H12.5"),
    HOTSPOT("M5.4 5.5Q-1 12 5.4 18.5 M8.5 8.5Q5 12 8.5 15.5 M18.6 5.5Q25 12 18.6 18.5 M15.5 8.5Q19 12 15.5 15.5","M12 10A2 2 0 1 1 11.99 10"),
    LIVE("M2 13H6L10 5L14 19L17 11L19 13H22"),
    TORCH("M6 3H18V7L15 11V20Q15 21 14 21H10Q9 21 9 20V11L6 7Z M6 7H18 M12 13V15"),
    POWER("","M13.3 1.8L4.5 13Q4 14 5 14H11L9.5 22Q10 23 11 22L20 10.5Q20.5 9.5 19 9.5H13.3L15 2Q15 1 13.3 1.8"),
    SILENT("M3 3L21 21 M7 7Q5.8 9 6 13L4 17H16 M10 20Q12 22 14 20 M10 4Q18 2 18 12L19 14"),
    HEADSET("M3 14V11A9 9 0 0 1 21 11V14 M3 13Q3 11 5 11H7V20H5Q3 20 3 18Z M21 13Q21 11 19 11H17V20H19Q21 20 21 18Z"),
    DOWNLOAD("M12 3V15 M6.5 10L12 15.5L17.5 10 M4 16V19Q4 21 6 21H18Q20 21 20 19V16"),
    RECORD("M12 3A9 9 0 1 1 11.99 3","M12 7.3A4.7 4.7 0 1 1 11.99 7.3"),
    APPS("","M3 5Q3 3 5 3H9Q11 3 11 5V9Q11 11 9 11H5Q3 11 3 9Z M13 5Q13 3 15 3H19Q21 3 21 5V9Q21 11 19 11H15Q13 11 13 9Z M3 15Q3 13 5 13H9Q11 13 11 15V19Q11 21 9 21H5Q3 21 3 19Z M13 15Q13 13 15 13H19Q21 13 21 15V19Q21 21 19 21H15Q13 21 13 19Z"),
    WINDOW("M4 16H3V5Q3 3 5 3H16V5 M8 11Q8 9 10 9H19Q21 9 21 11V19Q21 21 19 21H10Q8 21 8 19Z M9 13H20"),
    SHIELD("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5Z M8 11L11 14L16 9"),
    MOTION("M2 16Q5 3 9 12T16 10Q18 4 22 7 M4 20Q7 16 10 19T19 16"),
    ACCESS("M3 8Q12 10 21 8 M12 9V14 M7 21L12 14L17 21","M12 1.5A2.8 2.8 0 1 1 11.99 1.5"),
    BELL("M4 17L6 13V10A6 6 0 0 1 18 10V13L20 17Z M10 20Q12 22 14 20 M12 2V4");

    val outline by lazy { PathParser.createPathFromPathData(line) }
    val fillPath by lazy { PathParser.createPathFromPathData(solid) }
}

class SymbolDrawable(private val mark:Mark, tint:Int) : Drawable() {
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=tint
        strokeWidth=if(mark==Mark.BACK) 2.35f else 2f
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    override fun draw(canvas:Canvas) {
        val size=minOf(bounds.width(),bounds.height()).toFloat()
        canvas.withSave {
            translate(bounds.exactCenterX()-size/2,bounds.exactCenterY()-size/2)
            scale(size/24f,size/24f)
            if(mark.solid.isNotEmpty()) { ink.style=Paint.Style.FILL; drawPath(mark.fillPath,ink) }
            if(mark.line.isNotEmpty()) { ink.style=Paint.Style.STROKE; drawPath(mark.outline,ink) }
        }
    }
    override fun setAlpha(alpha:Int) { ink.alpha=alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter:ColorFilter?) { ink.colorFilter=colorFilter; invalidateSelf() }
    @Deprecated("Deprecated in Android")
    override fun getOpacity()=PixelFormat.TRANSLUCENT
}

@Composable fun Symbol(mark:Mark,tint:Color,size:Dp) {
    val icon=remember(mark,tint) { SymbolDrawable(mark,tint.toArgb()) }
    Canvas(Modifier.size(size)) {
        icon.setBounds(0,0,this.size.width.toInt(),this.size.height.toInt())
        drawIntoCanvas { icon.draw(it.nativeCanvas) }
    }
}

@Composable fun Badge(mark:Mark,tint:Long) {
    val color=Color(tint)
    val gradient=remember(color) { Brush.linearGradient(listOf(lerp(color,Color.White,.31f),color,lerp(color,Color.Black,.08f))) }
    Box(Modifier.size(36.dp).background(gradient,RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center) {
        Symbol(mark,Color.White,22.dp)
    }
}
