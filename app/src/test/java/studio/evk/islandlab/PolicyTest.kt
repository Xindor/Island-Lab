package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class PolicyTest {
    private val music = Signal(Kind.MUSIC,"player")
    private val timer = Signal(Kind.TIMER,"clock")
    private val torch = Signal(Kind.TORCH)
    private val download = Signal(Kind.DOWNLOAD)
    private fun render(vararg events: Signal, land: Boolean = false,
        unlocked: Boolean = true, enabled: Boolean = true,
        panel: Boolean = false, config: Options = Options()) =
        decide(enabled,unlocked,land,panel,events.toList(),config::rule)

    @Test fun oldPlayerPreferenceCannotKeepTheIslandVisible() {
        for(old in listOf(true,false)) {
            val settings=Options(mapOf("rule.MUSIC" to Rule.AUTO.ordinal,"inPlayer" to old))
            assertEquals(Face.HIDDEN,render(music,config=settings).face)
            assertEquals(Face.HIDDEN,render(music,panel=true,config=settings).face)
        }
    }
    @Test fun audioFallbackCannotOverridePauseOrStop() {
        assertEquals("player",fallbackOwner("player",Playback.LOST))
        assertNull(fallbackOwner("player",Playback.STOPPED))
        assertNull(fallbackOwner("player",Playback.PAUSED))
        assertNull(fallbackOwner("",Playback.LOST))
    }
    @Test fun everyYieldRuleWinsOverAnExpandedPanel() {
        for(kind in Kind.entries) {
            val config=Options(mapOf("rule."+kind.name to Rule.YIELD.ordinal))
            assertEquals(Face.HIDDEN,render(Signal(kind,"app"),config=config,panel=true).face)
        }
    }
    @Test fun pauseThenPlayInvalidatesEvenDequeuedTimeout() {
        val queue=mutableListOf<Runnable>()
        val timers=Deadlines({ job,_ -> queue.add(job) }, {})
        var expired=0
        timers.once("music",3500) { expired++ }
        timers.once("music",3500) { expired++ }
        assertEquals(1, queue.size)
        timers.cancel("music")
        timers.once("music",3500) { expired++ }
        queue[0].run()
        assertEquals(0,expired)
        queue[1].run()
        assertEquals(1,expired)
    }
    @Test fun independentEventsAndDisable() {
        val queue=mutableListOf<Runnable>()
        val timers=Deadlines({ job,_ -> queue.add(job) }, {})
        val completed=mutableListOf<String>()
        for(id in listOf("player1","player2","power"))
            timers.once(id,100) { completed.add(id) }
        timers.cancel("player1")
        queue[1].run()
        timers.clear()
        queue.forEach { it.run() }
        timers.once("instant",0) { completed.add("instant") }
        assertEquals(listOf("player2","instant"),completed)
    }
    @Test fun appRuleAppliesToAllAppSources() {
        for(kind in listOf(Kind.MUSIC,Kind.TIMER,Kind.WATCH,Kind.VOICE,Kind.CODEX,Kind.LIVE)) {
            val signal=Signal(kind,"app",promoted=true)
            assertEquals(Face.HIDDEN,render(signal).face)
            assertEquals(Face.HIDDEN,render(signal.copy(owner="other")).face)
        }
    }
    @Test fun retainsOtherBlockers() {
        assertEquals(setOf(Kind.MUSIC,Kind.TIMER,Kind.TORCH),render(music,timer,torch).blockers)
        assertEquals(setOf(Kind.MUSIC,Kind.TORCH),render(torch,music).blockers)
        assertEquals(setOf(Kind.MUSIC),render(music).blockers)
    }
    @Test fun landscapeKeepsIslandEvenOverNativeEvents() {
        assertEquals(Face.REST,render(music,timer,torch,land=true).face)
        assertEquals(Face.PANEL,render(torch,land=true,panel=true).face)
    }
    @Test fun lockedCapsuleNeverShowsContentOrBlockers() {
        for(landscape in listOf(true,false)) for(kind in Kind.entries) {
            val event=Signal(kind,"player",promoted=true)
            assertEquals(Decision(Face.LOCKED),render(event,land=landscape,unlocked=false,panel=true))
        }
        assertEquals(Decision(Face.LOCKED),render(unlocked=false))
    }
    @Test fun disabledOverridesLock() {
        assertEquals(Face.HIDDEN,render(download,land=true,enabled=false,panel=true).face)
        assertEquals(Face.HIDDEN,render(music,unlocked=false,enabled=false).face)
    }
    @Test fun unlockingReevaluatesStillPlayingMusic() {
        assertEquals(Face.HIDDEN,render(music).face)
        assertEquals(Face.LOCKED,render(music,unlocked=false).face)
        assertEquals(Face.HIDDEN,render(music).face)
        assertEquals(Face.REST,render().face)
    }
    @Test fun ownCardDefersToSystem() {
        assertEquals(Face.HIDDEN,render(download,torch,panel=true).face)
        assertEquals(download,render(download).card)
        assertEquals(download,render(download,torch,land=true).card)
    }
    @Test fun callTakesPriority() {
        val call=Signal(Kind.CALL)
        val settings=Options(mapOf("rule.CALL" to Rule.OWN.ordinal))
        assertEquals(call,render(call,download,config=settings).card)
        assertEquals(call,render(download,call,config=settings).card)
    }
    @Test fun eventDefaultsAndLegacyPreferences() {
        for(kind in Kind.entries) {
            val expected=when(kind) {
                Kind.CALL -> Rule.AUTO
                Kind.HEADSET,Kind.DOWNLOAD,Kind.RECORD -> Rule.OWN
                else -> Rule.YIELD
            }
            assertEquals(expected,Options().rule(Signal(kind)))
            assertEquals(expected!=Rule.YIELD,Rule.OWN in kind.choices)
        }
        assertEquals(Face.HIDDEN,render(Signal(Kind.CALL,promoted=true)).face)
        assertEquals(Face.CARD,render(Signal(Kind.CALL)).face)
        val stale=Options(mapOf("pkg.MUSIC.player" to Rule.OWN.ordinal))
        assertEquals(Face.HIDDEN,render(music,config=stale).face)
        val off=Options(mapOf("pkg.MUSIC.player" to Rule.IGNORE.ordinal))
        assertEquals(Face.REST,render(music,config=off).face)
        assertEquals(Face.HIDDEN,render(music.copy(owner="other"),config=off).face)
    }
    @Test fun cancelledCompletionCannotRestoreOrRemoveNewWindow() {
        val generation=Revision()
        val hide=generation.next()
        val delayed=generation.next()
        val newer=generation.next()
        assertFalse(generation.valid(hide))
        assertFalse(generation.valid(delayed))
        assertTrue(generation.valid(newer))
    }
    @Test fun migratesTaskbarSizesWithoutLaunchingLegacyRoutes() {
        for (size in WindowSize.entries) {
            assertEquals(size,WindowSize.saved("TASKBAR,${size.name},78,54,50,50"))
            assertEquals(size,WindowSize.saved(size.name))
        }
        assertNull(WindowSize.saved("BOUNDS,LARGE,78,54,50,50"))
        assertNull(WindowSize.saved(""))
        assertEquals(WindowSize.SQUARE,WindowSize.saved("TASKBAR,SECOND,78,54,50,50"))
        assertEquals(WindowSize.PHONE,WindowSize.saved("FIRST"))
        assertFalse(WindowSize.entries.any { it.code == "half_left" })
        assertEquals("half_right",WindowSize.SQUARE.code)
    }
    @Test fun centerRecoveryRespectsInsetsInBothOrientations() {
        for(a in listOf(WindowBox(0,130,1220,2610),WindowBox(131,48,2664,1130),WindowBox(6,4,98,54))) {
            val b=centeredWindow(a,3.25f)
            assertTrue(b.left>=a.left && b.top>=a.top && b.right<=a.right && b.bottom<=a.bottom)
            assertTrue(kotlin.math.abs(a.left+a.right-b.left-b.right)<=1)
            assertTrue(kotlin.math.abs(a.top+a.bottom-b.top-b.bottom)<=1)
        }
    }
}
