package studio.evk.islandlab

import android.app.Notification
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.*
import android.widget.*
import kotlin.math.*

@android.annotation.SuppressLint("ViewConstructor")
class EventDetails(context:Context,private val signal:Signal,level:Int?,private val close:()->Unit):LinearLayout(context) {
    private val n get()=context.lab.listener?.record(signal)
    private fun dp(x:Int)=(resources.displayMetrics.density*x).roundToInt()
    private val kind=signal.kind
    private val started=signal.since.takeIf {it>0} ?: SystemClock.elapsedRealtime()
    private val appName=runCatching {
        val pm=context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(signal.owner,0)).toString()
    }.getOrDefault(if(kind==Kind.CALL) tr(R.string.lab_phone) else tr(R.string.lab_download))
    private val title=text(16,Color.WHITE,true)
    private val subtitle=text(13,0xffaaaaaf.toInt(),false)
    private val ring=object:View(context) {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign=Paint.Align.CENTER
            typeface=Typeface.DEFAULT_BOLD
            strokeCap=Paint.Cap.ROUND
        }
        var progress=-1
        override fun onDraw(canvas:Canvas) {
            val r=width*.5f
            paint.strokeWidth=r*.17f
            paint.style=Paint.Style.STROKE
            paint.color=0xff153258.toInt()
            canvas.drawCircle(r,r,r*.88f,paint)
            paint.color=0xff439eff.toInt()
            val angle=if(progress<0) SystemClock.elapsedRealtime()%1200*.3f else -90f
            canvas.drawArc(r*.12f,r*.12f,r*1.88f,r*1.88f,angle,if(progress<0) 100f else progress*3.6f,false,paint)
            paint.style=Paint.Style.FILL
            paint.textSize=r*.71f
            if(progress>=0) canvas.drawText(progress.toString(),r,r-(paint.ascent()+paint.descent())*.5f,paint)
            else postInvalidateDelayed(32)
        }
    }
    private fun text(size:Int,color:Int,strong:Boolean)=TextView(context).apply {
        textSize=size.toFloat()
        setTextColor(color)
        maxLines=1
        ellipsize=TextUtils.TruncateAt.END
        typeface=Typeface.create("sans-serif-medium",if(strong) Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding=false
    }
    private fun tick() {
        val time=elapsedLabel(started)
        if(kind==Kind.RECORD) subtitle.text=tr(R.string.event_record_time, time)
        if(kind==Kind.CALL) subtitle.text=tr(R.string.event_call_source, if(signal.incoming) tr(R.string.lab_incoming_call) else time, appName)
    }
    private val timer=object:Runnable {
        override fun run() { tick();postDelayed(this,1000) }
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if(kind==Kind.RECORD || kind==Kind.CALL && !signal.incoming) timer.run()
    }
    override fun onDetachedFromWindow() {removeCallbacks(timer);super.onDetachedFromWindow()}
    private fun action(role:EventButton):Notification.Action? =
        n?.actions?.firstOrNull { it.actionIntent!=null && it.remoteInputs.isNullOrEmpty() &&
            eventButton(kind,it.title?.toString().orEmpty())==role }
    private fun button(role:EventButton) {
        val provided=action(role) ?: return
        val stop=role==EventButton.STOP
        val control=ImageView(context).apply {
            contentDescription=provided.title
            background=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                if(stop) setStroke(dp(2),Color.WHITE)
                else setColor(if(role==EventButton.ANSWER) 0xff52c669.toInt() else 0xffff433b.toInt())
            }
            setImageDrawable(if(stop) GradientDrawable().apply {cornerRadius=dp(4).toFloat();setColor(0xffff4039.toInt())}
                else SymbolDrawable(Mark.CALL,Color.WHITE))
            if(!stop && role!=EventButton.ANSWER) rotation=135f
            val pad=dp(if(stop) 12 else 10)
            setPadding(pad,pad,pad,pad)
            setOnClickListener {
                val latest=action(role)?.actionIntent
                if(latest!=null && latest==provided.actionIntent && runCatching { latest.send() }.isSuccess) close()
                else Toast.makeText(context,tr(R.string.lab_action_no_longer_available),Toast.LENGTH_SHORT).show()
            }
        }
        addView(control,LayoutParams(dp(42),dp(42)).apply {leftMargin=dp(7)})
    }
    fun download(value:String) {
        subtitle.text=if(value=="…" || value.isBlank()) tr(R.string.lab_download) else tr(R.string.lab_download_28, value)
        ring.progress=value.removeSuffix("%").toIntOrNull()?.coerceIn(0,100) ?: -1
        ring.invalidate()
    }
    init {
        gravity=Gravity.CENTER_VERTICAL
        setPadding(dp(16),0,dp(16),0)
        if(kind!=Kind.RECORD) {
            addView(ImageView(context).apply {
                val icon=context.eventAvatar(signal,kind==Kind.CALL)
                setImageDrawable(icon ?: SymbolDrawable(kind.icon,0xff65b3ff.toInt()))
                background=GradientDrawable().apply {shape=GradientDrawable.OVAL;setColor(0xff18191d.toInt())}
                clipToOutline=true
                scaleType=ImageView.ScaleType.CENTER_CROP
            },LayoutParams(dp(46),dp(46)).apply {rightMargin=dp(12)})
        }
        val copy=LinearLayout(context).apply {
            orientation=VERTICAL
            val reversed=kind==Kind.DOWNLOAD || kind==Kind.RECORD
            addView(if(reversed) subtitle else title,LayoutParams(-1,-2))
            addView(if(reversed) title else subtitle,LayoutParams(-1,-2).apply {topMargin=dp(4)})
        }
        addView(copy,LayoutParams(0,-2,1f))
        val label=n?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.take(150).orEmpty()
        when(kind) {
            Kind.RECORD -> {
                title.text=tr(R.string.lab_screen_recording)
                subtitle.setTextColor(0xffff534a.toInt())
                tick()
                button(EventButton.STOP)
            }
            Kind.CALL -> {
                title.text=label.ifBlank { if(signal.incoming) tr(R.string.lab_incoming_call) else tr(R.string.lab_active_call) }
                tick()
                if(signal.incoming) { button(EventButton.DECLINE);button(EventButton.ANSWER) }
                else button(EventButton.END)
            }
            Kind.DOWNLOAD -> {
                title.text=label.ifBlank {appName}
                download(signal.detail)
                addView(ring,LayoutParams(dp(46),dp(46)).apply {leftMargin=dp(10)})
            }
            Kind.HEADSET -> {
                title.text=signal.detail.ifBlank {tr(R.string.lab_earbuds)}
                subtitle.text=if(level==null) tr(R.string.lab_connected) else tr(R.string.lab_battery, level)
            }
            else -> Unit
        }
        setOnClickListener { close() }
    }
}
