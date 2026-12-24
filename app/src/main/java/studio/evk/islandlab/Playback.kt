package studio.evk.islandlab

fun fallbackOwner(owner:String, state:Playback?): String? =
    owner.takeIf { it.isNotBlank() && state==Playback.LOST }

enum class Playback { PLAYING, PAUSED, TRANSITION, STOPPED, LOST }

class PlaybackGate(
    private val deadlines: Deadlines, private val key: String,
    private val publish: (Boolean) -> Unit
) {
    var active = false
        private set
    private var last: Playback? = null

    fun update(state: Playback) {
        if (state == last) return
        last = state
        deadlines.cancel(key)
        if (state == Playback.PLAYING) {
            if (!active) {
                active = true
                publish(true)
            }
            return
        }
        if (!active || state == Playback.PAUSED) return
        val grace = when (state) {
            Playback.TRANSITION -> 3000
            Playback.LOST -> 320
            else -> 120
        }
        deadlines.once(key, grace) {
            active = false
            publish(false)
        }
    }

    fun close() {
        deadlines.cancel(key)
        if (active) publish(false)
        active = false
        last = null
    }
}
