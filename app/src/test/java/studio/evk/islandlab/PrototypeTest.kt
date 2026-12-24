package studio.evk.islandlab

import org.junit.Test
import org.junit.Assert.*

class PrototypeTest {
    @Test fun durationsAndUnknownPower() {
        val c=Options()
        assertEquals(1700,c.pulseMs)
        assertEquals(4300,c.powerMs(reportedWatts(-1,0)))
        assertEquals(4300,c.powerMs(reportedWatts(2000000,5000000)))
        assertEquals(4600,c.powerMs(reportedWatts(3000000,9000000)))
        assertEquals(5500,c.powerMs(reportedWatts(6000000,20000000)))
        assertEquals(5500,Options(mapOf("chargeMode" to 3)).powerMs(0))
        assertEquals(0,Options(mapOf("glass" to false)).blur)
        assertEquals(0,Options(mapOf("panelBlur" to false)).blur)
        assertFalse(Options(mapOf("drawerLabels" to false)).drawerLabels)
    }
    @Test fun activeWorkOnly() {
        assertFalse(activeCodex("Codex Remote connected",true,false))
        assertFalse(activeCodex("Codex подключён",false,false))
        assertFalse(activeCodex("Codex completed",true,true))
        assertTrue(activeCodex("Codex работает",false,false))
        assertTrue(activeCodex("Task in progress",false,false))
        assertFalse(ringingAlarm("Предстоящий будильник","",true))
        assertFalse(ringingAlarm("Alarm in 10 minutes","Dismiss",false))
        assertTrue(ringingAlarm("Будильник","Отложить",false))
        assertTrue(ringingAlarm("Alarm","",true))
    }
    @Test fun pagingBothWaysAndBoundaries() {
        assertEquals(1,pageDestination(0,2,-110f,0f,400))
        assertEquals(0,pageDestination(1,2,30f,900f,400))
        assertEquals(1,pageDestination(1,2,-250f,0f,400))
        assertEquals(0,pageDestination(0,2,-30f,0f,400))
        assertEquals(0,pageDestination(0,2,-120f,900f,400))
    }
}
