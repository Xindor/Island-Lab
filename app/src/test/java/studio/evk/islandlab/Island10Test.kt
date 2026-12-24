package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class Island10Test {
    @Test fun personalStyleSurvivesReconnectAndRename() {
        val buds=HeadsetProfiles.record(emptyList(),"bt:a","A",HeadsetShape.BUD,HeadsetColor.BLACK,1)
        val pair=HeadsetProfiles.record(buds,"bt:b","A",HeadsetShape.STEM,HeadsetColor.WHITE,2)
        val styled=HeadsetProfiles.update(pair,"bt:a",HeadsetShape.FULL,HeadsetColor.PINK)
        val reconnected=HeadsetProfiles.record(styled,"bt:a","B",HeadsetShape.STEM,HeadsetColor.WHITE,3)
        assertEquals(2,reconnected.size)
        assertEquals("B",reconnected.first().name)
        assertEquals(HeadsetShape.FULL to HeadsetColor.PINK,
            HeadsetProfiles.resolveStyle(reconnected,"bt:a",HeadsetShape.STEM,HeadsetColor.WHITE))
        assertEquals(HeadsetColor.WHITE,reconnected.last().color)
    }

    @Test fun toolsAreNotAppShortcuts() {
        val grid=PanelGrid().add(QUICK_SEARCH_KEY,5,1).add(WEATHER_KEY).add(ROTATION_KEY).add(DRAWER)
        assertEquals(grid,PanelGrid.decode(grid.encode()))
        assertTrue(grid.tiles.none { it.app })
        assertEquals(grid,grid.add(ROTATION_KEY))
        assertNotNull(grid.transfer(QUICK_SEARCH_KEY,1,0,0))
        assertFalse(Tile("@tool:unknown",0,1,1).fits())
    }

    @Test fun widthsAreIndependentAndBounded() {
        val c=Options(mapOf("cardWidth.CALL" to 181,"cardWidth.DOWNLOAD" to 998,"cardWidth.HEADSET" to 10))
        assertEquals(181,c.cardWidth(Kind.CALL))
        assertEquals(260,c.cardWidth(Kind.DOWNLOAD))
        assertEquals(128,c.headsetWidth)
        assertEquals(165,c.cardWidth(Kind.RECORD))
        assertEquals(94,c.width)
    }

    @Test fun backupCannotRestorePermissionsOrDeviceIds() {
        assertFalse(transferable("enabled",true))
        assertFalse(transferable("headsetProfiles","private"))
        assertFalse(transferable("widget",1234))
        assertFalse(transferable("height",0))
        assertFalse(transferable("panel",Int.MAX_VALUE))
        assertFalse(transferable("in.UNKNOWN",100))
        assertTrue(transferable("launch.com.example/.Activity","SQUARE"))
        assertTrue(transferable("cardWidth.CALL",195))
        assertTrue(transferable("out.DOWNLOAD",100))
    }

    @Test fun userOverridesRemainAuthoritative() {
        val c=Options(mapOf("in.CALL" to 115, "in" to 235, "out.POWER" to 0))
        assertEquals(115,c.animationMs("in",Kind.CALL))
        assertEquals(235,c.animationMs("in",Kind.DOWNLOAD))
        assertEquals(0,c.animationMs("out",Kind.POWER))
        assertTrue(Options().animationMs("in",Kind.DOWNLOAD)>300)
    }
}
