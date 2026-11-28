package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSRelativeDateTimeFormatter
import platform.Foundation.NSRelativeDateTimeFormatterStyleNamed
import platform.Foundation.NSRelativeDateTimeFormatterUnitsStyleShort
import platform.Foundation.NSRelativeDateTimeFormatterUnitsStyleFull
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import kotlin.time.Instant

/** iOS' formatters, in the language the app is shown in (the first of the system's preferred ones it has). */
private class IosRelativeTimes(private val locale: NSLocale) : RelativeTimes {

    private val ago = NSRelativeDateTimeFormatter().apply {
        this.locale = this@IosRelativeTimes.locale
        unitsStyle = NSRelativeDateTimeFormatterUnitsStyleShort
    }

    private val named = NSRelativeDateTimeFormatter().apply {
        this.locale = this@IosRelativeTimes.locale
        dateTimeStyle = NSRelativeDateTimeFormatterStyleNamed
        unitsStyle = NSRelativeDateTimeFormatterUnitsStyleFull
    }

    /** "Today", "Yesterday". */
    private val relativeDay = NSDateFormatter().apply {
        this.locale = this@IosRelativeTimes.locale
        dateStyle = NSDateFormatterMediumStyle
        timeStyle = NSDateFormatterNoStyle
        doesRelativeDateFormatting = true
    }

    private fun formatter(template: String) = NSDateFormatter().apply {
        this.locale = this@IosRelativeTimes.locale
        setLocalizedDateFormatFromTemplate(template)
    }

    // "j": the hour as the user's setting has it (12 or 24 hours).
    private val clock = formatter("jm")
    private val weekday = formatter("EEEE")
    private val thisYear = formatter("EEEEdMMMM")
    private val otherYear = formatter("EEEEdMMMMyyyy")

    private fun date(millis: Long) = NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)

    override fun format(time: Long, now: Long): String {
        val zone = TimeZone.currentSystemDefault()
        val sameDay = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).date ==
            Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
        val minutes = (now - time) / 60_000
        return when {
            !sameDay -> clock.stringFromDate(date(time))
            minutes < 1 -> named.localizedStringFromTimeInterval(0.0)
            minutes < 60 -> ago.localizedStringFromTimeInterval(-minutes * 60.0)
            else -> ago.localizedStringFromTimeInterval(-(minutes / 60) * 3600.0)
        }
    }

    override fun day(day: LocalDate, today: LocalDate): String {
        val ago = day.daysUntil(today)
        val start = day.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        val text = when {
            ago == 0 || ago == 1 -> relativeDay.stringFromDate(date(start))
            ago in 2..6 -> weekday.stringFromDate(date(start))
            day.year == today.year -> thisYear.stringFromDate(date(start))
            else -> otherYear.stringFromDate(date(start))
        }
        return text.replaceFirstChar { it.titlecase() }
    }
}

@Composable
actual fun rememberRelativeTimes(): RelativeTimes = remember { IosRelativeTimes(NSLocale.currentLocale) }
