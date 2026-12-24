package studio.evk.islandlab

import androidx.core.graphics.withSave

import android.animation.ValueAnimator
import android.app.Notification
import android.app.Person
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.View
import androidx.core.graphics.withScale
import kotlin.math.*

internal fun Context.eventAvatar(event:Signal,contact:Boolean):Drawable? {
    val n=lab.listener?.record(event)
    if(contact) {
        val icon=runCatching { n?.extras?.getParcelable("android.callPerson", Person::class.java)?.icon ?: n?.getLargeIcon() }.getOrNull()
        if(icon!=null && (icon.type==android.graphics.drawable.Icon.TYPE_BITMAP ||
            icon.type==android.graphics.drawable.Icon.TYPE_ADAPTIVE_BITMAP))
            runCatching { icon.loadDrawable(this) }.getOrNull()?.let { return it }
    }
    return runCatching { packageManager.getApplicationIcon(event.owner) }.getOrNull()
        ?: runCatching { n?.smallIcon?.loadDrawable(this) }.getOrNull()
}

internal fun elapsedLabel(since:Long):String =
    DateUtils.formatElapsedTime(((SystemClock.elapsedRealtime()-since)/1000).coerceAtLeast(0))

@android.annotation.SuppressLint("ViewConstructor")
class EventView(context:Context,private val signal:Signal):View(context) {
    private val kind=signal.kind
    private val brush=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)
        textSize=13f
        strokeCap=Paint.Cap.ROUND
    }
    private val avatar=if(kind==Kind.CALL || kind==Kind.DOWNLOAD) context.eventAvatar(signal,kind==Kind.CALL) else null
    private val green=0xff48e580.toInt()
    private val red=0xffff443c.toInt()
    private val blue=0xff3c9dff.toInt()
    private val phone=SymbolDrawable(Mark.CALL,green)
    private val appIcon=avatar ?: SymbolDrawable(kind.icon,if(kind==Kind.CALL) green else blue)
    private val crop=Path().apply { addCircle(17f,16f,10.5f,Path.Direction.CW) }
    private val dotGlow=RadialGradient(16f,16f,13f,0x88ff2622.toInt(),0x00ff2622,Shader.TileMode.CLAMP)
    private var progress=percent(signal.detail)
    private var tween:ValueAnimator?=null
    private val started=signal.since.takeIf {it>0} ?: SystemClock.elapsedRealtime()
    private var clock=""
    private var lastSecond=-1L
    private fun percent(s:String)=s.removeSuffix("%").toFloatOrNull()?.coerceIn(0f,100f) ?: -1f
    fun download(detail:String) {
        val to=percent(detail)
        tween?.cancel()
        if(to<0 || progress<0) { progress=to;invalidate();return }
        tween=ValueAnimator.ofFloat(progress,to).apply {
            duration=180
            addUpdateListener {progress=it.animatedValue as Float;invalidate()}
            start()
        }
    }
    override fun onDetachedFromWindow() {
        tween?.cancel()
        super.onDetachedFromWindow()
    }
    override fun onDraw(canvas:Canvas) {
        val scale=min(height/32f,width/145f)
        if(scale<=0f) return
        val now=SystemClock.elapsedRealtime()
        if(lastSecond!=now/1000) { lastSecond=now/1000;clock=elapsedLabel(started) }
        val t=(now%60000)/1000f
        val w=width/scale
        canvas.withScale(scale,scale,0f,0f) {
            translate(0f,(this@EventView.height/scale-32)/2)
            brush.style=Paint.Style.FILL
            brush.shader=null
            brush.color=Color.WHITE
            if(kind==Kind.DOWNLOAD || kind==Kind.CALL && (signal.incoming || avatar!=null && signal.owner.contains("telegram"))) {
                withSave {
                    clipPath(crop)
                    appIcon.setBounds(6,5,28,27)
                    appIcon.draw(this)
                }
            }
            when(kind) {
                Kind.DOWNLOAD -> {
                    val x=w-17f
                    brush.style=Paint.Style.STROKE
                    brush.strokeWidth=3.2f
                    brush.color=0xff15385e.toInt()
                    drawCircle(x,16f,8f,brush)
                    brush.color=blue
                    val busy=progress<0
                    drawArc(x-8f,8f,x+8f,24f,if(busy) t*240f else -90f,if(busy) 96f else progress*3.6f,false,brush)
                    if(busy) postInvalidateDelayed(30)
                }
                Kind.CALL -> {
                    if(signal.incoming || avatar!=null && signal.owner.contains("telegram")) {
                        withSave {
                            translate(w-16f,16f)
                            if(signal.incoming) rotate(8f*sin(t*21))
                            phone.setBounds(-7,-7,7,7)
                            phone.draw(this)
                        }
                    } else {
                        phone.setBounds(8,10,20,22)
                        phone.draw(this)
                        brush.color=green
                        brush.textSize=if(clock.length>5) 9f else 13f
                        drawText(clock.removePrefix("0"),22f,20.5f,brush)
                        brush.strokeWidth=1.65f
                        for(i in 0..18) {
                            val edge=sin(Math.PI*i/18).toFloat().coerceIn(0f,1f)
                            brush.alpha=(255*edge*edge*(3-2*edge)).roundToInt()
                            val amp=(.6f+.4f*sin(t*6f+i*.81f))*edge
                            val h=1f+amp*5.5f
                            val x=w-48f+i*2.1f
                            drawLine(x,16f-h,x,16f+h,brush)
                        }
                    }
                    postInvalidateDelayed(if(signal.incoming || avatar==null || !signal.owner.contains("telegram")) 30L else 1000L)
                }
                Kind.RECORD -> {
                    brush.shader=dotGlow
                    brush.alpha=(155+85*sin(t*5f)).toInt()
                    drawCircle(16f,16f,13f,brush)
                    brush.shader=null
                    brush.color=red
                    drawCircle(16f,16f,4.3f+.65f*sin(t*5f),brush)
                    brush.textSize=if(clock.length>5) 10f else 13f
                    drawText(clock,w-11f-brush.measureText(clock),20.5f,brush)
                    postInvalidateDelayed(40)
                }
                else -> Unit
            }
        }
    }
}
