package br.edu.utfpr.roadifylogger.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class GpsSpeedFilterTest {
    @Test fun stationaryNoiseAndSingleSpikesStayZero() {
        val filter = GpsSpeedFilter()
        listOf(0.1f, 0.5f, 0.7f, 1.2f, 0.2f).forEach {
            assertEquals(0f, filter.update(it, null), 0f)
        }
    }

    @Test fun realMotionStartsAndStopsWithoutLingeringSpeed() {
        val filter = GpsSpeedFilter()
        assertEquals(0f, filter.update(2f, 0.2f), 0f)
        assertEquals(2f, filter.update(2f, 0.2f), 0f)
        assertEquals(0.6f, filter.update(0.6f, 0.1f), 0f)
        assertEquals(0f, filter.update(0.3f, 0.1f), 0f)
        assertEquals(0f, filter.update(0.6f, 0.1f), 0f)
    }

    @Test fun unreliableOrMissingSpeedResetsMotion() {
        val filter = GpsSpeedFilter()
        listOf(1f, 2f).forEach { assertEquals(0f, filter.update(it, 3f), 0f) }
        assertEquals(0f, filter.update(null, null), 0f)
        assertEquals(0f, filter.update(Float.NaN, null), 0f)
        assertEquals(0f, filter.update(-1f, null), 0f)
    }
}
