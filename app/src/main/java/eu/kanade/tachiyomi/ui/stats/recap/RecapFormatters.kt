package eu.kanade.tachiyomi.ui.stats.recap

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object RecapFormatters {

    private val fullDayDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

    fun formatDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L -> "$hours h $minutes m"
            minutes > 0L -> "$minutes m"
            ms > 0L -> "< 1 m"
            else -> "0 m"
        }
    }

    fun formatFullDayDate(date: LocalDate): String = date.format(fullDayDateFormatter)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun formatDayOfWeekFull(day: DayOfWeek): String =
        day.getDisplayName(TextStyle.FULL, Locale.getDefault())

    fun formatDayOfWeekShort(day: DayOfWeek): String =
        day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3)

    fun formatMonthFull(monthNumber: Int): String =
        Month.of(monthNumber.coerceIn(1, 12)).getDisplayName(TextStyle.FULL, Locale.getDefault())

    fun formatMultiplier(multiplier: Float): String {
        val rounded = (multiplier * 10f).toInt() / 10f
        return if (rounded == rounded.toInt().toFloat()) {
            "${rounded.toInt()}x"
        } else {
            String.format(Locale.US, "%.1fx", multiplier)
        }
    }
}
