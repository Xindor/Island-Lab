package studio.evk.islandlab

import android.app.NotificationManager
import android.content.ComponentName
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.*
import android.os.*
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.*

class MusicMonitor(private val lab:IslandApp) {
    private val component=ComponentName(lab,EventListener::class.java)
    private val sessions by lazy { lab.getSystemService(MediaSessionManager::class.java) }
    private val access by lazy { lab.getSystemService(NotificationManager::class.java) }
    var running by mutableStateOf(false)
        private set
    private var rebindAfter=0L
    private fun authorized() = runCatching { access.isNotificationListenerAccessGranted(component) }.getOrDefault(false)
    private fun enabled() = lab.config.enabled && (lab.overlay!=null || lab.listener!=null) &&
        (lab.listener!=null || authorized())

    private val tracked = mutableMapOf<MediaSession.Token, Track>()
    private val main = Handler(Looper.getMainLooper())
    private val deadlines = Deadlines({ job, ms -> main.postDelayed(job, ms) }, main::removeCallbacks)
    private val notificationTokens = mutableMapOf<String,MediaSession.Token>()
    private val audio by lazy { lab.getSystemService(AudioManager::class.java) }
    private var audioSubscribed = false
    private val settle=Runnable { sample() }
    private val audioChanges=object: AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            wake()
        }
    }
    fun wake() {
        if (!lab.config.enabled) return
        if (!running) { sync(); return }
        sample()
        main.removeCallbacks(settle)
        main.postDelayed(settle,85L)
        schedule()
    }
    private var nextId = 0
    private var subscribed = false
    private val changed = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        if (subscribed && running) { reconcilePlayers(list.orEmpty()); schedule() }
    }


    fun sync() {
        if (!enabled()) { release(); return }
        running=true
        subscribe()
        wake()
    }
    private fun subscribe() {
        if(lab.listener==null && SystemClock.elapsedRealtime()>=rebindAfter && authorized()) {
            rebindAfter=SystemClock.elapsedRealtime()+15000L
            runCatching { NotificationListenerService.requestRebind(component) }
        }
        if (!subscribed) {
            runCatching {
                sessions.addOnActiveSessionsChangedListener(changed, component)
                subscribed = true
            }
        }
        if (!audioSubscribed) audioSubscribed=runCatching {
            audio.registerAudioPlaybackCallback(audioChanges,main)
        }.isSuccess

    }
    private val check = object: Runnable {
        override fun run() {
            if (!running) return
            if (!enabled()) { release(); return }
            if (!subscribed || lab.listener==null) subscribe()
            if (lab.getSystemService(PowerManager::class.java).isInteractive) {
                sample()
                schedule()
            } else main.postDelayed(this,5000L)
        }
    }
    private fun schedule() {
        main.removeCallbacks(check)
        if (lab.config.enabled && running)
            main.postDelayed(check, if (tracked.isEmpty()) 650L else 340L)
    }
    fun sample() {
        if (!lab.config.enabled || !running) return
        runCatching { sessions.getActiveSessions(component) }
            .onSuccess { reconcilePlayers(it) }
            .onFailure {
                reconcilePlayers(tracked.values.map { track -> track.controller })
            }
    }


    fun keepNotifications(keys:Set<String>) { notificationTokens.keys.retainAll(keys) }
    fun notification(id:String,token:MediaSession.Token?) {
        if(!running) return
        val old=notificationTokens.remove(id)
        if(token!=null) notificationTokens[id]=token
        if(token!=old) wake() else if(token!=null) tracked[token]?.read()
    }

    private inner class Track(val controller: MediaController) : MediaController.Callback() {
        val token = controller.sessionToken
        val key = "m:" + nextId++
        var registered = false
        var sampled: Playback? = null
            private set
        val gate = PlaybackGate(deadlines,key) { playing ->
            lab.signal(key, if (playing) Signal(Kind.MUSIC,controller.packageName) else null)
        }
        fun read() {
            if (!registered) registered = runCatching { controller.registerCallback(this,main) }.isSuccess
            onPlaybackStateChanged(runCatching { controller.playbackState }.getOrNull())
        }
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (tracked[token] !== this || !running) return
            val status = if (state == null) Playback.LOST else when (state.state) {
                PlaybackState.STATE_PLAYING, PlaybackState.STATE_FAST_FORWARDING,
                PlaybackState.STATE_REWINDING -> Playback.PLAYING
                PlaybackState.STATE_PAUSED -> Playback.PAUSED
                PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
                PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
                PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> Playback.TRANSITION
                else -> Playback.STOPPED
            }
            sampled=status
            gate.update(status)
            if(status!=Playback.LOST && "m:audio" in lab.signals) lab.signal("m:audio",null)
        }
        override fun onSessionDestroyed() {
            if (tracked[token] === this) {
                notificationTokens.values.removeAll { it == token }
                drop(token)
                main.post { sample() }
            }
        }
    }
    private fun drop(token: MediaSession.Token, immediate: Boolean=false) {
        val track=tracked.remove(token) ?: return
        runCatching { track.controller.unregisterCallback(track) }
        if (immediate || !track.gate.active) track.gate.close()
        else {
            track.gate.update(Playback.LOST)
        }
    }
    private fun reconcilePlayers(list: List<MediaController>) {
        if (!lab.config.enabled || !running) return
        val current=list.associateByTo(mutableMapOf()) { it.sessionToken }
        for (token in notificationTokens.values.toSet()) {
            if (token !in current) runCatching {
                current[token]=tracked[token]?.controller ?: MediaController(lab,token)
            }
        }
        for ((token,controller) in current) {
            val track=tracked.getOrPut(token) { Track(controller) }
            track.read()
        }
        tracked.keys.toList().filterNot { it in current }.forEach { drop(it) }
        val candidates = tracked.filterKeys { it in notificationTokens.values }.values
        val owner = if (tracked.values.none { it.gate.active } && candidates.size==1 &&
            runCatching { audio.isMusicActive }.getOrDefault(false)) {
            val candidate=candidates.single()
            fallbackOwner(candidate.controller.packageName,candidate.sampled)
        } else null
        lab.signal("m:audio",owner?.let { Signal(Kind.MUSIC,it) })
    }


    private fun release() {
        if (!running) return
        running=false
        if (subscribed) runCatching { sessions.removeOnActiveSessionsChangedListener(changed) }
        subscribed = false
        main.removeCallbacks(check)
        main.removeCallbacks(settle)
        if(audioSubscribed) runCatching { audio.unregisterAudioPlaybackCallback(audioChanges) }
        audioSubscribed=false
        notificationTokens.clear()
        tracked.keys.toList().forEach { drop(it,true) }
        deadlines.clear()
        lab.clear("m:")

    }
}
