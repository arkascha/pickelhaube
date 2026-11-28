package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate

/**
 * A call's time: "now", "14 min. ago", "3 hr. ago" today, the time of day ("14:32") on an earlier day,
 * which its [day] header names – "Today", "Yesterday", the weekday within a week, then the date. In
 * the app's language and the phone's 12/24-hour setting.
 */
interface RelativeTimes {
    fun format(time: Long, now: Long): String

    /** The header of the calls on [day], seen on [today]. */
    fun day(day: LocalDate, today: LocalDate): String
}

/** The [RelativeTimes] of the app's language now. */
@Composable
expect fun rememberRelativeTimes(): RelativeTimes
