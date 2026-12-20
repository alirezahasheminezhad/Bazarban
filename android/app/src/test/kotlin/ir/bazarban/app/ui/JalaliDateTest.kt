package ir.bazarban.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class JalaliDateTest {
    @Test
    fun matchesKnownReferenceDates() {
        assertEquals(JalaliYmd(1405, 1, 1), gregorianToJalali(2026, 3, 21)) // Nowruz 1405
        assertEquals(JalaliYmd(1403, 1, 1), gregorianToJalali(2024, 3, 20)) // leap-year boundary
        assertEquals(JalaliYmd(1357, 11, 22), gregorianToJalali(1979, 2, 11)) // well-known historical date
    }
}
