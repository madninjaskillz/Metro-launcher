package dev.metro.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.metro.launcher.data.Agenda
import dev.metro.launcher.data.Weather
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveSourcesTest {
    private val now = 1_700_000_000_000L
    private val hour = 3_600_000L

    @Test fun nextTimedEventWins() {
        val events = listOf(
            Agenda.Event("Holiday", now - hour, now + 20 * hour, true, null),
            Agenda.Event("Lunch", now + hour, now + 2 * hour, false, null),
        )
        assertEquals("Lunch", Agenda.pick(events, now)?.title)
    }

    @Test fun whenTextSoonAndNow() {
        val soon = Agenda.Event("x", now + 25 * 60_000, now + hour, false, null)
        assertEquals("in 25 min", Agenda.whenText(soon, now) { "t" })
        val running = Agenda.Event("x", now - 60_000, now + hour, false, null)
        assertEquals("now", Agenda.whenText(running, now) { "t" })
    }

    @Test fun parsesOpenMeteo() {
        val json = JSONObject(
            """{"current":{"temperature_2m":7.4,"weather_code":61,"is_day":0},
               "daily":{"temperature_2m_max":[9.1],"temperature_2m_min":[3.2]}}""",
        )
        val n = Weather.parse(json, "London", now)
        assertEquals(61, n.code)
        assertEquals(Weather.Kind.Rain, Weather.kind(n.code))
        assertEquals("7°", Weather.degrees(n.tempC, false))
        assertEquals("45°", Weather.degrees(n.tempC, true))
        assertEquals(false, n.isDay)
    }
}

class WidgetCellsTest {
    @Test fun cells() {
        org.junit.Assert.assertEquals(3 to 2, dev.metro.launcher.data.Widgets.cellsFrom(2, 1, 6))
        org.junit.Assert.assertEquals(6 to 3, dev.metro.launcher.data.Widgets.cellsFrom(5, 2, 6))
        org.junit.Assert.assertEquals(2 to 2, dev.metro.launcher.data.Widgets.cellsFromDp(110f, 110f, 6))
        org.junit.Assert.assertEquals(dev.metro.launcher.data.Widgets.keyOf(7), "widget:7")
        org.junit.Assert.assertEquals(7, dev.metro.launcher.data.Widgets.idOf("widget:7"))
    }
}
