package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class WindowBoundsTest {
    private val portrait = WindowBox(20, 90, 1100, 2250)

    @Test fun mapsAllFivePresets() {
        fun bounds(size: WindowSize) = windowBounds(size, portrait, 3f)
        assertEquals(WindowBox(80, 450, 1040, 1890), bounds(WindowSize.PHONE))
        assertEquals(WindowBox(290, 630, 830, 1710), bounds(WindowSize.STANDARD))
        assertEquals(WindowBox(155, 360, 965, 1980), bounds(WindowSize.LARGE))
        assertEquals(portrait, bounds(WindowSize.MAX))
        assertEquals(WindowBox(20, 1170, 1100, 2250), bounds(WindowSize.SQUARE))
    }

    @Test fun halfRightFollowsRotationAndInsets() {
        val area = WindowBox(91, 15, 2252, 1096)
        assertEquals(area.copy(left = 1171), windowBounds(WindowSize.SQUARE, area, 3f))
        assertEquals(WindowBox(451, 75, 1891, 1035), windowBounds(WindowSize.PHONE, area, 3f, true))
    }

    @Test fun everyWindowStaysInsideTheWorkArea() {
        for (size in WindowSize.entries.filterNot { it == WindowSize.APP })
            for (width in listOf(1, 343, 1081, 2448))
                for (height in listOf(1, 618, 1220, 2311))
                    for (wide in listOf(true, false)) {
                        val area = WindowBox(17, 103, 17 + width, 103 + height)
                        val r = windowBounds(size, area, 3.25f, wide)
                        assertTrue(r.left >= area.left && r.right <= area.right && r.left < r.right)
                        assertTrue(r.top >= area.top && r.bottom <= area.bottom && r.top < r.bottom)
                    }
    }
}
