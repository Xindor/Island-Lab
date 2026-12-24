package studio.evk.islandlab

import android.graphics.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withTranslation
import kotlin.math.min
import kotlin.math.roundToInt

class PanelSurface(c:Options,private val w:Float,private val h:Float,density:Float) {
    var blurMix=0f
    var progress=1f
    private val bounds=RectF(0f,0f,w,h)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val border=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE
        strokeWidth=.92f*density
        shader=LinearGradient(0f,0f,w*.052f,h*.50f,
            intArrayOf(0x89ffffff.toInt(),0x56ffffff,0x25ffffff,0x0affffff,0x03ffffff),
            floatArrayOf(0f,.144f,.25f,.66f,1f),Shader.TileMode.CLAMP)
    }
    private val inside=RectF()
    private val strength=c.amount.coerceIn(0,100)/100f
    private fun tint(rgb:Int,weight:Float)=ColorUtils.setAlphaComponent(rgb,(255*strength*weight).roundToInt())
    private val wash=LinearGradient(0f,0f,0f,h,
        intArrayOf(tint(c.tint,0f),tint(c.tint,0f),tint(c.tint,.045f),tint(c.tint,.20f),tint(c.tint,.52f)),
        floatArrayOf(0f,.22f,.47f,.75f,1f),Shader.TileMode.CLAMP)
    private fun glow(x:Float,y:Float,sx:Float,sy:Float,rgb:Int,power:Float)=
        RadialGradient(0f,0f,1f,intArrayOf(tint(rgb,power),tint(rgb,power*.47f),tint(rgb,0f)),
            floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {setScale(sx*w,sy*h);postTranslate(x*w,y*h)})
        }
    private val lower=glow(.40f,1.12f,.52f,.62f,c.tint,.88f)
    private val side=glow(1f,1.03f,.44f,.52f,ColorUtils.blendARGB(c.tint,0xff1c1535.toInt(),.91f),.88f)
    private val layers=arrayOf(wash,lower,side)
    fun draw(canvas:Canvas,rect:RectF,radius:Float) {
        val p=progress.coerceIn(0f,1f)
        val sx=rect.width()/w
        val sy=rect.height()/h
        if(sx<=0f || sy<=0f) return
        canvas.withTranslation(rect.left,rect.top) {
            canvas.scale(sx,sy)
            val rx=radius/sx
            val ry=radius/sy
            paint.shader=null
            paint.color=ColorUtils.blendARGB(Color.BLACK,ColorUtils.blendARGB(0xff0e0e0e.toInt(),0xd4111111.toInt(),blurMix),p)
            canvas.drawRoundRect(bounds,rx,ry,paint)
            paint.color=Color.WHITE
            paint.alpha=(255*p).roundToInt()
            for(layer in layers) {
                paint.shader=layer
                canvas.drawRoundRect(bounds,rx,ry,paint)
            }
            val inset=border.strokeWidth*.5f
            inside.set(bounds)
            inside.inset(inset,inset)
            border.alpha=(255*p*p).roundToInt()
            canvas.drawRoundRect(inside,rx-inset,ry-inset,border)
        }
    }
}

fun Modifier.panelSurface(c:Options,corner:Float,progress:Float=1f,blurred:Boolean=false)=drawWithCache {
    val bounds=RectF(0f,0f,size.width,size.height)
    val r=min(corner*density,size.minDimension*.5f)
    val surface=if(c.glass && !bounds.isEmpty) PanelSurface(c,size.width,size.height,density) else null
    val black=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.BLACK}
    onDrawBehind {
        val canvas=drawContext.canvas.nativeCanvas
        if(surface!=null) {
            surface.blurMix=if(blurred) 1f else 0f
            surface.progress=progress
            surface.draw(canvas,bounds,r)
        } else canvas.drawRoundRect(bounds,r,r,black)
    }
}
