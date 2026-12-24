package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class PlaybackTest {
    // Keep cancelled callbacks to deliberately simulate a stale callback already dequeued.
    private val callbacks=mutableListOf<Pair<Runnable,Long>>()
    private val deadlines=Deadlines({ job,ms -> callbacks.add(job to ms) },{})
    private val active=mutableSetOf<String>()
    private fun player(id:String)=PlaybackGate(deadlines,id) { on ->
        if (on) active.add(id) else active.remove(id)
    }
    private val music=player("a")
    private fun play(state: Playback) = music.update(state)

    @Test fun refreshedPlayingDoesNotExpireDuringPlayback() {
        play(Playback.PLAYING)
        play(Playback.TRANSITION)
        assertEquals(3000L,callbacks.single().second)
        play(Playback.PLAYING)
        callbacks.single().first.run()
        assertTrue(music.active)
    }
    @Test fun pauseIsHeldUntilSessionEnds() {
        play(Playback.PLAYING)
        repeat(10) { play(Playback.PAUSED) }
        assertTrue(callbacks.isEmpty())
        assertTrue(music.active)
        play(Playback.STOPPED)
        callbacks.single().first.run()
        assertFalse(music.active)
    }
    @Test fun stoppedThenPlayingDoesNotFlash() {
        play(Playback.PLAYING)
        play(Playback.STOPPED)
        assertEquals(120L,callbacks.single().second)
        play(Playback.PLAYING)
        callbacks.single().first.run()
        assertTrue(music.active)
    }
    @Test fun lostControllerDoesNotRemoveReplacement() {
        play(Playback.PLAYING)
        play(Playback.LOST)
        assertEquals(320L,callbacks.single().second)
        val second=player("b")
        second.update(Playback.PLAYING)
        callbacks.single().first.run()
        assertEquals(setOf("b"),active)
        second.close()
        assertTrue(active.isEmpty())
    }
    @Test fun transitionFollowedByPauseCancelsDeadline() {
        play(Playback.PLAYING)
        play(Playback.TRANSITION)
        play(Playback.PAUSED)
        callbacks.first().first.run()
        assertTrue(music.active)
        assertEquals(1,callbacks.size)
    }
    @Test fun discoveringPausedSessionsDoesNotHideCapsule() {
        play(Playback.PAUSED)
        play(Playback.LOST)
        play(Playback.TRANSITION)
        assertTrue(active.isEmpty())
        assertTrue(callbacks.isEmpty())
    }
    @Test fun pauseThenResumeAndLost() {
        play(Playback.PLAYING)
        play(Playback.PAUSED)
        play(Playback.PLAYING)
        assertTrue(music.active)
        play(Playback.LOST)
        callbacks.single().first.run()
        assertFalse(music.active)
    }
    @Test fun chargingIsIndependentOfHeadphonesAndSound() {
        val options=Options(mapOf("pulse" to 800,"headset" to 3200))
        assertEquals(4300,options.chargeMs)
        assertEquals(3200,options.headsetMs)
        assertEquals(800,options.pulseMs)
        assertEquals(9400,Options(mapOf("charge" to 9400)).chargeMs)
    }
}
