package com.sanx.seqalarm.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun formatMinutes_handlesMinutesHalfHoursAndHours() {
        assertEquals("30 分钟", DurationFormatter.formatMinutes(30))
        assertEquals("1 小时", DurationFormatter.formatMinutes(60))
        assertEquals("1.5 小时", DurationFormatter.formatMinutes(90))
        assertEquals("1 小时 20 分", DurationFormatter.formatMinutes(80))
    }

    @Test
    fun formatShortChip_formatsCompactLabels() {
        assertEquals("30m", DurationFormatter.formatShortChip(30))
        assertEquals("1h", DurationFormatter.formatShortChip(60))
        assertEquals("1.5h", DurationFormatter.formatShortChip(90))
        assertEquals("1h15m", DurationFormatter.formatShortChip(75))
    }

    @Test
    fun formatCountdown_formatsMinutesAndHours() {
        assertEquals("00:00", DurationFormatter.formatCountdown(0L))
        assertEquals("00:01", DurationFormatter.formatCountdown(500L))
        assertEquals("29:45", DurationFormatter.formatCountdown(29 * 60_000L + 45_000L))
        assertEquals("1:30:00", DurationFormatter.formatCountdown(90 * 60_000L))
    }
}
