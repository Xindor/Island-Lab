package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    @Test fun localBlurAndGlareDoNotWaitForTheLastFrame() {
        val opening=(0..100).map {surfaceProgress(0f,true,springProgress(it/100f))}
        assertEquals(0f,opening.first(),0f)
        assertTrue(opening[15] in .1f.. .8f)
        assertTrue(opening.all {it in 0f..1f})
        assertEquals(1f,opening.last(),0f)
        assertEquals(.25f,surfaceProgress(1f,false,.5f),.001f)
        assertEquals(0f,surfaceProgress(1f,false,1f),0f)
    }
    @Test fun quickReversalPreservesOpacityAndClosingIsFaster() {
        assertEquals(.37f,surfaceProgress(.37f,false,0f),.001f)
        assertEquals(.37f,surfaceProgress(.37f,true,0f),.001f)
        assertEquals(343,closeDuration(520))
        assertEquals(0,closeDuration(0))
    }
    @Test fun springStartsAtRestAndSettlesWithLimitedOvershoot() {
        val points=(0..1000).map { springProgress(it/1000f) }
        assertEquals(0f,points.first(),0f)
        assertEquals(1f,points.last(),0f)
        assertTrue(points.all { it in 0f..1.033f })
        assertTrue(points[100] in .1f.. .4f)
        assertTrue(points.max()>1.025f)
        assertTrue(points.zipWithNext().all { (a,b) -> kotlin.math.abs(a-b)<.005f })
    }

    @Test fun iconsAppearGraduallyAfterExpansionBegins() {
        assertEquals(0f,revealProgress(.12f),.0001f)
        assertEquals(.5f,revealProgress(.38f),.0001f)
        assertEquals(1f,revealProgress(.64f),.0001f)
        assertTrue((0..100).map { revealProgress(it/100f) }.zipWithNext().all { (a,b) -> a<=b })
    }

    @Test fun springIsDefaultAndManualTimingSurvives() {
        assertEquals(2,Options().curve)
        assertEquals(520,Options().panelMs)
        assertEquals(700,Options(mapOf("panel" to 700)).panelMs)
    }

    @Test fun enlargedWindowIsDefaultForNewAndOldSettings() {
        for(key in listOf("","obsolete","NORMAL","TASKBAR,NORMAL,78,54,50,50"))
            assertEquals(WindowSize.PHONE,WindowSize.selected(key))
        assertEquals("phone_size",WindowSize.PHONE.code)
        assertEquals(WindowSize.STANDARD,WindowSize.selected("STANDARD"))
        assertEquals(WindowSize.APP,WindowSize.selected("APP"))
    }
}
