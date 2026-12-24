package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class GridTest {
    @Test fun iconSizingRespectsLabelsScaleAndAvailableSpace() {
        for(land in listOf(true,false)) for(labels in listOf(true,false)) {
            val a=panelIconSide(land,labels,85,66)
            val b=panelIconSide(land,labels,100,66)
            val c=panelIconSide(land,labels,135,66)
            assertTrue(a<b && b<c)
            assertEquals(22,panelIconSide(land,labels,135,22))
        }
        assertTrue(Tile(WEATHER_KEY,0,0,0).singleCell)
        assertFalse(Tile(WEATHER_KEY,0,0,0,2,1).singleCell)
    }

    @Test fun searchStartsAtTheSameInsetForAllWidths() {
        val reference=searchPlacement(82f,41f)
        for(width in listOf(82f,136f,300f)) {
            val layout=searchPlacement(width,41f)
            assertEquals(reference.iconCenter,layout.iconCenter,.001f)
            assertEquals(reference.textStart,layout.textStart,.001f)
            assertTrue(layout.iconCenter+41f*.225f < layout.textStart)
            assertTrue(layout.textWidth>0 && layout.textStart+layout.textWidth<width)
        }
    }

    @Test fun builtInSizeChoicesFitThePanel() {
        for(spec in builtIns.filter {it.key.startsWith(TOOL_PREFIX)}) {
            val sizes=tileSizes(spec.key)
            assertTrue(spec.w to spec.h in sizes)
            for((w,h) in sizes) {
                assertTrue(Tile(spec.key,0,0,0,w,h).fits())
                if(spec.key==ANALOG_KEY || spec.key==CALENDAR_KEY) assertEquals(w,h)
                if(spec.key==QUICK_SEARCH_KEY) assertEquals(1,h)
            }
        }
    }
    @Test fun gallerySizesSurvivePlacementAndRestore() {
        var grid=PanelGrid()
        for(spec in builtIns) {
            val id=if(spec.key==PHOTO_PREFIX) photoKey("12345678901234567890123456789012") else spec.key
            grid=grid.add(id,spec.w,spec.h)
            val tile=requireNotNull(grid.find(id))
            org.junit.Assert.assertEquals(spec.w,tile.w)
            org.junit.Assert.assertEquals(spec.h,tile.h)
            org.junit.Assert.assertFalse(tile.app)
        }
        org.junit.Assert.assertEquals(builtIns.size,grid.tiles.size)
        org.junit.Assert.assertEquals(grid,PanelGrid.decode(grid.encode()))
    }
    @Test fun clockAndBatterySurviveSavingAndMoving() {
        val grid=PanelGrid().add(CLOCK_KEY,2,1).add(BATTERY_KEY,2,1)
        val restored=PanelGrid.decode(grid.encode())
        org.junit.Assert.assertEquals(2,restored.tiles.size)
        org.junit.Assert.assertEquals(grid,restored)
        org.junit.Assert.assertTrue(restored.tiles.all { !it.app && it.w==2 && it.h==1 })
        org.junit.Assert.assertNotNull(restored.transfer(CLOCK_KEY,1,0,0))
    }

    @Test fun upgradeKeepsOldShortcutsAndWidget() {
        val grid=Options(mapOf("favorites" to "a|b|c|d|e","widget" to 92)).grid
        assertEquals(listOf("a","b","c","d","e"),grid.tiles.filter {it.app}.map {it.key})
        assertEquals(92,grid.find("@widget:92")!!.widget)
        assertNotNull(grid.find(DRAWER))
        assertEquals(grid,PanelGrid.decode(grid.encode()))
        assertTrue(Options(mapOf("grid" to "","favorites" to "old")).grid.tiles.isEmpty())
    }
    @Test fun noPageCapOrOverlap() {
        var grid=PanelGrid()
        repeat(225) {grid=grid.add("app$it")}
        assertEquals(12,grid.pages)
        grid=grid.add("@widget:2",4,2).add("@widget:3",2,3)
        assertEquals(227,grid.tiles.size)
        assertEquals(grid,PanelGrid.decode(grid.encode()))
        for(t in grid.tiles) assertTrue(t.fits() && grid.tiles.none {it!=t && it.overlaps(t)})
    }
    @Test fun moveSwapResizeAndPersistence() {
        val first=PanelGrid().add("a").add("b").add("@widget:5",3,2)
        val swap=first.place(Tile("a",0,1,0))!!
        assertEquals(0,swap.find("b")!!.x)
        assertNull(swap.place(Tile("b",0,3,1)))
        assertNull(swap.place(Tile("@widget:5",0,3,0,4,1)))
        val moved=swap.place(Tile("@widget:5",1,0,0,2,1))!!
        assertEquals(2,moved.pages)
        assertEquals(moved,PanelGrid.decode(moved.encode()))
        assertEquals(1,moved.remove("@widget:5").pages)
    }
    @Test fun moveWidgetFindsNearestSpaceOnSecondPage() {
        val grid=PanelGrid().add("@widget:8",3,2).add("app",page=1)
        val moved=grid.transfer("@widget:8",1)!!
        assertEquals(Tile("@widget:8",1,1,0,3,2),moved.find("@widget:8"))
        assertEquals(grid.find("app"),moved.find("app"))
        assertEquals(moved,PanelGrid.decode(moved.encode()))
        assertEquals(Tile("@widget:8",0,2,2,3,2),moved.transfer("@widget:8",0,4,3)!!.find("@widget:8"))
    }
    @Test fun movingToFullPageNeverOverwritesAnything() {
        val grid=PanelGrid().add("@widget:6",2,2).add("@widget:7",5,4,1)
        assertNull(grid.transfer("@widget:6",1))
        assertEquals(2,grid.tiles.size)
        assertEquals(2,grid.transfer("@widget:6",2)!!.find("@widget:6")!!.page)
    }
    @Test fun closeAlwaysResetsPageButRefreshingDoesNot() {
        assertEquals(1,panelPage(Face.PANEL,Face.PANEL,1))
        for(face in Face.entries.filterNot { it==Face.PANEL }) {
            assertEquals(0,panelPage(Face.PANEL,face,1))
            assertEquals(0,panelPage(face,Face.PANEL,1))
        }
    }
    @Test fun swipeMovesInBothDirectionsAndIgnoresVerticalDrag() {
        assertEquals(1,pageSwipe(-72f,5f,28))
        assertEquals(-1,pageSwipe(72f,5f,28))
        assertEquals(0,pageSwipe(24f,1f,28))
        assertEquals(0,pageSwipe(-40f,63f,28))
    }
    @Test fun iconsRespectAvailableSpace() {
        assertEquals(43,iconSide(43,100,60))
        assertEquals(58,iconSide(43,135,60))
        assertEquals(46,iconSide(43,135,46))
    }
}
