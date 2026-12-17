package eu.kanade.presentation.more.stats.data

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.LocalDate

@Immutable
data class RecapData(
    val year: Int,
    val availableYears: List<Int>,
    val isEmpty: Boolean,
    val heroCovers: List<Any>,
    val totalDurationMs: Long,
    val mangaDurationMs: Long,
    val animeDurationMs: Long,
    val activeDays: Int,
    val titlesCount: Int,
    val topSeries: List<RecapSeriesStat>,
    val topSeriesSharePercent: Int,
    val topOneSeries: RecapSeriesStat?,
    val biggestDay: BiggestDayStat?,
    val comebackStory: ComebackStoryStat?,
    val stayedStory: StayedStoryStat?,
    val weeklyRhythm: WeeklyRhythmStat?,
    val biggestMonth: BiggestMonthStat?,
    val longestStreak: LongestStreakStat?,
) {
    @Immutable
    data class RecapSeriesStat(
        val key: String,
        val title: String,
        val author: String?,
        val coverData: Any?,
        val isAnime: Boolean,
        val durationMs: Long,
        val shareFraction: Float,
        val sharePercent: Int,
        val activeDays: Int,
    )

    @Immutable
    data class BiggestDayStat(
        val date: LocalDate,
        val totalDurationMs: Long,
        val topSeriesTitle: String,
        val topSeriesDurationMs: Long,
    )

    @Immutable
    data class ComebackStoryStat(
        val title: String,
        val gapDays: Long,
        val fromDate: LocalDate,
        val toDate: LocalDate,
        val coverData: Any?,
    )

    @Immutable
    data class StayedStoryStat(
        val title: String,
        val activeMonthsCount: Int,
        val activeDaysCount: Int,
        val activeMonthNumbers: Set<Int>, // 1..12
        val coverData: Any?,
    )

    @Immutable
    data class WeeklyRhythmStat(
        val peakDay: DayOfWeek,
        val peakDayCount: Int,
        val countsByDay: List<Pair<DayOfWeek, Int>>, // Mon..Sun
    )

    @Immutable
    data class BiggestMonthStat(
        val peakMonth: Int, // 1..12
        val peakDurationMs: Long,
        val durationsByMonth: List<Long>, // index 0..11 for Jan..Dec
        val comparisonMonth: Int?, // 2nd highest non-zero month (1..12)
        val comparisonMultiplier: Float?, // e.g., 1.5f
    )

    @Immutable
    data class LongestStreakStat(
        val streakDays: Int,
        val startDate: LocalDate,
        val endDate: LocalDate,
    )
}
