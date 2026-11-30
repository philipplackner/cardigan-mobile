package com.plcoding.cardiganapp.feature.cards.presentation.util

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.time.Instant

/*
 * Break vectors (pinned to UTC+2, where UTC dates differ from local dates, and Europe/Berlin for DST):
 * - single-digit day (not padded) and hour (padded), 24-hour clock, every month abbreviation
 * - local midnight today, one minute before it, local midnight yesterday, one minute before that
 * - yesterday across a year boundary
 * - a DST change day, where "yesterday" is the previous calendar date, not now minus 24 h
 * - future instants: tomorrow shows the full date, never "yesterday"
 */
class FormatCardTimeTest {
    private val plusTwo = UtcOffset(hours = 2).asTimeZone()
    private val berlin = TimeZone.of("Europe/Berlin")

    private fun format(
        instant: String,
        now: String = "2026-11-30T10:00:00Z",
        zone: TimeZone = plusTwo,
    ): String = EnglishCopy.resolve(formatCardTime(Instant.parse(instant), Instant.parse(now), zone))

    // tests.md: mob-card-detail-ui C10
    @Test
    fun olderDateInTheDeviceTimeZone() {
        assertThat(format("2026-10-12T12:03:00Z")).isEqualTo("Oct 12, 2026, 14:03")
    }

    // tests.md: mob-card-detail-ui C10
    @Test
    fun dayIsNotPaddedAndHourIsPadded() {
        assertThat(format("2026-03-02T07:05:00Z")).isEqualTo("Mar 2, 2026, 09:05")
    }

    // tests.md: mob-card-detail-ui C10
    @Test
    fun twoDaysBackAtLocalMidnight() {
        assertThat(format("2026-11-27T22:00:00Z")).isEqualTo("Nov 28, 2026, 00:00")
    }

    // tests.md: mob-card-detail-ui C10
    @Test
    fun everyMonthHasItsAbbreviation() {
        val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        months.forEachIndexed { index, month ->
            val number = (index + 1).toString().padStart(2, '0')
            assertThat(format("2026-$number-15T10:00:00Z"), month).isEqualTo("$month 15, 2026, 12:00")
        }
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun localMidnightTodayIsToday() {
        assertThat(format("2026-11-29T22:00:00Z")).isEqualTo("today, 00:00")
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun oneMinuteBeforeLocalMidnightIsYesterday() {
        assertThat(format("2026-11-29T21:59:00Z")).isEqualTo("yesterday, 23:59")
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun localMidnightYesterdayIsYesterday() {
        assertThat(format("2026-11-28T22:00:00Z")).isEqualTo("yesterday, 00:00")
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun oneMinuteBeforeYesterdayIsTheFullDate() {
        assertThat(format("2026-11-28T21:59:00Z")).isEqualTo("Nov 28, 2026, 23:59")
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun yesterdayAcrossTheYearBoundary() {
        assertThat(format("2026-12-31T20:00:00Z", now = "2027-01-01T08:00:00Z")).isEqualTo("yesterday, 22:00")
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun daylightSavingDayUsesCalendarDates() {
        val now = "2026-03-29T08:00:00Z"
        assertThat(format("2026-03-28T22:30:00Z", now = now, zone = berlin)).isEqualTo("yesterday, 23:30")
        assertThat(format("2026-03-29T00:30:00Z", now = now, zone = berlin)).isEqualTo("today, 01:30")
    }

    // tests.md: mob-card-detail-ui C11
    @Test
    fun tomorrowShowsTheFullDate() {
        assertThat(format("2026-12-01T08:00:00Z")).isEqualTo("Dec 1, 2026, 10:00")
        assertThat(format("2026-12-01T21:59:00Z")).isEqualTo("Dec 1, 2026, 23:59")
    }
}
