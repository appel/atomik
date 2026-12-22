package com.example.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Snapshot of formatted time fields derived from a single atomic epoch millisecond instant.
 * Built with Calendar/TimeZone for full API 24+ compatibility without desugaring overhead.
 */
data class FormattedClockSnapshot(
    val hours: String,
    val minutes: String,
    val seconds: String,
    val secondOfMinute: Int,
    val millis: String,
    val amPm: String?,
    val hourAngleDegrees: Float,
    val minuteAngleDegrees: Float,
    val secondAngleDegrees: Float,
    val secondProgress: Float,
    val subSecondProgress: Float,
    val dateLabel: String,
    val timezoneLabel: String,
    val utcTimeLabel: String
)

class ClockTimeFormatter {
    private val localCalendar: Calendar = Calendar.getInstance()
    private val utcCalendar: Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    private val dateFormatter = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault())
    private val syncTimeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private var cachedDayKey: Int = -1
    private var cachedDateLabel: String = ""
    private var cachedTimezoneLabel: String = ""

    fun format(epochMs: Long, use24Hour: Boolean): FormattedClockSnapshot {
        val currentTz = TimeZone.getDefault()
        if (localCalendar.timeZone.id != currentTz.id) {
            localCalendar.timeZone = currentTz
            dateFormatter.timeZone = currentTz
            syncTimeFormatter.timeZone = currentTz
            cachedDayKey = -1
        }

        localCalendar.timeInMillis = epochMs
        utcCalendar.timeInMillis = epochMs

        val hour24 = localCalendar.get(Calendar.HOUR_OF_DAY)
        val hour12ZeroBased = localCalendar.get(Calendar.HOUR)
        val hourValue = if (use24Hour) {
            hour24
        } else {
            if (hour12ZeroBased == 0) 12 else hour12ZeroBased
        }
        val minuteValue = localCalendar.get(Calendar.MINUTE)
        val secondValue = localCalendar.get(Calendar.SECOND)
        val milliValue = localCalendar.get(Calendar.MILLISECOND)

        val amPm = if (use24Hour) {
            null
        } else {
            if (localCalendar.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        }

        val dayKey = localCalendar.get(Calendar.YEAR) * 1000 + localCalendar.get(Calendar.DAY_OF_YEAR)
        if (dayKey != cachedDayKey) {
            cachedDayKey = dayKey
            cachedDateLabel = dateFormatter.format(Date(epochMs)).uppercase(Locale.getDefault())
            cachedTimezoneLabel = buildTimezoneLabel(currentTz, epochMs)
        }

        val utcHour = utcCalendar.get(Calendar.HOUR_OF_DAY)
        val utcMin = utcCalendar.get(Calendar.MINUTE)
        val utcSec = utcCalendar.get(Calendar.SECOND)

        val exactSeconds = secondValue + (milliValue / 1000f)
        val exactMinutes = minuteValue + (exactSeconds / 60f)
        val exactHours12 = hour12ZeroBased + (exactMinutes / 60f)

        return FormattedClockSnapshot(
            hours = twoDigits(hourValue),
            minutes = twoDigits(minuteValue),
            seconds = twoDigits(secondValue),
            secondOfMinute = secondValue,
            millis = threeDigits(milliValue),
            amPm = amPm,
            hourAngleDegrees = exactHours12 * 30f,
            minuteAngleDegrees = exactMinutes * 6f,
            secondAngleDegrees = exactSeconds * 6f,
            secondProgress = exactSeconds / 60f,
            subSecondProgress = milliValue / 1000f,
            dateLabel = cachedDateLabel,
            timezoneLabel = cachedTimezoneLabel,
            utcTimeLabel = "${twoDigits(utcHour)}:${twoDigits(utcMin)}:${twoDigits(utcSec)}"
        )
    }

    fun formatSyncTimestamp(epochMs: Long): String {
        syncTimeFormatter.timeZone = TimeZone.getDefault()
        return syncTimeFormatter.format(Date(epochMs))
    }

    private fun buildTimezoneLabel(tz: TimeZone, epochMs: Long): String {
        val shortName = tz.getDisplayName(tz.inDaylightTime(Date(epochMs)), TimeZone.SHORT, Locale.getDefault())
        val offsetMs = tz.getOffset(epochMs)
        val sign = if (offsetMs >= 0) "+" else "-"
        val absMinutes = abs(offsetMs) / 60_000
        val offsetHours = absMinutes / 60
        val offsetMins = absMinutes % 60
        val utcOffset = "UTC$sign${twoDigits(offsetHours)}:${twoDigits(offsetMins)}"
        return if (shortName.startsWith("GMT") || shortName.startsWith("UTC")) {
            utcOffset
        } else {
            "$shortName ($utcOffset)"
        }
    }

    private fun twoDigits(value: Int): String =
        if (value < 10) "0$value" else value.toString()

    private fun threeDigits(value: Int): String = when {
        value < 10 -> "00$value"
        value < 100 -> "0$value"
        else -> value.toString()
    }
}

fun formatSignedMillis(valueMs: Double): String {
    val sign = if (valueMs >= 0.0) "+" else "-"
    val absVal = abs(valueMs)
    return if (absVal >= 1000.0) {
        String.format(Locale.US, "%s%.2f s", sign, absVal / 1000.0)
    } else {
        String.format(Locale.US, "%s%.1f ms", sign, absVal)
    }
}

fun formatUnsignedMillis(valueMs: Double): String {
    return if (valueMs >= 1000.0) {
        String.format(Locale.US, "%.2f s", valueMs / 1000.0)
    } else {
        String.format(Locale.US, "%.1f ms", valueMs)
    }
}
