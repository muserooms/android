package io.github.muserooms.sensor

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class SensorLogTest {
    private val day = SensorLog.KEEP_MS
    private fun at(ms: Long, lux: Int? = 80) = SensorReading(ms, lux, 87, "near", -61)

    @Test fun keepsOneDay() {
        val log = SensorLog()
        listOf(0L, 1L, day / 2, day + 1).forEach { log.add(at(it)) }
        assertEquals(listOf(1L, day / 2, day + 1), log.readings.map { it.at })
    }

    @Test fun comesBackFromItsText() {
        val log = SensorLog()
        log.add(at(1_000)); log.add(SensorReading(2_000, null, null, "", null))
        val again = SensorLog().apply { load(log.toText(), 3_000) }
        assertEquals(log.readings, again.readings)
    }

    @Test fun brokenLinesAndReadingsFromTheFutureAreLeftOut() {
        val log = SensorLog().apply { load("nonsense\n1000,5,50,away,\n\n9999,5,50,away,", 5_000) }
        assertEquals(listOf(1_000L), log.readings.map { it.at })
    }

    @Test fun museGetsEachPartByItselfWithTheDevicesTime() {
        val log = SensorLog()
        log.add(at(0)); log.add(at(600_000, lux = null))
        assertEquals(listOf("01-01 00:00,80,87", "01-01 00:10,,87"), log.lines(SensorLog.LIGHT, ZoneOffset.UTC))
        assertEquals(listOf("01-01 00:00,near,-61", "01-01 00:10,near,-61"), log.lines(SensorLog.NEARBY, ZoneOffset.UTC))
    }

    @Test fun withoutAPhoneThereIsNothingAboutTheOwner() {
        val log = SensorLog()
        log.add(SensorReading(0, 5, 10, "", null)); log.add(SensorReading(1, 5, 10, "unknown", null))
        assertEquals(listOf("01-01 00:00,unknown,"), log.lines(SensorLog.NEARBY, ZoneOffset.UTC))
    }

    @Test fun nothingIsDroppedWhileTheClockIsWrong() {
        val log = SensorLog().apply { load("1000,5,50,near,\n2000,5,50,near,", null) }
        assertEquals(listOf(1_000L, 2_000L), log.readings.map { it.at })
    }

    @Test fun whatIsReadLateComesFirst() {
        val log = SensorLog().apply { add(at(3_000)); addEarlier("1000,5,50,near,\n2000,5,50,near,", 3_000) }
        assertEquals(listOf(1_000L, 2_000L, 3_000L), log.readings.map { it.at })
    }
}
