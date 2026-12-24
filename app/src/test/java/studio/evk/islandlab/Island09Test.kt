package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class Island09Test {
    private fun face(signal:Signal,c:Options=Options(),expanded:Boolean=true)=
        decide(true,true,false,expanded,listOf(signal),c::rule).face

    @Test fun eventDetailsAreDistinctFromLauncher() {
        for(k in Kind.entries.filter {it.supportsCard}) {
            assertEquals(Face.CARD,face(Signal(k),expanded=false))
            assertEquals(Face.DETAIL,face(Signal(k)))
        }
        assertEquals(Face.PANEL,decide(true,true,false,true,emptyList(),Options()::rule).face)
        assertEquals(Face.HIDDEN,face(Signal(Kind.MUSIC)))
        assertEquals(Face.HIDDEN,face(Signal(Kind.CALL,promoted=true)))
    }
    @Test fun callPhasesAndToggles() {
        assertTrue(isIncoming(1,emptyList(),""))
        assertTrue(isIncoming(0,listOf("Ответить"),""))
        assertFalse(isIncoming(2,listOf("Answer"),""))
        val incoming=Signal(Kind.CALL,incoming=true)
        val active=incoming.copy(incoming=false)
        val noActive=Options(mapOf("callActive" to false))
        val noIncoming=Options(mapOf("callIncoming" to false))
        assertEquals(Face.REST,face(active,noActive,false))
        assertEquals(Face.REST,face(incoming,noIncoming,false))
        assertEquals(Face.CARD,face(incoming,noActive,false))
        assertEquals(Face.CARD,face(active,noIncoming,false))
        assertEquals(Face.REST,face(Signal(Kind.RECORD),Options(mapOf("enabled.RECORD" to false)),false))
    }
    @Test fun unknownActionsAreNeverGuessed() {
        assertNull(eventButton(Kind.CALL,"Не отвечать"))
        assertNull(eventButton(Kind.RECORD,"Отправить"))
        assertEquals(EventButton.END,eventButton(Kind.CALL,"Завершить вызов"))
        assertEquals(EventButton.STOP,eventButton(Kind.RECORD,"Stop recording"))
    }
    @Test fun optionalTimings() {
        val c=Options(mapOf("out.TIMER" to 62,"in.MUSIC" to 88,"wait.POWER" to 55))
        assertEquals(62,c.animationMs("out",Kind.TIMER))
        assertEquals(88,c.animationMs("in",Kind.MUSIC))
        assertEquals(55,c.animationMs("wait",Kind.POWER))
        assertEquals(0,c.animationMs("wait",Kind.SILENT))
        assertEquals(90,c.animationMs("wait",Kind.MUSIC))
    }
    @Test fun chargeNegotiationDoesNotRegressToTheFirstSample() {
        val low=chargeHint(0,10,0)
        val fast=betterCharge(low,chargeHint(0,33,0))
        val max=betterCharge(fast,chargeHint(120,10,0))
        assertEquals(4300,Options().durationFor(low))
        assertEquals(4600,Options().durationFor(fast))
        assertEquals(5500,Options().durationFor(betterCharge(max,low)))
        assertEquals(4600,Options(mapOf("chargeMode" to 2)).durationFor(max))
        assertEquals(5500,Options(mapOf("chargeFallback" to 3)).durationFor(null))
        assertNull(chargeHint(0,0,0))
    }
    @Test fun photoAndWidgetSurviveRoundTrip() {
        val key=photoKey("a1b2")
        val grid=PanelGrid().add(key,2,2).add("@widget:5",3,2)
        val dest=grid.transfer(key,1)!!
        val read=PanelGrid.decode(dest.encode())
        assertEquals(dest,read)
        assertFalse(read.find(key)!!.app)
        assertEquals(5,read.find("@widget:5")!!.widget)
        assertFalse(Tile("@photo:../etc",0,0,0).fits())
    }
}
