package studio.evk.islandlab

import android.app.Notification
import android.media.session.MediaSession
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject

class EventListener : NotificationListenerService() {
    private val cards=mutableMapOf<String,Notification>()
    fun record(signal:Signal):Notification? = if(lab.signals[signal.key]?.kind==signal.kind) cards[signal.key] else null
    private var lastDnd: Int? = null
    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        if (lastDnd != null && lastDnd != interruptionFilter && lab.listener === this) {
            lab.signal("sys:sound", Signal(Kind.SILENT), lab.config.pulseMs)
        }
        lastDnd = interruptionFilter
    }

    override fun onListenerConnected() {
        lastDnd = currentInterruptionFilter
        lab.listener = this
        sync()
    }


    fun sync() {
        lab.music.sync()
        if(lab.config.enabled) refresh() else { cards.clear();lab.clear("n:") }
    }

    fun refresh() {
        if (!lab.config.enabled || lab.listener !== this) return
        runCatching {
            val active = activeNotifications.orEmpty()
            val keys = active.mapTo(mutableSetOf()) { "n:" + it.key }
            cards.keys.retainAll(keys)
            lab.signals.keys.filter { it.startsWith("n:") && it !in keys }.forEach { lab.signal(it, null) }
            lab.music.keepNotifications(active.map { it.key }.toSet())
            active.forEach { onNotificationPosted(it) }
        }
        lab.music.wake()
    }


    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!lab.config.enabled || lab.listener !== this) return
        val token = runCatching { sbn.notification.extras?.getParcelable(
            Notification.EXTRA_MEDIA_SESSION,MediaSession.Token::class.java) }.getOrNull()

        lab.music.notification(sbn.key,token)
        val key = "n:" + sbn.key
        val value = runCatching { classify(sbn) }.getOrNull()
        if(value!=null && value.kind.supportsCard) cards[key]=sbn.notification else cards.remove(key)
        lab.signal(key, value)
    }

    private fun classify(sbn: StatusBarNotification): Signal? {
        val n = sbn.notification
        val pkg = sbn.packageName
        if (pkg == packageName || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val extra = n.extras ?: return null
        if (extra.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
            n.category == Notification.CATEGORY_MISSED_CALL) return null
        val island = extra.getString("miui.focus.param")?.takeIf { it.length < 65536 }?.let {
            runCatching { JSONObject(it).optJSONObject("param_v2")?.optJSONObject("param_island") }.getOrNull()
        }
        if (island?.optBoolean("dismissIsland") == true) return null
        val live = island != null || (android.os.Build.VERSION.SDK_INT >= 36 &&
            n.flags and Notification.FLAG_PROMOTED_ONGOING != 0)
        val clock = pkg.contains("deskclock") || pkg.endsWith(".clock")
        val channel = n.channelId.orEmpty().lowercase()
        val ongoing = sbn.isOngoing
        val max = extra.getInt(Notification.EXTRA_PROGRESS_MAX)
        val progress = extra.getInt(Notification.EXTRA_PROGRESS)
        val isProgress=max>0 && progress in 0 until max
        val indeterminate=extra.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        fun caption()=listOf(Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT).joinToString(" ") { extra.getCharSequence(it)?.take(300)?.toString().orEmpty() }
        val callType=extra.getInt("android.callType",0)
        if(pkg=="com.android.systemui" || pkg=="com.miui.powerkeeper" || pkg=="com.miui.securitycenter") {
            if(System.currentTimeMillis()-sbn.postTime in 0..4500 && ("charge" in channel || "battery" in channel || "charging" in channel)) lab.overlay?.powerLabel(caption())
        }
        val incoming=callType==1 || (callType!=2 && n.category==Notification.CATEGORY_CALL &&
            isIncoming(callType,n.actions.orEmpty().map {it.title?.toString().orEmpty()},caption()))
        val kind = when {
            callType in 1..3 || n.category == Notification.CATEGORY_CALL || extra.getString(Notification.EXTRA_TEMPLATE) == Notification.CallStyle::class.java.name -> Kind.CALL
            clock && (n.category == Notification.CATEGORY_STOPWATCH || "stopwatch" in channel) -> Kind.WATCH
            clock && "timer" in channel -> Kind.TIMER
            clock && (n.category == Notification.CATEGORY_ALARM || "alarm" in channel) -> {
                val buttons=n.actions.orEmpty().joinToString(" ") { it.title ?: "" }
                if(!ringingAlarm(caption(),buttons,n.fullScreenIntent!=null)) return null
                Kind.ALARM
            }
            clock && extra.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) -> Kind.TIMER
            clock && ongoing && extra.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) -> Kind.WATCH
            pkg == "com.openai.chatgpt" && ("codex" in channel || caption().contains("codex",true)) -> {
                if(!activeCodex(caption(),live,isProgress || indeterminate)) return null
                Kind.CODEX
            }
            ongoing && ("screenrec" in pkg || "screen_record" in pkg || "recording_screen" in channel ||
                "screen_record" in channel || "screenrecord" in channel || "screen_rec" in channel) -> Kind.RECORD
            ongoing && ("soundrecorder" in pkg || "voicerecorder" in pkg) -> Kind.VOICE
            isCalendarSource(pkg,channel) -> return null
            (pkg == "android" || pkg == "com.android.systemui" || pkg.contains("tethering")) &&
                ("hotspot" in channel || "tether" in channel) -> Kind.HOTSPOT
            (isProgress || indeterminate) && (ongoing || n.category == Notification.CATEGORY_PROGRESS || "download" in channel) &&
                ("download" in channel || "download" in pkg || pkg=="com.android.vending" ||
                    "browser" in pkg || "vivaldi" in pkg || "opera" in pkg || "chrome" in pkg || "firefox" in pkg ||
                    caption().contains("скачив",true) || caption().contains("download",true)) -> Kind.DOWNLOAD
            live -> Kind.LIVE
            else -> return null
        }
        val detail = when(kind) {
            Kind.DOWNLOAD -> if(isProgress) "${progress * 100L / max}%" else "…"
            Kind.CALL -> if(incoming) tr(R.string.lab_call) else tr(R.string.lab_call_36)
            else -> ""
        }
        val key="n:"+sbn.key
        val old=lab.signals[key]
        val since=if(kind==Kind.RECORD || kind==Kind.CALL) {
            old?.takeIf {it.kind==kind && it.incoming==incoming}?.since ?: run {
                val elapsed=android.os.SystemClock.elapsedRealtime()
                val age=System.currentTimeMillis()-n.`when`
                if(extra.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && age in 0..elapsed) elapsed-age else elapsed
            }
        } else 0L
        return Signal(kind,pkg,detail,live,since,if(kind.supportsCard) key else "",kind==Kind.CALL && incoming)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (lab.listener !== this) return

        cards.remove("n:"+sbn.key)
        lab.music.notification(sbn.key,null)
        lab.signal("n:" + sbn.key, null)
    }
    private fun disconnect() {
        if(lab.listener!==this) return
        cards.clear()
        lab.listener=null
        lab.clear("n:")
        lab.music.keepNotifications(emptySet())
        lab.music.sync()
    }
    override fun onListenerDisconnected() { disconnect() }
    override fun onDestroy() { disconnect(); super.onDestroy() }
}
