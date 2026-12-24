package studio.evk.islandlab

import org.junit.Assert.*
import org.junit.Test

class CalendarTest {
    @Test fun calendarSourcesNeverBecomeLiveUpdates() {
        assertTrue(isCalendarSource("com.android.calendar","default"))
        assertTrue(isCalendarSource("com.google.android.calendar","calendar_alerts"))
        assertTrue(isCalendarSource("com.miui.calendar","alerts"))
        assertTrue(isCalendarSource("com.microsoft.office.outlook","calendar_reminder"))
        assertFalse(isCalendarSource("com.google.android.gm","email"))
        assertFalse(isCalendarSource("com.android.deskclock","alarm"))
    }
}
