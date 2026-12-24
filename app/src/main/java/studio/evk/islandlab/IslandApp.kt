package studio.evk.islandlab

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.core.content.edit

val Context.lab get() = applicationContext as IslandApp
class IslandApp : Application() {
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("lab", MODE_PRIVATE) }
    var config by mutableStateOf(Options())
        private set
    var widgetRevision by mutableIntStateOf(0)
    val widgetHost by lazy { WidgetHostHub(this) }
    var rotationMode by mutableStateOf(RotationMode.SYSTEM)
        private set
    var headsetProfiles by mutableStateOf<List<HeadsetProfile>>(emptyList())
        private set
    var activeHeadsetId by mutableStateOf<String?>(null)
    val music by lazy { MusicMonitor(this) }
    var overlay by mutableStateOf<IslandService?>(null)
    var listener by mutableStateOf<EventListener?>(null)
    val signals = mutableStateMapOf<String, Signal>()
    private val alarms = Deadlines({ job, ms -> main.postDelayed(job, ms) }, main::removeCallbacks)
    override fun onConfigurationChanged(newConfig:android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        DisplayText.changed(newConfig)
    }
    override fun onCreate() {
        super.onCreate()
        DisplayText.init(this)
        val isFreshInstall = !prefs.contains("grid") && !prefs.contains("favorites") &&
            !prefs.contains("widget") && !prefs.contains("rules08") && !prefs.contains("rules09") &&
            !prefs.contains("enabled")
        if (prefs.contains("hidden") || prefs.contains("swipe")) prefs.edit { remove("hidden"); remove("swipe") }
        if (prefs.contains("inPlayer")) prefs.edit { remove("inPlayer") }
        if (prefs.contains("autostart")) prefs.edit { remove("autostart") }
        if (!prefs.getBoolean("rules08",false)) prefs.edit {
            for ((key,value) in prefs.all) {
                if(!key.startsWith("pkg.") && !key.startsWith("rule.")) continue
                val kind=Kind.entries.find { it.name==key.substringAfter('.').substringBefore('.') } ?: continue
                if(!kind.supportsCard && (value==Rule.OWN.ordinal || value==Rule.AUTO.ordinal)) remove(key)
            }
            if(prefs.getInt("charge",0)==6400) remove("charge")
            if(prefs.getInt("pulse",0)==2600) remove("pulse")
            putBoolean("rules08",true)
        }
        if(!prefs.getBoolean("rules09",false)) prefs.edit {
            for((key,value) in prefs.all) {
                if(key.startsWith("rule.") || key.startsWith("pkg.")) {
                    if(value==Rule.IGNORE.ordinal && key.startsWith("rule.")) {
                        when(val name=key.substringAfter('.')) {
                            "CALL" -> { putBoolean("callIncoming",false);putBoolean("callActive",false) }
                            "HEADSET","RECORD","DOWNLOAD" -> putBoolean("enabled."+name,false)
                        }
                    }
                    remove(key)
                }
            }
            putBoolean("rules09",true)
        }
        if (isFreshInstall) {
            val starter = buildStarterGrid()
            prefs.edit { putString("grid", starter.encode()) }
        }
        headsetProfiles = HeadsetProfiles.decode(prefs.getString("headsetProfiles", "").orEmpty())
        config = Options(prefs.all.filterValues { it != null }.mapValues { it.value!! })
    }
    fun requestRotation(mode: RotationMode) {
        if (mode!=RotationMode.SYSTEM && (overlay==null || !config.enabled)) return
        rotationMode = mode
        overlay?.applyRotationMode(mode)
    }
    internal fun resetRotationState() {
        rotationMode = RotationMode.SYSTEM
    }
    fun rememberHeadset(id: String, name: String) {
        activeHeadsetId = id
        val next = HeadsetProfiles.record(
            headsetProfiles, id, name, config.headsetDefaultShape, config.headsetDefaultColor
        )
        if (next != headsetProfiles) {
            headsetProfiles = next
            prefs.edit { putString("headsetProfiles", HeadsetProfiles.encode(next)) }
        }
    }
    fun updateHeadset(id: String, shape: HeadsetShape, color: HeadsetColor) {
        val next = HeadsetProfiles.update(headsetProfiles, id, shape, color)
        if (next != headsetProfiles) {
            headsetProfiles = next
            prefs.edit { putString("headsetProfiles", HeadsetProfiles.encode(next)) }
            overlay?.applyHeadsetStyle(id)
        }
    }
    fun removeHeadset(id: String) {
        val next = HeadsetProfiles.remove(headsetProfiles, id)
        if (next != headsetProfiles) {
            headsetProfiles = next
            prefs.edit { putString("headsetProfiles", HeadsetProfiles.encode(next)) }
            if (activeHeadsetId == id) activeHeadsetId = null
            overlay?.applyHeadsetStyle(null)
        }
    }
    fun layout(grid:PanelGrid) = set("grid",grid.encode())
    fun set(key: String, value: Any) {
        if (config.data[key] == value) return
        prefs.edit {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is String -> putString(key, value)
                else -> error("Unsupported preference")
            }
        }
        config = Options(config.data + (key to value))
        if (key=="grid" && rotationMode!=RotationMode.SYSTEM && config.grid.find(ROTATION_KEY)==null)
            requestRotation(RotationMode.SYSTEM)
        if (key == "enabled") {
            if (value == false) {
                rotationMode = RotationMode.SYSTEM
                alarms.clear()
                signals.clear()
            }
            listener?.sync() ?: music.sync()
        }
        if (key == "headsetDefaultShape" || key == "headsetDefaultColor") {
            overlay?.applyHeadsetStyle(activeHeadsetId)
        }
        if (key.startsWith("rule.") || key.startsWith("pkg.")) listener?.refresh()
        overlay?.settingsChanged(key)
    }
    fun signal(id: String, value: Signal?, timeout: Int = 0) {
        alarms.cancel(id)
        if (!config.enabled) return
        val was = signals[id]
        if (was != value) {
            if (value == null) signals.remove(id) else signals[id] = value
            overlay?.reconcile()
        }
        if (value != null && timeout > 0) expire(id, timeout)
    }
    fun expire(id: String, timeout: Int) {
        if (id in signals) alarms.once(id, timeout) { signal(id, null) }
    }
    fun clear(prefix: String) = signals.keys.filter { it.startsWith(prefix) }.forEach { signal(it, null) }
}

data class Options(val data: Map<String, Any> = emptyMap()) {
    fun b(k: String, default: Boolean = false) = data[k] as? Boolean ?: default
    fun i(k: String, default: Int) = data[k] as? Int ?: default
    fun s(k: String, default: String = "") = data[k] as? String ?: default
    val enabled get() = b("enabled")
    val width get() = i("width", 94)
    val height get() = i("height", 32)
    val inMs get() = i("in", 410)
    val outMs get() = i("out", 185)
    val waitMs get() = i("wait", 280)
    val panelMs get() = i("panel", 520)
    val chargeMode get() = i("chargeMode",0).coerceIn(0,3)
    val chargeMs get() = i("charge", 4300)
    val fastMs get() = i("fastCharge",4600)
    val maxMs get() = i("maxCharge",5500)
    val torchMs get() = i("torchStart",100)
    fun powerMs(watts:Int) = durationFor(chargeHint(0,watts,0))
    val headsetWidth get() = cardWidth(Kind.HEADSET)
    fun cardWidth(kind:Kind):Int {
        val default=when(kind) {
            Kind.HEADSET -> (width*1.96f).toInt().coerceIn(146,236)
            Kind.CALL -> 192
            Kind.RECORD -> 165
            else -> 184
        }
        return i("cardWidth.${kind.name}",default).coerceIn(128,260)
    }
    val headsetMs get() = i("headset", 5000)
    val headsetDefaultShape get() = HeadsetShape.fromCode(s("headsetDefaultShape", HeadsetShape.STEM.code))
    val headsetDefaultColor get() = HeadsetColor.fromCode(s("headsetDefaultColor", HeadsetColor.WHITE.code))
    val searchEngine get() = SearchEngine.fromCode(s("searchEngine", SearchEngine.GOOGLE.code))
    val pulseMs get() = i("pulse", 1700)
    val curve get() = i("curve", 2)
    val expand get() = b("expand", true)
    val grid by lazy {
        if(data.containsKey("grid")) PanelGrid.decode(s("grid"))
        else PanelGrid.migrate(s("favorites"),i("widget",-1))
    }
    val favorites get()=grid.tiles.filter { it.app }.map { it.key }
    val labels get()=b("labels",true)
    val iconScale get()=i("iconScale",100).coerceIn(85,135)
    val glass get()=b("glass",true)
    val tint get()=i("tint",0xffb8404e.toInt())
    val amount get()=i("amount",62)
    val panelBlur get()=glass && b("panelBlur",i("blur",28)>0)
    val blur get()=if(panelBlur) i("blur",28).takeIf { it>0 } ?: 28 else 0
    val drawerLabels get()=b("drawerLabels",true)
    fun rule(event: Signal): Rule {
        if(event.kind==Kind.CALL && !b(if(event.incoming) "callIncoming" else "callActive",true)) return Rule.IGNORE
        if(event.kind.supportsCard && !b("enabled."+event.kind.name,true)) return Rule.IGNORE
        val base = i("rule." + event.kind.name, event.kind.defaultRule.ordinal)
        val index = i("pkg." + event.kind.name + "." + event.owner, -1)
        return Rule.entries.getOrNull(if (index < 0) base else index) ?.takeIf { it!=Rule.OWN || event.kind.supportsCard } ?: event.kind.defaultRule
    }
}
