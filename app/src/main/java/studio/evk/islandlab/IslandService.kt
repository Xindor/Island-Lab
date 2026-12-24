package studio.evk.islandlab

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.graphics.drawable.Drawable
import kotlinx.coroutines.*
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.*
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.animation.*
import android.widget.*
import androidx.compose.runtime.*
import androidx.core.animation.doOnEnd
import androidx.core.view.doOnPreDraw
import androidx.core.view.isEmpty
import androidx.core.graphics.withSave
import kotlin.math.*

fun easing(index: Int): android.view.animation.Interpolator = when (index) {
    0 -> LinearInterpolator()
    2 -> OvershootInterpolator(1.35f)
    else -> PathInterpolator(.22f, .82f, .24f, 1f)
}

fun morphCurve(index:Int): android.view.animation.Interpolator = when(index) {
    0 -> LinearInterpolator()
    2 -> android.view.animation.Interpolator { springProgress(it) }
    else -> PathInterpolator(.18f,.64f,.20f,1f)
}

class IslandService : AccessibilityService() {
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val cameras by lazy { getSystemService(CameraManager::class.java) }
    private val revision = Revision()
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var boundIds=emptySet<Int>()
    private val widgets=mutableMapOf<Int,android.appwidget.AppWidgetHostView>()
    private val rotationOverlay by lazy { RotationOverlay(this,wm) }
    private var lastWindowParams:WindowManager.LayoutParams?=null
    private var overlayFocusable=false
    private var currentPage=0
    private var loading:Job?=null
    private var refreshAfterOpen=false
    private var displayConfig:Configuration?=null
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private var rotation=-1
    private var displayState=Display.STATE_UNKNOWN
    private val surfaceWindow by lazy {
        IslandWindow(this,wm,{handler.post { if(expanded) panel(false) }}) { enabled ->
            window?.let { root -> root.surface?.blurMix=enabled; root.invalidate() }
        }
    }
    private val refreshPosition=Runnable { if(active && !expanded) reconcile(true) }
    private val rotationListener=object:DisplayManager.DisplayListener {
        override fun onDisplayAdded(id:Int)=Unit
        override fun onDisplayRemoved(id:Int)=Unit
        override fun onDisplayChanged(id:Int) {
            if(!active || id!=Display.DEFAULT_DISPLAY) return
            val display=displays.getDisplay(id) ?: return
            val angle=display.rotation
            val changed=display.state!=displayState
            displayState=display.state
            if(angle==rotation) {
                if(changed) reconcile(true)
                return
            }
            rotation=angle
            expanded=false
            reconcile(true)
            handler.removeCallbacks(refreshPosition)
            handler.postDelayed(refreshPosition,65)
        }
    }
    private data class Shortcut(val id:String,val title:String,val icon:Drawable)
    private var shortcuts:List<Shortcut> = emptyList()
    private fun preload() {
        loading?.cancel()
        val ids=config.favorites
        loading=scope.launch {
            shortcuts=withContext(Dispatchers.IO) {
                ids.mapNotNull { id ->
                    val name=ComponentName.unflattenFromString(id) ?: return@mapNotNull null
                    runCatching {
                        val info=packageManager.getActivityInfo(name,PackageManager.ComponentInfoFlags.of(0))
                        Shortcut(id,info.loadLabel(packageManager).toString(),info.loadIcon(packageManager))
                    }.getOrNull()
                }
            }
            if (active && expanded) {
                if (frame!=null) refreshAfterOpen=true else reconcile(true)
            }
        }
    }
    private fun prepareWidget() {
        val ids=if(active) config.grid.tiles.mapNotNull {it.widget}.toSet() else emptySet()
        if(ids==boundIds && (ids.isEmpty() || lab.widgetHost.isListening)) return
        boundIds=ids
        widgets.keys.retainAll(ids)
        if(ids.isEmpty()) {
            lab.widgetHost.release("service")
            return
        }
        lab.widgetHost.acquire("service")
        for(id in ids) handler.post {
            if(active && id in boundIds && frame==null) getWidget(id)
        }
    }
    fun refreshWidget(id:Int) {
        widgets.remove(id)
        if(active && expanded && target?.face==Face.PANEL) {
            if(frame!=null) refreshAfterOpen=true else reconcile(true)
        }
    }
    fun applyRotationMode(mode:RotationMode) {
        if(!active || mode==RotationMode.SYSTEM) {
            rotationOverlay.clear()
        } else if(!rotationOverlay.apply(mode)) {
            lab.resetRotationState()
            Toast.makeText(this,tr(R.string.lab_couldn_t_change_orientation),Toast.LENGTH_SHORT).show()
        }
    }
    fun applyHeadsetStyle(deviceId:String?) {
        val view=window?.getChildAt(0) as? BudsView ?: return
        if(deviceId==null || deviceId==activeHeadsetId) {
            val (shape,color)=HeadsetProfiles.resolveStyle(
                lab.headsetProfiles,activeHeadsetId,config.headsetDefaultShape,config.headsetDefaultColor
            )
            view.setStyle(shape,color)
        }
    }
    private fun setOverlayFocusable(focusable:Boolean) {
        if(overlayFocusable==focusable) return
        val root=window ?: run { overlayFocusable=false; return }
        val params=lastWindowParams ?: return
        overlayFocusable=focusable
        params.flags=if(focusable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { surfaceWindow.update(root,params) }.onFailure { overlayFocusable=false }
    }
    private fun getWidget(id:Int):android.appwidget.AppWidgetHostView? {
        return runCatching {
            widgets.getOrPut(id) {
                val provider=AppWidgetManager.getInstance(this).getAppWidgetInfo(id) ?: return null
                lab.widgetHost.createView(this,id,provider)
            }
        }.getOrNull()
    }
    private var animation: ValueAnimator? = null
    private var frame:Choreographer.FrameCallback?=null
    private inner class Capsule : FrameLayout(this@IslandService) {
        val shape = RectF()
        val visible = RectF()
        val panelBounds=RectF()
        val clip = Path()
        var radius = 0f
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK }
        var surface:PanelSurface?=null
        private val local=RectF()
        init { setWillNotDraw(false) }
        override fun onDraw(canvas: Canvas) {
            val material=surface
            if(material==null) canvas.drawRoundRect(visible,radius,radius,ink)
            else canvas.withSave {
                translate(visible.left,visible.top)
                local.set(0f,0f,visible.width(),visible.height())
                material.draw(canvas,local,radius)
            }
        }
        override fun dispatchDraw(canvas: Canvas) {
            canvas.withSave {
                clip.rewind()
                clip.addRoundRect(visible,radius,radius,Path.Direction.CW)
                clipPath(clip)
                super@Capsule.dispatchDraw(canvas)
            }
        }
        private var dragStart=0f
        private var dragX=0f
        private var intercepted=false
        private val speed=VelocityTracker.obtain()
        private var gesturePanel:PanelView?=null
        override fun onInterceptTouchEvent(event:MotionEvent):Boolean =
            (frame!=null && event.actionMasked==MotionEvent.ACTION_DOWN &&
                (!expanded || (getChildAt(0)?.alpha ?: 0f)<.85f)) || super.onInterceptTouchEvent(event)
        override fun dispatchTouchEvent(event:MotionEvent):Boolean {
            val action=event.actionMasked
            if(action==MotionEvent.ACTION_DOWN) {
                speed.clear()
                dragStart=event.rawY
                dragX=event.rawX
                intercepted=false
                gesturePanel=if(expanded && frame==null) getChildAt(0) as? PanelView else null
            }
            if(expanded && target?.face==Face.DETAIL && action==MotionEvent.ACTION_MOVE &&
                event.rawY-dragStart < -dp(24)) {
                val stop=MotionEvent.obtain(event)
                stop.action=MotionEvent.ACTION_CANCEL
                try {super.dispatchTouchEvent(stop)} finally {stop.recycle()}
                panel(false)
                intercepted=true
                return true
            }
            if(action==MotionEvent.ACTION_OUTSIDE) return super.dispatchTouchEvent(event)
            val body=gesturePanel
            if(expanded && body!=null && body.parent===this) {
                speed.addMovement(event)
                val dx=event.rawX-dragX
                val dy=event.rawY-dragStart
                if(!intercepted && action==MotionEvent.ACTION_MOVE) {
                    val swipe=body.canDrag() && pageSwipe(dx,dy,slop)!=0
                    val upward=dy < -dp(30) && abs(dy)>abs(dx) && !body.inDrawer()
                    if(swipe || upward) {
                        held=true
                        cancelHold()
                        val cancel=MotionEvent.obtain(event)
                        cancel.action=MotionEvent.ACTION_CANCEL
                        try { super.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
                        intercepted=true
                        if(swipe) body.beginDrag()
                        if(upward) { gesturePanel=null; panel(false); return true }
                    }
                }
                if(intercepted) {
                    when(action) {
                        MotionEvent.ACTION_MOVE -> body.drag(dx)
                        MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP -> {
                            speed.computeCurrentVelocity(1000)
                            body.release(speed.xVelocity,action==MotionEvent.ACTION_CANCEL)
                            gesturePanel=null
                        }
                    }
                    return true
                }
            }
            if(intercepted) return true
            if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) gesturePanel=null
            return super.dispatchTouchEvent(event)
        }
        private var initialX = 0f
        private var initialY = 0f
        private var held = false
        private var moved = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val hold = Runnable {
            if (isAttachedToWindow && !moved && config.expand && !expanded) {
                held = true
                panel(true)
            }
        }
        fun cancelHold() { removeCallbacks(hold) }
        override fun onDetachedFromWindow() { cancelHold(); super.onDetachedFromWindow() }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val dx = event.rawX - initialX
            val dy = event.rawY - initialY
            when (event.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> post { panel(false) }
                MotionEvent.ACTION_DOWN -> {
                    cancelHold()
                    held = false
                    moved = false
                    initialX = event.rawX
                    initialY = event.rawY
                    if (!expanded && config.expand) postDelayed(hold,155L)
                }
                MotionEvent.ACTION_MOVE -> if (abs(dx)>slop || abs(dy)>slop) {
                    moved = true
                    cancelHold()
                    if(!held && config.expand && abs(dy)>abs(dx) && abs(dy)>dp(9)) {
                        held=true
                        panel(dy>0)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                    held = true
                    cancelHold()
                }
                MotionEvent.ACTION_UP -> {
                    cancelHold()
                    if (!held) {
                        when {
                            abs(dy)>abs(dx) && abs(dy)>dp(22) -> panel(dy>0)
                            !moved && abs(dx)<=slop && abs(dy)<=slop -> performClick()
                        }
                    }
                }
            }
            return true
        }
        override fun performClick(): Boolean {
            super.performClick()
            val event=target?.card
            if (!expanded && event?.kind==Kind.RECORD) {
                when(config.i("recordTap",0)) {
                    1 -> recordingGrid=true
                    2 -> {
                        val action=lab.listener?.record(event)?.contentIntent
                        if(action?.isActivity==true && runCatching { action.send() }.isSuccess) return true
                        Toast.makeText(context,tr(R.string.recorder_unavailable),Toast.LENGTH_SHORT).show()
                    }
                }
            }
            if (config.expand) panel(!expanded)
            return true
        }
    }
    private var window: Capsule? = null
    private var pending: Runnable? = null
    private var target: Decision? = null
    private var recordingGrid=false
    private var expanded = false
    private var active = false
    private var screenOff = false
    private var ringer = -1
    private var headset: BluetoothDevice? = null
    private var activeHeadsetId: String? = null
    private var activeHeadsetName: String = ""
    private var headsetLevel: Int? = null
    private val levelAction="android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    private fun connected(device: BluetoothDevice?) {
        headset=device
        headsetLevel=null
        if(device!=null && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED) {
            val pair=HeadsetProfiles.deviceKey(device)
            if(pair!=null) {
                activeHeadsetId=pair.first
                activeHeadsetName=pair.second
                lab.rememberHeadset(pair.first,pair.second)
            } else {
                activeHeadsetId=null
                activeHeadsetName=""
            }
        } else {
            activeHeadsetId=null
            activeHeadsetName=""
            lab.activeHeadsetId=null
        }
        lab.signal("sys:headset",Signal(Kind.HEADSET,detail=activeHeadsetName),config.headsetMs)
        (window?.getChildAt(0) as? BudsView)?.let { view ->
            val (shape,color)=HeadsetProfiles.resolveStyle(
                lab.headsetProfiles,activeHeadsetId,config.headsetDefaultShape,config.headsetDefaultColor
            )
            view.setStyle(shape,color)
            view.setLevel(null)
        }
    }
    private val config get() = lab.config
    var status by mutableStateOf(tr(R.string.lab_disconnected))
        private set
    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private val torch = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (!active) return
            val id="sys:torch:$cameraId"
            if(enabled) torchJobs.once(id,config.torchMs) { if(active) lab.signal(id,Signal(Kind.TORCH)) }
            else { torchJobs.cancel(id); lab.signal(id,null) }
        }
        override fun onTorchModeUnavailable(cameraId: String) = onTorchModeChanged(cameraId, false)
    }
    private val torchJobs=Deadlines({job,delay -> handler.postDelayed(job,delay)},handler::removeCallbacks)
    private var powerStart=0L
    private var powerDuration=0
    private val quickAction="miui.intent.action.ACTION_QUICK_CHARGE_TYPE"
    private var bestCharge:ChargeHint?=null
    private var preCharge:ChargeHint?=null
    private var preChargeAt=0L
    private val chargeProbe=Runnable {
        if(active && powerStart!=0L) charge(registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
    }
    fun powerLabel(text:String) {
        if(powerStart==0L) return
        val hint=when {
            Regex("""(?i)\bmax\b|максимальн""").containsMatchIn(text) -> ChargeHint(3,6,tr(R.string.lab_charge_max_notification))
            Regex("""(?i)fast charg|быстрая зарядка|швидка зарядка""").containsMatchIn(text) -> ChargeHint(2,6,tr(R.string.lab_charge_fast_notification))
            else -> return
        }
        applyPower(hint)
    }
    private fun charge(intent:Intent?) {
        if(powerStart==0L && intent?.action!=quickAction) return
        @Suppress("DEPRECATION")
        fun number(vararg keys:String):Int {
            for(key in keys) {
                val raw=runCatching { intent?.extras?.get(key) }.getOrNull()
                val v=(raw as? Number)?.toInt() ?: raw?.toString()?.toIntOrNull() ?: continue
                if(v>0) return v
            }
            return 0
        }
        val maxPower=number("miui.intent.extra.POWER_MAX","miui.intent.extra.MAX_CHARGING_WATTAGE",
            "miui.intent.extra.power_max","max_charging_wattage","power_max","charge_power_max")
        val speed=number("miui.intent.extra.QUICK_CHARGE_TYPE","miui.intent.extra.quick_charge_type","quick_charge_type")
        val watts=reportedWatts(number("max_charging_current"),number("max_charging_voltage"))
        val hint=chargeHint(if(maxPower in 1000..500000) maxPower/1000 else maxPower,watts,speed)
        if(powerStart==0L) {
            preCharge=hint
            preChargeAt=SystemClock.elapsedRealtime()
        } else applyPower(hint)
    }
    private fun applyPower(hint:ChargeHint?) {
        val elapsed=SystemClock.elapsedRealtime()-powerStart
        if(powerStart==0L || elapsed>4100L || (powerDuration>0 && "sys:power" !in lab.signals)) return
        val old=bestCharge
        bestCharge=betterCharge(old,hint)
        val duration=config.durationFor(bestCharge)
        if(powerDuration>0 && duration==powerDuration && old==bestCharge) return
        powerDuration=duration
        if(duration>elapsed) lab.signal("sys:power",Signal(Kind.POWER),duration-elapsed.toInt())
        else lab.signal("sys:power",null)
    }
    private val changes = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!active) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> { screenOff = true; reconcile(true) }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> { screenOff = false; lab.music.wake(); reconcile(true) }
                Intent.ACTION_POWER_CONNECTED -> {
                    powerStart=SystemClock.elapsedRealtime()
                    powerDuration=0
                    bestCharge=preCharge?.takeIf { powerStart-preChargeAt in 0L..1500L }
                    preCharge=null
                    handler.removeCallbacks(chargeProbe)
                    for(delay in listOf(350L,1100L,2300L,3650L)) handler.postDelayed(chargeProbe,delay)
                    charge(registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
                }
                Intent.ACTION_BATTERY_CHANGED, quickAction -> charge(intent)
                Intent.ACTION_POWER_DISCONNECTED -> { powerStart=0L;preCharge=null;handler.removeCallbacks(chargeProbe);lab.signal("sys:power",null) }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = getSystemService(AudioManager::class.java).ringerMode
                    if (mode != ringer && !isInitialStickyBroadcast)
                        lab.signal("sys:sound", Signal(Kind.SILENT), config.pulseMs)
                    ringer = mode
                }
                Intent.ACTION_HEADSET_PLUG -> {
                    if (!isInitialStickyBroadcast && intent.getIntExtra("state",0)==1)
                        connected(null)
                }
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                        intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED)
                        connected(intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE,BluetoothDevice::class.java))
                }
                levelAction -> {
                    val device=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE,BluetoothDevice::class.java)
                    val percent=intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1)
                    if (device!=null && device==headset && percent in 0..100 &&
                        "sys:headset" in lab.signals && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED) {
                        headsetLevel=percent
                        (window?.getChildAt(0) as? BudsView)?.setLevel(percent)
                    }
                }
            }
        }
    }
    override fun onServiceConnected() {
        displayConfig=Configuration(resources.configuration)
        lab.overlay = this
        settingsChanged("enabled")
        lab.music.sync()
    }
    fun settingsChanged(key: String) {
        if (key == "enabled") {
            if (config.enabled && !active) {
                active = true
                val display=displays.getDisplay(Display.DEFAULT_DISPLAY)
                rotation=display?.rotation ?: -1
                displayState=display?.state ?: Display.STATE_UNKNOWN
                displays.registerDisplayListener(rotationListener,handler)
                screenOff = !getSystemService(PowerManager::class.java).isInteractive
                ringer = getSystemService(AudioManager::class.java).ringerMode
                registerReceiver(changes, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                    addAction(Intent.ACTION_POWER_CONNECTED)
                    addAction(Intent.ACTION_POWER_DISCONNECTED)
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                    addAction(quickAction)
                    addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                    addAction(Intent.ACTION_HEADSET_PLUG)
                    addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                    addAction(levelAction)
                }, RECEIVER_EXPORTED)
                runCatching { cameras.registerTorchCallback(torch, handler) }
            } else if (!config.enabled) stopSensors()
        }
        if (key=="enabled" || (key=="grid" && shortcuts.map {it.id}.toSet()!=config.favorites.toSet())) {
            if(active) preload() else { loading?.cancel(); shortcuts=emptyList() }
        }
        if (key=="enabled" || key=="grid") prepareWidget()
        if (!config.expand) expanded = false
        reconcile(key.startsWith("cardWidth.") || key in setOf("landscape","width","height","offset","xOffset","grid","expand","labels","drawerLabels","searchEngine","panelBlur","iconScale","glass","tint","amount","blur"))
    }
    private fun stopSensors() {
        if (!active) return
        active = false
        overlayFocusable=false
        rotationOverlay.clear()
        lab.resetRotationState()
        displays.unregisterDisplayListener(rotationListener)
        handler.removeCallbacks(refreshPosition)
        headset = null
        activeHeadsetId = null
        activeHeadsetName = ""
        headsetLevel = null
        handler.removeCallbacks(chargeProbe)
        torchJobs.clear()
        powerStart=0L
        unregisterReceiver(changes)
        runCatching { cameras.unregisterTorchCallback(torch) }
        lab.clear("sys:")
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent)=Unit
    override fun onInterrupt() { expanded = false; reconcile() }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val old=displayConfig
        displayConfig=Configuration(newConfig)
        if (old!=null && old.orientation==newConfig.orientation &&
            old.screenWidthDp==newConfig.screenWidthDp && old.screenHeightDp==newConfig.screenHeightDp &&
            old.densityDpi==newConfig.densityDpi && old.layoutDirection==newConfig.layoutDirection &&
            old.locales==newConfig.locales && old.uiMode==newConfig.uiMode && old.fontScale==newConfig.fontScale) return
        expanded = false
        if (active) reconcile(true)
    }
    private fun cancel() {
        refreshAfterOpen=false
        revision.next()
        pending?.let { handler.removeCallbacks(it) }
        pending = null
        frame?.let { Choreographer.getInstance().removeFrameCallback(it) }
        frame=null
        animation?.cancel()
        animation = null
    }
    private fun remove() {
        overlayFocusable=false
        lastWindowParams=null
        if(window!=null) runCatching { surfaceWindow.remove() }
        window = null
    }
    private fun disconnect() {
        rotationOverlay.clear()
        lab.resetRotationState()
        if (lab.overlay === this) {
            lab.overlay = null
            lab.music.sync()
            stopSensors()
        }
        loading?.cancel()
        prepareWidget()
        widgets.clear()
        lab.widgetHost.release("service")
        cancel()
        remove()
        target = null
    }
    override fun onUnbind(intent: Intent?): Boolean { disconnect(); return super.onUnbind(intent) }
    override fun onDestroy() { disconnect(); scope.cancel(); super.onDestroy() }

    fun reconcile(force: Boolean = false) {
        if (lab.overlay !== this) return
        val awake=displayState==Display.STATE_ON || displayState==Display.STATE_UNKNOWN
        val unlocked=active && awake && !screenOff && getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if(!unlocked) expanded=false
        val bounds=wm.maximumWindowMetrics.bounds
        val land = bounds.width()>bounds.height()
        val previous = target
        val enabled=config.enabled && (!land || config.b("landscape",true) || !unlocked)
        if(!expanded) recordingGrid=false
        fun decision():Decision {
            val state=decide(enabled,unlocked,land,expanded,lab.signals.values,config::rule)
            if(recordingGrid && state.face==Face.DETAIL && state.card?.kind==Kind.RECORD)
                return Decision(Face.PANEL)
            return state
        }
        var planned=decision()
        if(expanded && previous?.face==Face.DETAIL &&
            (planned.card?.kind!=previous.card?.kind || planned.card?.key!=previous.card?.key)) {
            expanded=false
            planned=decision()
        }
        val next=planned
        currentPage=panelPage(previous?.face,next.face,currentPage)
        if (!force && next == previous) return
        target = next
        if(!force && next.face==previous?.face && next.card?.kind==Kind.DOWNLOAD &&
            previous.card?.kind==Kind.DOWNLOAD && previous.card.key==next.card.key) {
            val details=window?.getChildAt(0) as? EventDetails
            if(details!=null) {details.download(next.card.detail);return}
            val progress=window?.getChildAt(0) as? EventView
            if(progress!=null) { progress.download(next.card.detail); return }
        }
        cancel()
        val gen = revision.next()
        status = when {
            !config.enabled -> tr(R.string.lab_disconnected)
            !enabled -> tr(R.string.lab_hidden_in_landscape)
            next.face==Face.DETAIL -> tr(R.string.lab_details)+next.card?.kind?.title
            next.face==Face.LOCKED -> tr(R.string.lab_black_capsule_screen_locked_or_off)
            next.blockers.isNotEmpty() -> tr(R.string.lab_yielding_to_xiaomi) + next.blockers.joinToString { it.title }
            next.face == Face.PANEL -> tr(R.string.lab_panel)
            next.card != null -> tr(R.string.lab_card) + next.card.kind.title
            land -> tr(R.string.lab_side_capsule)
            else -> tr(R.string.lab_capsule)
        }
        val kind=next.blockers.firstOrNull() ?: previous?.blockers?.firstOrNull() ?: next.card?.kind ?: previous?.card?.kind
        val exitMs=config.animationMs("out",kind)
        if (next.face == Face.HIDDEN) {
            window?.cancelHold()
            expanded = false
            val old = window ?: return
            if (!config.enabled && awake && !screenOff && exitMs>0) {
                runCatching { surfaceWindow.disableTouches(); surfaceWindow.blur(0) }
                animate(old,old.alpha,0f,exitMs.coerceAtLeast(260),gen) { remove() }
                return
            }
            if (!enabled || !unlocked || force || exitMs == 0 || Kind.MUSIC in next.blockers && "out.MUSIC" !in config.data) return remove()
            if (runCatching { surfaceWindow.blur(0);surfaceWindow.disableTouches() }.isFailure) return remove()
            animate(old, old.alpha, 0f, exitMs, gen) { remove() }
            return
        }
        val show = Runnable {
            if (!revision.valid(gen)) return@Runnable
            pending = null
            runCatching {
                val panelChange = next.face == Face.PANEL || previous?.face == Face.PANEL
                val duration = when {
                    force || !unlocked || previous?.face==Face.LOCKED -> 0
                    panelChange -> if (next.face==Face.PANEL) config.panelMs else closeDuration(config.panelMs)
                    previous?.face == next.face && previous.card?.kind == next.card?.kind -> 0
                    next.face==Face.DETAIL -> config.animationMs("in",kind)
                    previous?.face==Face.DETAIL -> closeDuration(config.panelMs)
                    previous?.face==Face.CARD && next.face==Face.REST -> exitMs
                    else -> config.animationMs("in",kind)
                }
                draw(next, land, duration, gen)
            }.onFailure {
                remove()
                status=tr(R.string.lab_window_error)
                target=null
                if(next.face==Face.PANEL || next.face==Face.DETAIL) {
                    expanded=false
                    reconcile(true)
                }
            }
        }
        val wait=previous?.blockers?.maxOfOrNull {config.animationMs("wait",it)}
            ?: if(previous?.face==Face.CARD && next.face==Face.REST) config.animationMs("wait",kind) else 0
        if (previous?.face==Face.CARD && next.face==Face.REST && wait>0 && !force && unlocked) {
            pending=show
            handler.postDelayed(show,wait.toLong())
        } else if (unlocked && !force && !land && previous?.blockers?.isNotEmpty() == true && wait > 0) {
            remove()
            pending = show
            handler.postDelayed(show, wait.toLong())
        } else show.run()
    }
    private fun animate(view: View, from: Float, to: Float, ms: Int, gen: Long,
        startX: Float = .65f, startY: Float = .76f, end: () -> Unit = {}) {
        if (ms == 0) { view.alpha = to; view.scaleX = 1f; view.scaleY = 1f; end(); return }
        view.alpha = from
        animation = ValueAnimator.ofFloat(from, to).apply {
            duration = ms.toLong()
            interpolator = if (config.curve==0) LinearInterpolator() else PathInterpolator(.33f,.06f,.24f,1f)
            addUpdateListener {
                val v = it.animatedValue as Float
                view.alpha = v.coerceIn(0f, 1f)
                view.scaleX = startX + v * (1f - startX)
                view.scaleY = startY + v * (1f - startY)
            }
            doOnEnd { if (revision.valid(gen)) end() }
            start()
        }
    }
    private fun panel(value: Boolean) {
        val requested=value && config.expand && target?.face!=Face.LOCKED
        if(requested==expanded) return
        expanded = requested
        reconcile()
    }
    private fun settings(id: String = "") {
        panel(false)
        startActivity(Intent(this, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("target", id))
    }
    @Suppress("DEPRECATION")
    private fun draw(next: Decision, land: Boolean, duration: Int, gen: Long) {
        val metrics = wm.maximumWindowMetrics
        val full = metrics.bounds
        val sw = full.width()
        val sh = full.height()
        val lens = metrics.windowInsets.displayCutout?.boundingRects?.minByOrNull {
            abs((if (land) it.centerY() else it.centerX()) - (if (land) sh else sw) / 2)
        }
        val right = land && (lens?.let { it.centerX() > sw / 2 } ?: (wm.defaultDisplay.rotation == Surface.ROTATION_270))
        val menu = next.face == Face.PANEL
        val detail=next.face==Face.DETAIL
        val open=menu || detail
        val card = next.card
        val length = dp(card?.let { config.cardWidth(it.kind) } ?: config.width)
        val thickness = dp(config.height)
        val w = min(sw, if(detail) min(dp(412),(sw*.958f).roundToInt()) else if (menu) min(dp(392),(sw*.926f).roundToInt()).coerceAtLeast(1) else if (land) thickness else length)
        val safeTop=metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() or
            WindowInsets.Type.displayCutout()).top
        val h = if(detail) min(sh,dp(82)) else if (menu) min(sh-dp(12), if(land) dp(312) else (w*1.03f).roundToInt()).coerceAtLeast(1)
            else min(sh,if (land) length else thickness)
        val inset = dp(config.i("offset", 0))
        val shift = dp(config.i("xOffset", 0))
        val cx = lens?.centerX() ?: if (!land) sw/2 else if (right) sw-dp(20) else dp(20)
        val cy = lens?.centerY() ?: if (land) sh/2 else dp(20)
        val params = WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (open) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0), PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or (if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL)
                Gravity.END else Gravity.START)
            x = (if (!land) cx-w/2+shift else if (open) (if (right) sw-w-dp(6) else dp(6))
                else cx-w/2+(if (right) -inset else inset)).coerceIn(0,sw-w)
            y = (if (land) cy-h/2+shift else if (open) max(safeTop,cy+thickness/2)+dp(3) else cy-h/2+inset).coerceIn(0,sh-h)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
            if (Build.VERSION.SDK_INT>=34) setCanPlayMoveAnimation(false)
            title = "Island Lab"
        }
        val root = window ?: Capsule()
        val initialSurface=root.surface?.progress ?: 0f
        val end = RectF(params.x.toFloat(),params.y.toFloat(),(params.x+w).toFloat(),(params.y+h).toFloat())
        val from = RectF(root.shape)
        val morph = !from.isEmpty && duration>0 && from!=end
        val existing=root.getChildAt(0)
        val reuse=menu && morph && existing is PanelView && existing.layoutParams.width==w && existing.layoutParams.height==h
        val closing = morph && !menu && card==null
        val shrinking=morph && !open && existing is EventDetails && card!=null
        val keep=closing || reuse || shrinking
        if(open) root.panelBounds.set(end)
        val fadingPanel=morph && !menu && root.surface!=null
        if(!fadingPanel && !reuse) root.surface=if(menu && config.glass)
            PanelSurface(config,w.toFloat(),h.toFloat(),resources.displayMetrics.density) else null
        root.surface?.blurMix=surfaceWindow.mix
        val blurLimit=if(root.surface!=null) dp(config.blur.coerceIn(0,52)) else 0
        val useBlur=blurLimit>0 && runCatching { wm.isCrossWindowBlurEnabled }.getOrDefault(false)
        if(blurLimit==0) surfaceWindow.blur(0)
        val envelope=RectF(end)
        if (morph) {
            envelope.union(from)
            if(open && config.curve==2) {
                envelope.inset(-w*.014f,-h*.035f)
                envelope.intersect(0f,0f,sw.toFloat(),sh.toFloat())
            }
        }
        val finalParams=WindowManager.LayoutParams().apply { copyFrom(params) }
        params.x=floor(envelope.left).toInt()
        params.y=floor(envelope.top).toInt()
        params.width=ceil(envelope.right).toInt()-params.x
        params.height=ceil(envelope.bottom).toInt()-params.y
        val childX = end.left.toInt()-params.x
        val childY = end.top.toInt()-params.y
        val oldRadius = root.radius
        val priorAlpha=root.getChildAt(0)?.alpha ?: 1f
        val radius = if (menu) w*.083f else if(detail) h*.41f else min(w,h)*.5f
        if(!keep) root.removeAllViews()
        else {
            while(root.childCount>1) root.removeViewAt(1)
            if(existing is PanelView || existing is EventDetails) {
                val lp=existing.layoutParams as FrameLayout.LayoutParams
                lp.leftMargin=root.panelBounds.left.roundToInt()-params.x
                lp.topMargin=root.panelBounds.top.roundToInt()-params.y
                existing.requestLayout()
            }
        }
        if(detail && card!=null) {
            root.addView(EventDetails(this,card,headsetLevel) {panel(false)}, FrameLayout.LayoutParams(w,h).apply {
                leftMargin=childX;topMargin=childY
            })
        } else if (menu && !reuse) {
            root.addView(panelContent(land), FrameLayout.LayoutParams(w,h).apply {
                leftMargin=childX
                topMargin=childY
            })
        } else if (card != null) {
            val row = if(card.kind==Kind.HEADSET) BudsView(this).apply {
                val (shape,color)=HeadsetProfiles.resolveStyle(
                    lab.headsetProfiles,activeHeadsetId,config.headsetDefaultShape,config.headsetDefaultColor
                )
                setStyle(shape,color)
                if("sys:headset" in lab.signals) setLevel(headsetLevel)
            } else EventView(this,card)
            row.rotation = if (!land) 0f else if (right) 90f else -90f
            root.addView(row, FrameLayout.LayoutParams(if (land) h else w,if (land) w else h,Gravity.CENTER).apply {
                if (!land) { leftMargin=childX; topMargin=childY; gravity=Gravity.TOP or Gravity.START }
            })
        }
        root.cancelHold()
        root.contentDescription = if (open) tr(R.string.lab_close_panel) else card?.kind?.title ?: "Island Lab"
        root.importantForAccessibility=if(next.face==Face.LOCKED) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        if (next.face==Face.LOCKED || (!menu && !config.expand)) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            finalParams.flags = params.flags
        }
        val startingOpacity=if(from.isEmpty) 0f else root.alpha
        root.alpha=1f
        root.scaleX=1f
        root.scaleY=1f
        root.pivotX=params.width*.5f
        root.pivotY=params.height*.5f
        val child=root.getChildAt(if(shrinking) 1 else 0)
        val sourceAlpha=if(reuse || closing) priorAlpha else 0f
        val sourceScale=if(keep) existing?.scaleX ?: 1f else .76f
        val sourceY=if(keep) existing?.translationY ?: 0f else -dp(16).toFloat()
        val localBlur=config.panelBlur && config.blur>0 && (open || existing is PanelView || shrinking)
        var blurStep=-1
        fun paintFrame(t:Float, originX:Int=params.x, originY:Int=params.y, elapsed:Float=t) {
            val f=t.coerceIn(0f,if(open) 1.033f else 1f)
            fun lerp(a:Float,b:Float) = a+(b-a)*f
            root.shape.set(lerp(from.left,end.left),lerp(from.top,end.top),
                lerp(from.right,end.right),lerp(from.bottom,end.bottom))
            root.radius=lerp(oldRadius,radius)
            val intensity=surfaceProgress(initialSurface,menu,f)
            root.surface?.progress=intensity
            root.visible.set(root.shape)
            root.visible.offset(-originX.toFloat(),-originY.toFloat())
            if(morph && useBlur && elapsed<1f) {
                surfaceWindow.viewport(root.visible,(blurLimit*intensity).roundToInt(),root.radius)
            }
            if(child!=null && child.parent===root) {
                val reveal=when {
                    closing -> revealProgress(elapsed*1.18f)
                    shrinking -> revealProgress(elapsed*1.12f)
                    reuse -> f.coerceIn(0f,1f)
                    !open -> revealProgress(elapsed*.83f)
                    else -> revealProgress(elapsed*1.07f)
                }
                val a=if(closing) sourceAlpha*(1-reveal) else sourceAlpha+(1-sourceAlpha)*reveal
                if(shrinking) {
                    existing.alpha=priorAlpha*(1-reveal)
                    existing.scaleX=1-.42f*f
                    existing.scaleY=existing.scaleX
                }
                val scale=if(closing) sourceScale+(.60f-sourceScale)*f
                    else if(shrinking) .88f+.12f*reveal else sourceScale+(1f-sourceScale)*f
                child.translationY=if(land) 0f else if(closing) sourceY+(-dp(22)-sourceY)*f
                    else if(shrinking) 0f else sourceY*(1-f)
                val cardTransition=child is EventView && !open
                val fit=if(cardTransition) {
                    val along=if(land) root.visible.height()/child.layoutParams.width else root.visible.width()/child.layoutParams.width
                    val across=if(land) root.visible.width()/child.layoutParams.height else root.visible.height()/child.layoutParams.height
                    min(scale,min(along,across)).coerceIn(0f,1f)
                } else scale
                if(cardTransition) child.translationY=0f
                child.scaleX=fit
                child.scaleY=fit
                child.alpha=a
                val step=if(localBlur && a>.015f) ((1f-a)*5f).roundToInt().coerceIn(0,5) else 0
                if(step!=blurStep) {
                    blurStep=step
                    child.setRenderEffect(if(step>0) contentBlur[step] else null)
                }
            }
            root.invalidate()
        }
        paintFrame(if(morph) 0f else 1f)
        overlayFocusable=false
        lastWindowParams=params
        surfaceWindow.update(root,params)
        window=root
        if(!morph) surfaceWindow.viewport(null,if(menu) blurLimit else 0,radius)
        if(morph) {
            val spring=if((closing || shrinking) && config.curve==2) PathInterpolator(.34f,.04f,.15f,1f)
                else if(!open && !closing && config.curve!=0) PathInterpolator(.32f,.04f,.21f,1f)
                else morphCurve(config.curve)
            val frames=Choreographer.getInstance()
            var first=-1L
            val transition=object: Choreographer.FrameCallback {
                override fun doFrame(time:Long) {
                    if (!revision.valid(gen) || root!==window || frame!==this) return
                    if(first<0L) first=time
                    val elapsed=((time-first)/(duration*1_000_000f)).coerceIn(0f,1f)
                    if(elapsed<1f) {
                        runCatching {
                            paintFrame(spring.getInterpolation(elapsed),elapsed=elapsed)
                            frames.postFrameCallback(this)
                        }.onFailure {
                            frame=null
                            remove()
                            target=null
                            reconcile(true)
                        }
                        return
                    }
                    frame=null
                    if (refreshAfterOpen && menu && expanded) {
                        reconcile(true)
                        return
                    }
                    if (closing) root.removeAllViews()
                    if(shrinking) root.removeView(existing)
                    if(fadingPanel) root.surface=null
                    runCatching {
                        paintFrame(1f,finalParams.x,finalParams.y)
                        if (child!=null && !closing && (childX!=0 || childY!=0)) {
                            (child.layoutParams as FrameLayout.LayoutParams).apply { leftMargin=0;topMargin=0 }
                            child.requestLayout()
                        }
                        if ((params.width!=w || params.height!=h || params.x!=finalParams.x || params.y!=finalParams.y)) {
                            if(overlayFocusable) finalParams.flags=finalParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                            lastWindowParams=finalParams
                            surfaceWindow.update(root,finalParams)
                        }
                        surfaceWindow.viewport(null,if(menu) blurLimit else 0,radius)
                    }.onFailure { remove(); target=null }
                }
            }
            frame=transition
            root.doOnPreDraw { if(frame===transition) frames.postFrameCallback(transition) }
        } else if (duration>0 && startingOpacity<1f) animate(root,startingOpacity,1f,duration.coerceAtLeast(300),gen)
    }
    private val contentBlur by lazy {
        Array(6) { step ->
            val radius=step.coerceAtLeast(1)*resources.displayMetrics.density*1.25f
            RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.DECAL)
        }
    }
    private fun panelContent(land:Boolean) = PanelView(
        context = this,
        config = config,
        land = land,
        startPage = currentPage,
        icons = shortcuts.associate { it.id to (it.title to it.icon) },
        widget = ::getWidget,
        launch = { id,size ->
            panel(false)
            val result=launchTarget(id,size ?: WindowSize.selected(config.s("launch."+id)))
            if(!result.startsWith(tr(R.string.lab_request_sent))) Toast.makeText(this,result,Toast.LENGTH_SHORT).show()
        },
        settings = ::settings,
        close = { panel(false) },
        changed = { currentPage=it },
        rotationMode = lab.rotationMode,
        onQuickSearch = { query ->
            panel(false)
            val result=openQuickSearch(query,config.searchEngine)
            if(result==tr(R.string.lab_couldn_t_open_browser)) Toast.makeText(this,result,Toast.LENGTH_SHORT).show()
        },
        onWeather = {
            panel(false)
            val result=openWeatherShortcut()
            if(result==tr(R.string.lab_couldn_t_open_weather)) Toast.makeText(this,result,Toast.LENGTH_SHORT).show()
        },
        onRotationChange = { mode ->
            lab.requestRotation(mode)
        },
        onFocusRequest = ::setOverlayFocusable
    )
}
