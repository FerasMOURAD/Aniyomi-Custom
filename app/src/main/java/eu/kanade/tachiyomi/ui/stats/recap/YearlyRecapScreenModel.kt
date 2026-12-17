package eu.kanade.tachiyomi.ui.stats.recap

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.presentation.more.stats.data.RecapData
import kotlinx.coroutines.flow.update
import logcat.LogPriority
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

sealed interface YearlyRecapState {
    @Immutable
    data object Loading : YearlyRecapState

    @Immutable
    data class Success(val data: RecapData) : YearlyRecapState
}

class YearlyRecapScreenModel(
    initialYear: Int = LocalDate.now().year,
    private val app: Application = Injekt.get(),
    private val mangaHandler: MangaDatabaseHandler = Injekt.get(),
    private val animeHandler: AnimeDatabaseHandler = Injekt.get(),
) : StateScreenModel<YearlyRecapState>(YearlyRecapState.Loading) {

    private var selectedYear: Int = initialYear

    init {
        loadYear(selectedYear)
    }

    fun selectYear(year: Int) {
        if (year == selectedYear && state.value is YearlyRecapState.Success) return
        selectedYear = year
        mutableState.update { YearlyRecapState.Loading }
        loadYear(year)
    }

    private fun loadYear(year: Int) {
        screenModelScope.launchIO {
            backfillFromExistingHistoryIfNeeded()

            val mangaDayEpochs = try {
                mangaHandler.awaitList { mangaActivityLogQueries.getAllDayEpochs() }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, throwable = e)
                emptyList()
            }
            val animeDayEpochs = try {
                animeHandler.awaitList { animeActivityLogQueries.getAllDayEpochs() }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, throwable = e)
                emptyList()
            }

            val currentYear = LocalDate.now().year
            val availableYears = (mangaDayEpochs + animeDayEpochs)
                .map { LocalDate.ofEpochDay(it).year }
                .plus(currentYear)
                .distinct()
                .sortedDescending()

            val startDayEpoch = LocalDate.of(year, 1, 1).toEpochDay()
            val endDayEpoch = LocalDate.of(year, 12, 31).toEpochDay()

            val mangaRows = try {
                mangaHandler.awaitList {
                    mangaActivityLogQueries.getActivityInRange(startDayEpoch, endDayEpoch)
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, throwable = e)
                emptyList()
            }

            val animeRows = try {
                animeHandler.awaitList {
                    animeActivityLogQueries.getActivityInRange(startDayEpoch, endDayEpoch)
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, throwable = e)
                emptyList()
            }

            val items = mutableListOf<DailyActivityItem>()

            for (row in mangaRows) {
                val resolvedTitle = row.manga_title?.takeIf { it.isNotBlank() }
                    ?: row.log_title.takeIf { it.isNotBlank() }
                    ?: "Unknown Manga"
                val resolvedAuthor = row.manga_author?.takeIf { it.isNotBlank() }
                    ?: row.log_author?.takeIf { it.isNotBlank() }
                val resolvedThumb = row.manga_thumbnail_url ?: row.log_thumbnail_url
                val rowSource = row.source
                val rowFavorite = row.favorite
                val rowCoverLastModified = row.cover_last_modified
                val coverData: Any? = if (rowSource != null && rowFavorite != null && rowCoverLastModified != null) {
                    MangaCover(
                        mangaId = row.manga_id,
                        sourceId = rowSource,
                        isMangaFavorite = rowFavorite,
                        url = resolvedThumb,
                        lastModified = rowCoverLastModified,
                    )
                } else {
                    resolvedThumb
                }

                items.add(
                    DailyActivityItem(
                        seriesKey = "M:${resolvedTitle.trim().lowercase()}",
                        title = resolvedTitle,
                        author = resolvedAuthor,
                        coverData = coverData,
                        isAnime = false,
                        isFavorite = row.favorite == true,
                        date = LocalDate.ofEpochDay(row.day_epoch),
                        durationMs = row.duration_ms.coerceAtLeast(0L),
                    ),
                )
            }

            for (row in animeRows) {
                val resolvedTitle = row.anime_title?.takeIf { it.isNotBlank() }
                    ?: row.log_title.takeIf { it.isNotBlank() }
                    ?: "Unknown Anime"
                val resolvedAuthor = row.anime_author?.takeIf { it.isNotBlank() }
                    ?: row.log_author?.takeIf { it.isNotBlank() }
                val resolvedThumb = row.anime_thumbnail_url ?: row.log_thumbnail_url
                val rowSource = row.source
                val rowFavorite = row.favorite
                val rowCoverLastModified = row.cover_last_modified
                val coverData: Any? = if (rowSource != null && rowFavorite != null && rowCoverLastModified != null) {
                    AnimeCover(
                        animeId = row.anime_id,
                        sourceId = rowSource,
                        isAnimeFavorite = rowFavorite,
                        url = resolvedThumb,
                        lastModified = rowCoverLastModified,
                    )
                } else {
                    resolvedThumb
                }

                items.add(
                    DailyActivityItem(
                        seriesKey = "A:${resolvedTitle.trim().lowercase()}",
                        title = resolvedTitle,
                        author = resolvedAuthor,
                        coverData = coverData,
                        isAnime = true,
                        isFavorite = row.favorite == true,
                        date = LocalDate.ofEpochDay(row.day_epoch),
                        durationMs = row.duration_ms.coerceAtLeast(0L),
                    ),
                )
            }

            val recap = computeRecapData(
                year = year,
                availableYears = availableYears,
                items = items,
            )

            mutableState.update { YearlyRecapState.Success(recap) }
        }
    }

    private suspend fun backfillFromExistingHistoryIfNeeded() {
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadyBackfilled = prefs.getBoolean(KEY_BACKFILLED_V1, false)

        // Also re-seed if both activity logs are completely empty (e.g. after a fresh backup restore)
        val existingMangaCount = try {
            mangaHandler.awaitList { mangaActivityLogQueries.getAllDayEpochs() }.size
        } catch (_: Exception) {
            0
        }
        val existingAnimeCount = try {
            animeHandler.awaitList { animeActivityLogQueries.getAllDayEpochs() }.size
        } catch (_: Exception) {
            0
        }

        if (alreadyBackfilled && (existingMangaCount > 0 || existingAnimeCount > 0)) {
            return
        }

        val zone = ZoneId.systemDefault()

        // 1. Backfill Manga activity from remaining history rows
        try {
            val mangaHistory = mangaHandler.awaitList { mangaActivityLogQueries.getAllHistoryForBackfill() }
            if (mangaHistory.isNotEmpty()) {
                data class MangaDayKey(val mangaId: Long, val dayEpoch: Long)
                data class MangaDayAgg(
                    var durationMs: Long,
                    val title: String,
                    val author: String?,
                    val thumbnailUrl: String?,
                )

                val grouped = LinkedHashMap<MangaDayKey, MangaDayAgg>()
                for (row in mangaHistory) {
                    val readAt = row.last_read ?: continue
                    if (readAt.time <= 0L) continue
                    val dayEpoch = Instant.ofEpochMilli(readAt.time).atZone(zone).toLocalDate().toEpochDay()
                    val key = MangaDayKey(row.manga_id, dayEpoch)
                    val existing = grouped[key]
                    if (existing != null) {
                        existing.durationMs += row.time_read.coerceAtLeast(0L)
                    } else {
                        grouped[key] = MangaDayAgg(
                            durationMs = row.time_read.coerceAtLeast(0L),
                            title = row.title,
                            author = row.author,
                            thumbnailUrl = row.thumbnail_url,
                        )
                    }
                }

                mangaHandler.await(inTransaction = true) {
                    for ((key, agg) in grouped) {
                        mangaActivityLogQueries.seedActivityIfMissing(
                            mangaId = key.mangaId,
                            dayEpoch = key.dayEpoch,
                            durationMs = agg.durationMs,
                            title = agg.title,
                            author = agg.author,
                            thumbnailUrl = agg.thumbnailUrl,
                        )
                    }
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, throwable = e)
        }

        // 2. Backfill Anime activity from remaining animehistory rows
        try {
            val animeHistory = animeHandler.awaitList { animeActivityLogQueries.getAllHistoryForBackfill() }
            if (animeHistory.isNotEmpty()) {
                data class AnimeDayKey(val animeId: Long, val dayEpoch: Long)
                data class AnimeDayAgg(
                    var durationMs: Long,
                    val title: String,
                    val author: String?,
                    val thumbnailUrl: String?,
                )

                val grouped = LinkedHashMap<AnimeDayKey, AnimeDayAgg>()
                for (row in animeHistory) {
                    val seenAt = row.last_seen ?: continue
                    if (seenAt.time <= 0L) continue
                    val dayEpoch = Instant.ofEpochMilli(seenAt.time).atZone(zone).toLocalDate().toEpochDay()
                    val epDurationMs = if (row.seen) row.total_seconds else row.last_second_seen
                    val key = AnimeDayKey(row.anime_id, dayEpoch)
                    val existing = grouped[key]
                    if (existing != null) {
                        existing.durationMs += epDurationMs.coerceAtLeast(0L)
                    } else {
                        grouped[key] = AnimeDayAgg(
                            durationMs = epDurationMs.coerceAtLeast(0L),
                            title = row.title,
                            author = row.author,
                            thumbnailUrl = row.thumbnail_url,
                        )
                    }
                }

                animeHandler.await(inTransaction = true) {
                    for ((key, agg) in grouped) {
                        animeActivityLogQueries.seedActivityIfMissing(
                            animeId = key.animeId,
                            dayEpoch = key.dayEpoch,
                            durationMs = agg.durationMs,
                            title = agg.title,
                            author = agg.author,
                            thumbnailUrl = agg.thumbnailUrl,
                        )
                    }
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, throwable = e)
        }

        prefs.edit().putBoolean(KEY_BACKFILLED_V1, true).apply()
    }

    private fun computeRecapData(
        year: Int,
        availableYears: List<Int>,
        items: List<DailyActivityItem>,
    ): RecapData {
        if (items.isEmpty()) {
            return RecapData(
                year = year,
                availableYears = availableYears,
                isEmpty = true,
                heroCovers = emptyList(),
                totalDurationMs = 0L,
                mangaDurationMs = 0L,
                animeDurationMs = 0L,
                activeDays = 0,
                titlesCount = 0,
                topSeries = emptyList(),
                topSeriesSharePercent = 0,
                topOneSeries = null,
                biggestDay = null,
                comebackStory = null,
                stayedStory = null,
                weeklyRhythm = null,
                biggestMonth = null,
                longestStreak = null,
            )
        }

        val totalDurationMs = items.sumOf { it.durationMs }
        val mangaDurationMs = items.filter { !it.isAnime }.sumOf { it.durationMs }
        val animeDurationMs = items.filter { it.isAnime }.sumOf { it.durationMs }
        val distinctDates = items.map { it.date }.toSet()
        val activeDays = distinctDates.size

        // Group by seriesKey
        val bySeries = items.groupBy { it.seriesKey }
        val titlesCount = bySeries.size

        val rankedSeries = bySeries.entries
            .map { (key, entries) ->
                val primary = entries.firstOrNull { it.isFavorite && it.coverData != null }
                    ?: entries.firstOrNull { it.coverData != null }
                    ?: entries.first()
                val durationMs = entries.sumOf { it.durationMs }
                val shareFraction = if (totalDurationMs > 0L) {
                    (durationMs.toDouble() / totalDurationMs.toDouble()).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                RecapData.RecapSeriesStat(
                    key = key,
                    title = primary.title,
                    author = entries.firstNotNullOfOrNull { it.author },
                    coverData = primary.coverData,
                    isAnime = primary.isAnime,
                    durationMs = durationMs,
                    shareFraction = shareFraction,
                    sharePercent = (shareFraction * 100f).roundToInt(),
                    activeDays = entries.map { it.date }.toSet().size,
                )
            }
            .sortedWith(
                compareByDescending<RecapData.RecapSeriesStat> { it.durationMs }
                    .thenByDescending { it.activeDays },
            )

        val heroCovers = rankedSeries.mapNotNull { it.coverData }.distinct().take(8)
        val top5 = rankedSeries.take(5)
        val topSeriesSharePercent = if (totalDurationMs > 0L) {
            ((top5.sumOf { it.durationMs }.toDouble() / totalDurationMs.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        } else {
            0
        }
        val topOneSeries = rankedSeries.firstOrNull()

        // Card 4: Biggest Day
        val byDate = items.groupBy { it.date }
        val biggestDay = byDate.entries
            .maxWithOrNull(
                compareBy<Map.Entry<LocalDate, List<DailyActivityItem>>> { entry ->
                    entry.value.sumOf { it.durationMs }
                }.thenBy { it.value.size }.thenBy { it.key },
            )
            ?.let { (date, dayItems) ->
                val dayTotal = dayItems.sumOf { it.durationMs }
                val topOnDay = dayItems
                    .groupBy { it.seriesKey }
                    .mapValues { (_, list) -> list.first().title to list.sumOf { it.durationMs } }
                    .values
                    .maxByOrNull { it.second }
                RecapData.BiggestDayStat(
                    date = date,
                    totalDurationMs = dayTotal,
                    topSeriesTitle = topOnDay?.first ?: dayItems.first().title,
                    topSeriesDurationMs = topOnDay?.second ?: dayTotal,
                )
            }

        // Card 5: A Story You Picked Up Again (longest gap >= 7 days between sessions)
        var bestComeback: RecapData.ComebackStoryStat? = null
        for ((_, entries) in bySeries) {
            val sortedDates = entries.map { it.date }.distinct().sorted()
            if (sortedDates.size < 2) continue
            for (i in 0 until sortedDates.lastIndex) {
                val from = sortedDates[i]
                val to = sortedDates[i + 1]
                val gap = ChronoUnit.DAYS.between(from, to)
                if (gap >= 7L && (bestComeback == null || gap > bestComeback.gapDays)) {
                    val primary = entries.firstOrNull { it.coverData != null } ?: entries.first()
                    bestComeback = RecapData.ComebackStoryStat(
                        title = primary.title,
                        gapDays = gap,
                        fromDate = from,
                        toDate = to,
                        coverData = primary.coverData,
                    )
                }
            }
        }

        // Card 6: A Story That Stayed With You (most distinct months active)
        val stayedStory = bySeries.entries
            .map { (_, entries) ->
                val primary = entries.firstOrNull { it.coverData != null } ?: entries.first()
                val uniqueDates = entries.map { it.date }.toSet()
                val months = uniqueDates.map { it.monthValue }.toSet()
                val totalMs = entries.sumOf { it.durationMs }
                Triple(
                    RecapData.StayedStoryStat(
                        title = primary.title,
                        activeMonthsCount = months.size,
                        activeDaysCount = uniqueDates.size,
                        activeMonthNumbers = months,
                        coverData = primary.coverData,
                    ),
                    totalMs,
                    months.size,
                )
            }
            .filter { (stat, _, _) -> stat.activeMonthsCount >= 2 || stat.activeDaysCount >= 3 }
            .maxWithOrNull(
                compareBy<Triple<RecapData.StayedStoryStat, Long, Int>> { it.third }
                    .thenBy { it.first.activeDaysCount }
                    .thenBy { it.second },
            )
            ?.first

        // Card 7: Weekly Rhythm (active days per DayOfWeek Mon..Sun)
        val daysOrder = listOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
            DayOfWeek.SUNDAY,
        )
        val countsByDay = daysOrder.map { dow ->
            dow to distinctDates.count { it.dayOfWeek == dow }
        }
        val peakDayPair = countsByDay.maxByOrNull { it.second }
        val weeklyRhythm = if (peakDayPair != null && peakDayPair.second > 0) {
            RecapData.WeeklyRhythmStat(
                peakDay = peakDayPair.first,
                peakDayCount = peakDayPair.second,
                countsByDay = countsByDay,
            )
        } else {
            null
        }

        // Card 8: Biggest Month (12-month durations)
        val monthDurations = MutableList(12) { 0L }
        for (item in items) {
            val idx = item.date.monthValue - 1
            monthDurations[idx] += item.durationMs
        }
        val rankedMonths = monthDurations
            .mapIndexed { idx, ms -> (idx + 1) to ms }
            .sortedByDescending { it.second }
        val peakMonthPair = rankedMonths.firstOrNull()
        val biggestMonth = if (peakMonthPair != null && peakMonthPair.second > 0L) {
            val secondPair = rankedMonths.getOrNull(1)?.takeIf { it.second > 0L }
            val multiplier = secondPair?.let {
                (peakMonthPair.second.toFloat() / it.second.toFloat())
            }
            RecapData.BiggestMonthStat(
                peakMonth = peakMonthPair.first,
                peakDurationMs = peakMonthPair.second,
                durationsByMonth = monthDurations,
                comparisonMonth = secondPair?.first,
                comparisonMultiplier = multiplier,
            )
        } else {
            null
        }

        // Card 9: Longest Streak
        val sortedUniqueDates = distinctDates.sorted()
        var bestLen = 0
        var bestStart = sortedUniqueDates.first()
        var bestEnd = sortedUniqueDates.first()
        var curLen = 0
        var curStart = sortedUniqueDates.first()
        var prevDate: LocalDate? = null

        for (d in sortedUniqueDates) {
            if (prevDate != null && d == prevDate.plusDays(1)) {
                curLen++
            } else {
                curLen = 1
                curStart = d
            }
            if (curLen >= bestLen) {
                bestLen = curLen
                bestStart = curStart
                bestEnd = d
            }
            prevDate = d
        }
        val longestStreak = if (bestLen > 0) {
            RecapData.LongestStreakStat(
                streakDays = bestLen,
                startDate = bestStart,
                endDate = bestEnd,
            )
        } else {
            null
        }

        return RecapData(
            year = year,
            availableYears = availableYears,
            isEmpty = false,
            heroCovers = heroCovers,
            totalDurationMs = totalDurationMs,
            mangaDurationMs = mangaDurationMs,
            animeDurationMs = animeDurationMs,
            activeDays = activeDays,
            titlesCount = titlesCount,
            topSeries = top5,
            topSeriesSharePercent = topSeriesSharePercent,
            topOneSeries = topOneSeries,
            biggestDay = biggestDay,
            comebackStory = bestComeback,
            stayedStory = stayedStory,
            weeklyRhythm = weeklyRhythm,
            biggestMonth = biggestMonth,
            longestStreak = longestStreak,
        )
    }

    private data class DailyActivityItem(
        val seriesKey: String,
        val title: String,
        val author: String?,
        val coverData: Any?,
        val isAnime: Boolean,
        val isFavorite: Boolean,
        val date: LocalDate,
        val durationMs: Long,
    )

    companion object {
        private const val PREFS_NAME = "recap_activity_prefs"
        private const val KEY_BACKFILLED_V1 = "backfilled_v1"
    }
}
