package studio.evk.islandlab

enum class Rule(private val labelText: () -> String) { AUTO({ tr(R.string.lab_auto) }), YIELD({ "Xiaomi" }), OWN({ tr(R.string.lab_custom) }), IGNORE({ tr(R.string.lab_off_205) });

    val label: String get() = labelText()
}

enum class Kind(private val titleText: () -> String, val byApp: Boolean, val defaultRule: Rule, val icon: Mark) {
    MUSIC({ tr(R.string.lab_music) }, true, Rule.YIELD, Mark.MUSIC),
    TIMER({ tr(R.string.lab_timer) }, true, Rule.YIELD, Mark.TIMER),
    WATCH({ tr(R.string.lab_stopwatch) }, true, Rule.YIELD, Mark.WATCH),
    ALARM({ tr(R.string.lab_alarm) }, false, Rule.YIELD, Mark.ALARM),
    VOICE({ tr(R.string.lab_recorder) }, true, Rule.YIELD, Mark.VOICE),
    CODEX({ "Codex" }, true, Rule.YIELD, Mark.CODEX),
    CALL({ tr(R.string.lab_calls) }, false, Rule.AUTO, Mark.CALL),
    HOTSPOT({ tr(R.string.lab_hotspot) }, false, Rule.YIELD, Mark.HOTSPOT),
    LIVE({ tr(R.string.lab_other_live_updates) }, true, Rule.YIELD, Mark.LIVE),
    TORCH({ tr(R.string.lab_flashlight) }, false, Rule.YIELD, Mark.TORCH),
    POWER({ tr(R.string.lab_charging) }, false, Rule.YIELD, Mark.POWER),
    SILENT({ tr(R.string.lab_sound_silent) }, false, Rule.YIELD, Mark.SILENT),
    HEADSET({ tr(R.string.lab_earbuds) }, false, Rule.OWN, Mark.HEADSET),
    DOWNLOAD({ tr(R.string.lab_downloads) }, false, Rule.OWN, Mark.DOWNLOAD),
    RECORD({ tr(R.string.lab_screen_recording) }, false, Rule.OWN, Mark.RECORD);

    val title: String get() = titleText()

    val supportsCard get() = this == CALL || this == HEADSET || this == DOWNLOAD || this == RECORD
    val choices get() = Rule.entries.filter { it != Rule.OWN || supportsCard }
}

data class Signal(
    val kind: Kind, val owner: String = "", val detail: String = "",
    val promoted: Boolean = false, val since:Long=0L,
    val key:String="", val incoming:Boolean=false
)
enum class Face { HIDDEN, LOCKED, REST, CARD, PANEL, DETAIL }
data class Decision(val face: Face, val blockers: Set<Kind> = emptySet(), val card: Signal? = null)

fun decide(
    enabled: Boolean, unlocked: Boolean, landscape: Boolean,
    expanded: Boolean, signals: Collection<Signal>, rules: (Signal) -> Rule
): Decision {
    if (!enabled) return Decision(Face.HIDDEN)
    if (!unlocked) return Decision(Face.LOCKED)
    val blocked = mutableSetOf<Kind>()
    var card: Signal? = null
    for (event in signals) {
        when (rules(event)) {
            Rule.YIELD -> blocked.add(event.kind)
            Rule.AUTO -> if (event.promoted || event.kind==Kind.MUSIC) blocked.add(event.kind)
                else if(event.kind==Kind.CALL) card=event
            Rule.OWN -> if (!event.kind.supportsCard) blocked.add(event.kind)
                else if (card == null || event.kind == Kind.CALL || card.kind != Kind.CALL) card = event
            Rule.IGNORE -> Unit
        }
    }
    return when {
        !landscape && blocked.isNotEmpty() -> Decision(Face.HIDDEN, blocked)
        expanded && card!=null -> Decision(Face.DETAIL,card=card)
        expanded -> Decision(Face.PANEL)
        card != null -> Decision(Face.CARD, card = card)
        else -> Decision(Face.REST)
    }
}

class Deadlines(private val post: (Runnable, Long) -> Unit, private val remove: (Runnable) -> Unit) {
    private val jobs = mutableMapOf<String, Runnable>()
    fun cancel(id: String) { jobs.remove(id)?.let(remove) }
    fun clear() { jobs.values.forEach(remove); jobs.clear() }
    fun once(id: String, ms: Int, action: () -> Unit) {
        if (id in jobs) return
        if (ms <= 0) return action()
        val job = object : Runnable {
            override fun run() {
                if (jobs[id] !== this) return
                jobs.remove(id)
                action()
            }
        }
        jobs[id] = job
        post(job, ms.toLong())
    }
}

class Revision {
    private var current = 0L
    fun next() = ++current
    fun valid(value: Long) = current == value
}

enum class WindowSize(private val labelText: () -> String, val code: String) {
    PHONE({ tr(R.string.lab_large) }, "phone_size"),
    STANDARD({ tr(R.string.lab_tall) }, "standard"),
    LARGE({ tr(R.string.lab_large_vertical) }, "large"),
    MAX({ tr(R.string.lab_max) }, "fullscreen"),
    SQUARE({ tr(R.string.lab_square) }, "half_right"),
    APP({ tr(R.string.lab_open_as_app) }, "launcher");

    val label: String get() = labelText()

    companion object {
        fun selected(value: String) = saved(value) ?: PHONE
        fun saved(value: String): WindowSize? {
            val key = if (value.startsWith("TASKBAR,")) value.substringAfter(',').substringBefore(',') else value
            return when(key) {
                "SECOND" -> SQUARE
                "FIRST","NORMAL" -> PHONE
                else -> entries.firstOrNull { it.name == key }
            }
        }
    }
}

data class WindowBox(val left:Int,val top:Int,val right:Int,val bottom:Int)
fun centeredWindow(area: WindowBox, density: Float): WindowBox {
    val width=(area.right-area.left).coerceAtLeast(1)
    val height=(area.bottom-area.top).coerceAtLeast(1)
    val w=minOf((340*density).toInt(),width*84/100).coerceAtLeast(1)
    val h=minOf((570*density).toInt(),height*79/100).coerceAtLeast(1)
    val x=area.left+(width-w)/2
    val y=area.top+(height-h)/2
    return WindowBox(x,y,x+w,y+h)
}
