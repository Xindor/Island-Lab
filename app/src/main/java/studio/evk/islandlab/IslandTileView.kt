package studio.evk.islandlab

import androidx.core.graphics.withSave

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.text.format.DateFormat
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun TilePreview(id:String,modifier:Modifier) {
    val mode=app.rotationMode
    val scale=app.config.iconScale
    val engine=app.config.searchEngine
    key(id) {
        AndroidView(modifier=modifier,factory={ IslandTileView(it,id) },
            update={ it.setMode(mode); it.iconScale=scale; it.engine=engine })
    }
}

class IslandTileView(context:Context,private val id:String):View(context) {
    constructor(context: Context) : this(context, ANALOG_KEY)
    private val ink=android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign=Paint.Align.CENTER }
    private val bold=Typeface.create(Typeface.SANS_SERIF,700,false)
    private val medium=Typeface.create(Typeface.SANS_SERIF,500,false)
    private val clock=Calendar.getInstance()
    private var time=""
    private var date=""
    private var day=""
    private var month=""
    private var battery=-1
    private var used=-1
    private var space=""
    private var job:Job?=null
    var iconScale=100
        set(value) {
            if(field!=value) { field=value; invalidate() }
        }
    var engine=SearchEngine.GOOGLE
        set(value) {
            if(field!=value) { field=value; invalidate() }
        }
    private var mode=RotationMode.SYSTEM
    private var glyph:Drawable?=when(id) {
        ROTATION_KEY -> RotationIconDrawable()
        WEATHER_KEY -> WeatherIconDrawable()
        QUICK_SEARCH_KEY -> SearchIconDrawable()
        DRAWER -> SymbolDrawable(Mark.APPS,Color.WHITE)
        CLOCK_KEY -> SymbolDrawable(Mark.WATCH,Color.WHITE)
        BATTERY_KEY -> SymbolDrawable(Mark.POWER,0xff6cf3b1.toInt())
        else -> null
    }
    private val title=if(id==DRAWER) tr(R.string.lab_all_apps) else toolLabel(id)
    private val palette=when(id) {
        CLOCK_KEY -> intArrayOf(0xffb387e9.toInt(),0xff6878eb.toInt())
        WEATHER_KEY -> intArrayOf(0xff006cd4.toInt(),0xff55bbff.toInt())
        BATTERY_KEY -> intArrayOf(0xff203c39.toInt(),0xff101b22.toInt())
        ROTATION_KEY -> intArrayOf(0xff9180ff.toInt(),0xff5043d1.toInt())
        DRAWER -> intArrayOf(0xff475975.toInt(),0xff1d273a.toInt())
        ANALOG_KEY,CALENDAR_KEY -> intArrayOf(Color.WHITE,0xfff1f2f6.toInt())
        STORAGE_KEY -> intArrayOf(0xff254681.toInt(),0xff172542.toInt())
        SUMMARY_KEY -> intArrayOf(0xff37374b.toInt(),0xff191b29.toInt())
        else -> intArrayOf(0xff44454e.toInt(),0xff25262d.toInt())
    }
    private var gradient:Shader?=null
    init { contentDescription=title }

    fun setMode(value:RotationMode) {
        if(id!=ROTATION_KEY || mode==value) return
        mode=value
        glyph=RotationIconDrawable(value)
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if(id !in setOf(ANALOG_KEY,CLOCK_KEY,CALENDAR_KEY,BATTERY_KEY,STORAGE_KEY,SUMMARY_KEY)) return
        job=CoroutineScope(Dispatchers.Main.immediate).launch {
            while(isActive) {
                clock.timeInMillis=System.currentTimeMillis()
                val locale=resources.configuration.locales[0]
                time=DateFormat.getTimeFormat(context).format(clock.time)
                date=SimpleDateFormat("EEE, d MMM",locale).format(clock.time)
                day=clock.get(Calendar.DATE).toString()
                month=SimpleDateFormat("MMM",locale).format(clock.time).uppercase(locale)
                if(id==BATTERY_KEY || id==SUMMARY_KEY) {
                    battery=context.getSystemService(BatteryManager::class.java)
                        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                }
                invalidate()
                if(id==STORAGE_KEY || id==SUMMARY_KEY) {
                    val stats=withContext(Dispatchers.IO) {
                        runCatching { StatFs(Environment.getDataDirectory().path).let { it.totalBytes to it.availableBytes } }.getOrNull()
                    }
                    if(stats!=null && stats.first>0) {
                        val occupied=stats.first-stats.second
                        used=(100.0*occupied/stats.first).roundToInt().coerceIn(0,100)
                        space=android.text.format.Formatter.formatShortFileSize(context,occupied)
                        invalidate()
                    }
                }
                val interval=if(id==BATTERY_KEY || id==SUMMARY_KEY) 30000L else 60000L
                delay(interval-System.currentTimeMillis()%interval)
            }
        }
    }
    override fun onDetachedFromWindow() {
        job?.cancel()
        job=null
        super.onDetachedFromWindow()
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        if(w>0 && h>0) gradient=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),palette,null,Shader.TileMode.CLAMP)
    }
    private fun Canvas.caption(value:String,x:Float,y:Float,size:Float,limit:Float,color:Int=Color.WHITE,strong:Boolean=true) {
        if(value.isEmpty()) return
        ink.color=color
        ink.typeface=if(strong) bold else medium
        ink.textSize=size
        ink.textSize*=min(1f,limit/ink.measureText(value).coerceAtLeast(1f))
        drawText(value,x,y-(ink.ascent()+ink.descent())*.5f,ink)
    }
    private fun Canvas.icon(x:Float,y:Float,side:Float) {
        glyph?.let {
            it.setBounds((x-side/2).roundToInt(),(y-side/2).roundToInt(),(x+side/2).roundToInt(),(y+side/2).roundToInt())
            it.draw(this)
        }
    }
    private fun Canvas.ring(x:Float,y:Float,r:Float,amount:Int,tint:Int) {
        ink.style=Paint.Style.STROKE
        ink.strokeCap=Paint.Cap.ROUND
        ink.strokeWidth=r*.18f
        ink.color=0x33ffffff
        drawArc(x-r,y-r,x+r,y+r,135f,270f,false,ink)
        ink.color=tint
        drawArc(x-r,y-r,x+r,y+r,135f,amount.coerceIn(0,100)*2.7f,false,ink)
        ink.style=Paint.Style.FILL
    }
    private fun Canvas.dial(x:Float,y:Float,s:Float) {
        withSave {
            translate(x,y)
            ink.strokeCap=Paint.Cap.ROUND
            for(i in 0..59) {
                val hour=i%5==0
                ink.strokeWidth=s*(if(hour) .012f else .006f)
                ink.color=if(hour) Color.BLACK else 0xff9b9da2.toInt()
                drawLine(0f,-s*.454f,0f,-s*(if(hour) .426f else .436f),ink)
                rotate(6f)
            }
            if(s>=90*resources.displayMetrics.density) for(i in 1..12) {
                val a=i*Math.PI/6
                caption(i.toString(),kotlin.math.sin(a).toFloat()*s*.355f,-kotlin.math.cos(a).toFloat()*s*.355f,s*.082f,s*.14f,Color.BLACK,false)
            }
            fun hand(angle:Float,length:Float,stroke:Float) {
                withSave {
                    rotate(angle)
                    ink.strokeWidth=s*stroke
                    ink.color=0xff18191e.toInt()
                    drawLine(0f,0f,0f,-s*length,ink)
                }
            }
            val m=clock.get(Calendar.MINUTE)
            hand(clock.get(Calendar.HOUR)*30f+m*.5f,.22f,.031f)
            hand(m*6f,.33f,.019f)
            ink.color=0xffff5045.toInt()
            drawCircle(0f,0f,.022f*s,ink)
        }
    }
    override fun onDraw(canvas:Canvas)=with(canvas) {
        val availableW=this@IslandTileView.width.toFloat()
        val availableH=this@IslandTileView.height.toFloat()
        val dp=resources.displayMetrics.density
        val compact=availableW<availableH*1.36f
        val ratio=when(id) {
            ANALOG_KEY,CALENDAR_KEY -> 1f
            SUMMARY_KEY -> (availableW/availableH).coerceIn(2f,4f)
            QUICK_SEARCH_KEY -> if(compact) 1f else (availableW/min(availableH,41*dp)).coerceAtLeast(2f)
            else -> if(compact) 1f else 2f
        }
        val w=min(availableW,availableH*ratio)
        val h=w/ratio
        val s=min(w,h)
        if(s<=0) return@with
        withSave {
            translate((availableW-w)/2,(availableH-h)/2)
            if(id==QUICK_SEARCH_KEY) {
                val r=h*.5f
                ink.color=0x32ffffff
                drawRoundRect(0f,0f,w,h,r,r,ink)
                ink.style=Paint.Style.STROKE
                ink.color=0x40ffffff
                ink.strokeWidth=dp*.85f
                drawRoundRect(dp/2,dp/2,w-dp/2,h-dp/2,r,r,ink)
                ink.style=Paint.Style.FILL
                if(compact) icon(w/2,h/2,h*.46f)
                else {
                    ink.typeface=medium
                    val placement=searchPlacement(w,h)
                    icon(placement.iconCenter,h/2,h*.45f)
                    val hint=tr(R.string.lab_search_173,engine.label)
                    ink.textSize=h*.35f
                    ink.textSize*= (placement.textWidth/ink.measureText(hint).coerceAtLeast(1f)).coerceIn(.84f,1f)
                    val visible=android.text.TextUtils.ellipsize(hint,ink,placement.textWidth,android.text.TextUtils.TruncateAt.END)
                    ink.textAlign=Paint.Align.LEFT
                    ink.color=0xeaffffff.toInt()
                    drawText(visible.toString(),placement.textStart,(h-ink.ascent()-ink.descent())/2,ink)
                    ink.textAlign=Paint.Align.CENTER
                }
                return@withSave
            }
            val x=w/2
            val y=h/2
            val wide=w>h*1.36f
            val glyphScale=if(wide) (iconScale/100f).coerceIn(.85f,1.15f) else 1f
            val radius=if(wide && (id==CLOCK_KEY || id==WEATHER_KEY)) s*.5f else min(s*.26f,23*dp)
            ink.shader=gradient
            ink.color=Color.WHITE
            drawRoundRect(0f,0f,w,h,radius,radius,ink)
            ink.shader=null
            ink.style=Paint.Style.STROKE
            ink.strokeWidth=resources.displayMetrics.density
            ink.color=0x30ffffff
            drawRoundRect(0f,0f,w,h,radius,radius,ink)
            ink.style=Paint.Style.FILL
            val charge=if(battery in 0..100) "$battery%" else "—"
            val storage=if(used>=0) "$used%" else "—"
            when(id) {
                ANALOG_KEY -> dial(x,y,s)
                CLOCK_KEY -> {
                    if(wide) icon(w*.20f,y,s*.37f*glyphScale)
                    caption(time,if(wide) w*.615f else x,y,s*.35f,w*(if(wide) .59f else .86f))
                }
                CALENDAR_KEY -> {
                    caption(month,x,y-s*.225f,s*.18f,w*.82f,0xfff14d45.toInt())
                    caption(day,x,y+s*.105f,s*.46f,w*.82f,0xff17171b.toInt())
                }
                BATTERY_KEY,STORAGE_KEY -> {
                    val power=id==BATTERY_KEY
                    val center=if(wide) s*.55f else x
                    ring(center,y,s*.37f,if(power) battery else used,if(power) 0xff6cf3b1.toInt() else 0xff68bfff.toInt())
                    caption(if(power) charge else storage,center,y,s*.177f,s*.56f)
                    if(power) icon(center,y+s*.305f,s*.16f)
                    if(wide) caption(if(power) title else space,(w+s)/2,y,s*.24f,(w-s)*.88f)
                }
                SUMMARY_KEY -> {
                    caption(time,w*.245f,h*.37f,s*.27f,w*.4f)
                    caption(date,w*.245f,h*.66f,s*.15f,w*.4f,0xffcdd2ed.toInt(),false)
                    val r=min(w*.095f,h*.265f)
                    ring(w*.595f,y,r,battery,0xff69eda1.toInt())
                    ring(w*.85f,y,r,used,0xff70bcff.toInt())
                    caption(charge,w*.595f,y,r*.51f,r*1.55f)
                    caption(storage,w*.85f,y,r*.51f,r*1.55f)
                    caption(tr(R.string.battery_tile),w*.595f,y+r*.96f,r*.36f,w*.21f)
                    caption(tr(R.string.storage_tile),w*.85f,y+r*.96f,r*.36f,w*.21f)
                }
                else -> {
                    val label=if(id==ROTATION_KEY && mode!=RotationMode.SYSTEM) mode.shortLabel else title
                    icon(if(wide) s*.52f else x,y,s*glyphScale*if(id==WEATHER_KEY) .78f else .55f)
                    if(wide) caption(label,(w+s)/2,y,s*.25f,(w-s)*.85f,strong=false)
                }
            }
        }
    }
}
