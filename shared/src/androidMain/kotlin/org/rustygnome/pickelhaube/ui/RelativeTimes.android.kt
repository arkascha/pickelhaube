package org.rustygnome.pickelhaube.ui

import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.datetime.toJavaLocalDate
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/**
 * A call's time: "now", "14 min. ago", "3 hr. ago" today, the time of day ("14:32") on an earlier day,
 * which its [day] header names – "Today", "Yesterday", the weekday within a week, then the date. In
 * the app's language (DateUtils' relative times always use the system language, even when the app
 * has its own) and the phone's 12/24-hour setting ([hours24]).
 */
private class AndroidRelativeTimes(private val locale: Locale, hours24: Boolean) : RelativeTimes {
    private val formatter = RelativeDateTimeFormatter.getInstance(
        ULocale.forLocale(locale), null, RelativeDateTimeFormatter.Style.SHORT,
        DisplayContext.CAPITALIZATION_FOR_STANDALONE,
    )
    private val days = RelativeDateTimeFormatter.getInstance(
        ULocale.forLocale(locale), null, RelativeDateTimeFormatter.Style.LONG,
        DisplayContext.CAPITALIZATION_FOR_STANDALONE,
    )
    private val clock = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (hours24) "Hm" else "hm"), locale)
    private val weekday = DateTimeFormatter.ofPattern("cccc", locale)
    private val thisYear = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    private val otherYear = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy"), locale)

    override fun format(time: Long, now: Long): String {
        val minutes = (now - time) / 60_000
        return when {
            daysBetween(time, now) != 0 -> clock.format(Date(time))
            minutes < 1 -> formatter.format(RelativeDateTimeFormatter.Direction.PLAIN, RelativeDateTimeFormatter.AbsoluteUnit.NOW)
            minutes < 60 -> formatter.format(minutes.toDouble(), RelativeDateTimeFormatter.Direction.LAST, RelativeDateTimeFormatter.RelativeUnit.MINUTES)
            else -> formatter.format((minutes / 60).toDouble(), RelativeDateTimeFormatter.Direction.LAST, RelativeDateTimeFormatter.RelativeUnit.HOURS)
        }
    }

    /** The header of the calls on [day], seen on [today]. */
    override fun day(day: kotlinx.datetime.LocalDate, today: kotlinx.datetime.LocalDate): String =
        day(day.toJavaLocalDate(), today.toJavaLocalDate())

    private fun day(day: LocalDate, today: LocalDate): String {
        val ago = ChronoUnit.DAYS.between(day, today)
        val text = when {
            ago == 0L -> days.format(RelativeDateTimeFormatter.Direction.THIS, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
            ago == 1L -> days.format(RelativeDateTimeFormatter.Direction.LAST, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
            ago in 2..6 -> day.format(weekday)
            day.year == today.year -> day.format(thisYear)
            else -> day.format(otherYear)
        }
        return text.replaceFirstChar { it.titlecase(locale) }
    }

    /** Calendar days from [time] to [now] (0 = same day), in the phone's time zone. */
    private fun daysBetween(time: Long, now: Long): Int {
        val zone = ZoneId.systemDefault()
        val from = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        val to = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(from, to).toInt()
    }
}

@Composable
actual fun rememberRelativeTimes(): RelativeTimes {
    val locale = LocalConfiguration.current.locales[0]
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    return remember(locale, hours24) { AndroidRelativeTimes(locale, hours24) }
}
