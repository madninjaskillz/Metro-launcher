package dev.metro.launcher

import dev.metro.launcher.data.Search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchScoreTest {
    private val names = listOf("Google Maps", "Messages", "Maps of Mars", "WhatsApp", "Camera", "Calculator", "Calendar")

    private fun top(q: String) = Search.rank(q, names, 3, { it }).firstOrNull()

    @Test fun prefixWins() = assertEquals("Camera", top("cam"))

    @Test fun prefixBeatsWordStart() = assertEquals("Maps of Mars", top("maps"))

    @Test fun initials() = assertEquals("Google Maps", top("gm"))

    @Test fun lettersInOrder() = assertEquals("WhatsApp", top("wtsp"))

    @Test fun accentsAndCaseIgnored() = assertTrue((Search.score("CAFE", "Café") ?: 0) >= 1000)

    @Test fun noMatch() = assertNull(Search.score("zzz", "Camera"))

    @Test fun keywordsFindSettings() =
        assertEquals("display", Search.rank("brightness", Search.settingsPages, 1, { it.label }, { it.keywords }).first().label)

    @Test fun urls() {
        assertTrue(Search.urlText("example.com") != null)
        assertNull(Search.urlText("hello world"))
        assertNull(Search.urlText("maps"))
    }
}
