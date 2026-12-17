package eu.kanade.presentation.more.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.more.stats.data.RecapData
import eu.kanade.tachiyomi.ui.stats.recap.RecapFormatters

// ── TachiManga-inspired dark Recap palette ────────────────────────────────────
private val RecapCanvasBg = Color(0xFF0A0A10)
private val CardBorderColor = Color(0x18FFFFFF)
private val TextPrimary = Color(0xFFF5F6FA)
private val TextSecondary = Color(0xFF9498AC)
private val TextEyebrow = Color(0xFF8388A0)
private val AccentLavender = Color(0xFFB7A6FF)
private val AccentSky = Color(0xFF9BC2FF)
private val BarMuted = Color(0xFF282A3B)
private val PillInactive = Color(0xFF232535)

private val IndigoCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF19172B), Color(0xFF11111A)),
)
private val BlueCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF141C30), Color(0xFF11121B)),
)
private val PlumCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF1D162C), Color(0xFF12111A)),
)
private val NeutralDarkGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF171824), Color(0xFF101118)),
)

@Composable
fun RecapScreenContent(
    data: RecapData,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    if (data.isEmpty) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(RecapCanvasBg)
                .padding(contentPadding)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "No ${data.year} activity yet",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Text(
                    text = "Start reading manga or watching anime — your daily sessions are now permanently logged here even if you clear History.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(RecapCanvasBg),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ── 1. Hero Cover Collage Card ────────────────────────────────────────
        item(key = "hero") {
            RecapHeroCard(data = data)
        }

        // ── 2. Your Top Series (Top 5) ────────────────────────────────────────
        if (data.topSeries.isNotEmpty()) {
            item(key = "top_series") {
                RecapTopSeriesCard(
                    year = data.year,
                    topSeries = data.topSeries,
                    sharePercent = data.topSeriesSharePercent,
                )
            }
        }

        // ── 3. #1 Series Spotlight ────────────────────────────────────────────
        data.topOneSeries?.let { topOne ->
            item(key = "spotlight") {
                RecapTopOneSpotlightCard(
                    year = data.year,
                    series = topOne,
                )
            }
        }

        // ── 4. Your Biggest Day ───────────────────────────────────────────────
        data.biggestDay?.let { biggestDay ->
            item(key = "biggest_day") {
                RecapBiggestDayCard(
                    year = data.year,
                    stat = biggestDay,
                )
            }
        }

        // ── 5. A Story You Picked Up Again ────────────────────────────────────
        data.comebackStory?.let { comeback ->
            item(key = "comeback") {
                RecapComebackCard(
                    year = data.year,
                    stat = comeback,
                )
            }
        }

        // ── 6. A Story That Stayed With You ───────────────────────────────────
        data.stayedStory?.let { stayed ->
            item(key = "stayed") {
                RecapStayedWithYouCard(
                    year = data.year,
                    stat = stayed,
                )
            }
        }

        // ── 7. Your Weekly Rhythm ─────────────────────────────────────────────
        data.weeklyRhythm?.let { rhythm ->
            item(key = "weekly_rhythm") {
                RecapWeeklyRhythmCard(
                    year = data.year,
                    stat = rhythm,
                )
            }
        }

        // ── 8. Your Biggest Month ─────────────────────────────────────────────
        data.biggestMonth?.let { monthStat ->
            item(key = "biggest_month") {
                RecapBiggestMonthCard(
                    year = data.year,
                    stat = monthStat,
                )
            }
        }

        // ── 9. Your Longest Streak ────────────────────────────────────────────
        data.longestStreak?.let { streak ->
            item(key = "longest_streak") {
                RecapLongestStreakCard(
                    year = data.year,
                    stat = streak,
                )
            }
        }

        // ── Footer ────────────────────────────────────────────────────────────
        item(key = "footer") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AccentLavender),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Aniyomi · ${data.year} Yearly Recap",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun RecapCardShell(
    gradient: Brush,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, CardBorderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient),
        ) {
            content()
        }
    }
}

@Composable
private fun RecapCardHeader(year: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "ANIYOMI",
            fontSize = 10.sp,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextEyebrow,
        )
        Text(
            text = year.toString(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = TextEyebrow,
        )
    }
}

// ── Card 1: Hero Cover Collage ────────────────────────────────────────────────
@Composable
private fun RecapHeroCard(data: RecapData) {
    RecapCardShell(gradient = IndigoCardGradient) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Angled cover collage header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
            ) {
                if (data.heroCovers.isNotEmpty()) {
                    val covers = List(8) { idx -> data.heroCovers[idx % data.heroCovers.size] }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset(y = (-18).dp)
                            .rotate(-11f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (rowIndex in 0..1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (rowIndex == 0) 0.dp else 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (col in 0..3) {
                                    AsyncImage(
                                        model = covers[rowIndex * 4 + col],
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(2f / 3f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .alpha(0.82f),
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom fade gradient into card body
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0x220A0A10),
                                    0.45f to Color(0x8813121E),
                                    1.0f to Color(0xFF13121F),
                                ),
                            ),
                        ),
                )

                // Title overlay anchored to bottom of collage
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = "My ${data.year}\nYearly Recap",
                        fontSize = 31.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Aniyomi · Anime & Manga",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // KPI Stats Row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF13121F))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroMetricColumn(
                        label = "Total time",
                        value = RecapFormatters.formatDuration(data.totalDurationMs),
                        modifier = Modifier.weight(1.3f),
                    )
                    HeroMetricColumn(
                        label = "Active days",
                        value = data.activeDays.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    HeroMetricColumn(
                        label = "Titles",
                        value = data.titlesCount.toString(),
                        modifier = Modifier.weight(0.8f),
                    )
                }

                if (data.mangaDurationMs > 0L && data.animeDurationMs > 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Manga ${RecapFormatters.formatDuration(data.mangaDurationMs)}  ·  Anime ${RecapFormatters.formatDuration(data.animeDurationMs)}",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ── Card 2: Your Top Series ───────────────────────────────────────────────────
@Composable
private fun RecapTopSeriesCard(
    year: Int,
    topSeries: List<RecapData.RecapSeriesStat>,
    sharePercent: Int,
) {
    RecapCardShell(gradient = NeutralDarkGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "By time spent",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Your Top Series",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
            )

            Spacer(modifier = Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                topSeries.forEachIndexed { index, series ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${index + 1}.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary,
                            modifier = Modifier.width(24.dp),
                        )
                        ItemCover.Book(
                            data = series.coverData,
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = series.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (series.isAnime) "Anime" else "Manga",
                                fontSize = 11.sp,
                                color = TextEyebrow,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = RecapFormatters.formatDuration(series.durationMs),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary,
                        )
                    }
                }
            }

            if (sharePercent > 0) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Together, $sharePercent% of your time",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }
        }
    }
}

// ── Card 3: #1 Most-Consumed Series Spotlight ─────────────────────────────────
@Composable
private fun RecapTopOneSpotlightCard(
    year: Int,
    series: RecapData.RecapSeriesStat,
) {
    RecapCardShell(gradient = IndigoCardGradient) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(225.dp),
        ) {
            // Atmospheric right-aligned cover backdrop
            if (series.coverData != null) {
                AsyncImage(
                    model = series.coverData,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.65f)
                        .align(Alignment.CenterEnd)
                        .alpha(0.55f),
                )
            }

            // Smooth dark gradient scrim from left and bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFF141322),
                                0.45f to Color(0xE6141322),
                                1.0f to Color(0x33141322),
                            ),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0x66141322),
                                0.65f to Color(0x33141322),
                                1.0f to Color(0xF012111D),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                RecapCardHeader(year = year)

                Column {
                    Text(
                        text = if (series.isAnime) "Your most-watched series" else "Your most-read series",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = series.title,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    series.author?.takeIf { it.isNotBlank() }?.let { author ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "By $author",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "${series.sharePercent}%",
                            fontSize = 42.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = AccentLavender,
                        )
                        Text(
                            text = "Share of your time\nthis year",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = TextSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    // Sleek progress bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(BarMuted),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(series.shareFraction.coerceIn(0.03f, 1f))
                                .clip(RoundedCornerShape(3.dp))
                                .background(AccentLavender),
                        )
                    }
                }
            }
        }
    }
}

// ── Card 4: Your Biggest Day ──────────────────────────────────────────────────
@Composable
private fun RecapBiggestDayCard(
    year: Int,
    stat: RecapData.BiggestDayStat,
) {
    RecapCardShell(gradient = BlueCardGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = RecapFormatters.formatFullDayDate(stat.date),
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "Your biggest day",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = RecapFormatters.formatDuration(stat.totalDurationMs),
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AccentSky,
            )

            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AccentSky.copy(alpha = 0.65f)),
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "${RecapFormatters.formatDuration(stat.topSeriesDurationMs)} on that day with ${stat.topSeriesTitle}",
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ── Card 5: A Story You Picked Up Again ───────────────────────────────────────
@Composable
private fun RecapComebackCard(
    year: Int,
    stat: RecapData.ComebackStoryStat,
) {
    RecapCardShell(gradient = PlumCardGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "A story you picked up again",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = stat.title,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "${stat.gapDays} days",
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AccentLavender,
            )
            Text(
                text = "Between sessions",
                fontSize = 12.sp,
                color = TextSecondary,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = RecapFormatters.formatShortDate(stat.fromDate),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(AccentLavender),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .background(AccentLavender.copy(alpha = 0.45f)),
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(AccentLavender),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = RecapFormatters.formatShortDate(stat.toDate),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
            }
        }
    }
}

// ── Card 6: A Story That Stayed With You ──────────────────────────────────────
@Composable
private fun RecapStayedWithYouCard(
    year: Int,
    stat: RecapData.StayedStoryStat,
) {
    RecapCardShell(gradient = IndigoCardGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "A story that stayed with you",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = stat.title,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(16.dp))
            val monthWord = if (stat.activeMonthsCount == 1) "month" else "months"
            Text(
                text = "${stat.activeMonthsCount} $monthWord",
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AccentLavender,
            )
            Text(
                text = "You came back on ${stat.activeDaysCount} different days",
                fontSize = 12.sp,
                color = TextSecondary,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                for (month in 1..12) {
                    val active = month in stat.activeMonthNumbers
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) AccentLavender else PillInactive),
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = month.toString(),
                            fontSize = 10.sp,
                            color = if (active) TextPrimary else TextEyebrow,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

// ── Card 7: Your Weekly Rhythm ────────────────────────────────────────────────
@Composable
private fun RecapWeeklyRhythmCard(
    year: Int,
    stat: RecapData.WeeklyRhythmStat,
) {
    val maxCount = stat.countsByDay.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val peakDayName = RecapFormatters.formatDayOfWeekFull(stat.peakDay)

    RecapCardShell(gradient = PlumCardGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Your weekly rhythm",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "$peakDayName was\nyour favorite day",
                fontSize = 25.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val dayWord = if (stat.peakDayCount == 1) "active day" else "active days"
            Text(
                text = "$peakDayName · ${stat.peakDayCount} $dayWord",
                fontSize = 12.sp,
                color = TextSecondary,
            )

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                stat.countsByDay.forEach { (dow, count) ->
                    val isPeak = dow == stat.peakDay
                    val fraction = if (count > 0) {
                        (count.toFloat() / maxCount.toFloat()).coerceIn(0.14f, 1f)
                    } else {
                        0.06f
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(fraction)
                                    .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                    .background(if (isPeak) AccentLavender else BarMuted),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = RecapFormatters.formatDayOfWeekShort(dow),
                            fontSize = 10.sp,
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                            color = if (isPeak) TextPrimary else TextEyebrow,
                        )
                    }
                }
            }
        }
    }
}

// ── Card 8: Your Biggest Month ────────────────────────────────────────────────
@Composable
private fun RecapBiggestMonthCard(
    year: Int,
    stat: RecapData.BiggestMonthStat,
) {
    val maxDuration = stat.durationsByMonth.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val peakMonthName = RecapFormatters.formatMonthFull(stat.peakMonth)

    RecapCardShell(gradient = BlueCardGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Your biggest month",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = peakMonthName,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = RecapFormatters.formatDuration(stat.peakDurationMs),
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AccentSky,
            )

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                stat.durationsByMonth.forEachIndexed { idx, durationMs ->
                    val monthNum = idx + 1
                    val isPeak = monthNum == stat.peakMonth
                    val fraction = if (durationMs > 0L) {
                        (durationMs.toDouble() / maxDuration.toDouble()).toFloat().coerceIn(0.12f, 1f)
                    } else {
                        0.05f
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(fraction)
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(if (isPeak) AccentSky else BarMuted),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = monthNum.toString(),
                            fontSize = 10.sp,
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                            color = if (isPeak) TextPrimary else TextEyebrow,
                        )
                    }
                }
            }

            if (stat.comparisonMonth != null && stat.comparisonMultiplier != null && stat.comparisonMultiplier >= 1.1f) {
                Spacer(modifier = Modifier.height(14.dp))
                val compName = RecapFormatters.formatMonthFull(stat.comparisonMonth)
                Text(
                    text = "${RecapFormatters.formatMultiplier(stat.comparisonMultiplier)} the time in $compName",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }
        }
    }
}

// ── Card 9: Your Longest Streak ───────────────────────────────────────────────
@Composable
private fun RecapLongestStreakCard(
    year: Int,
    stat: RecapData.LongestStreakStat,
) {
    val pillCount = stat.streakDays.coerceIn(1, 14)
    val dayWord = if (stat.streakDays == 1) "day" else "days"
    val dateRange = if (stat.startDate == stat.endDate) {
        RecapFormatters.formatShortDate(stat.startDate)
    } else {
        "${RecapFormatters.formatShortDate(stat.startDate)} – ${RecapFormatters.formatShortDate(stat.endDate)}"
    }

    RecapCardShell(gradient = NeutralDarkGradient) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            RecapCardHeader(year = year)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Your longest streak",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${stat.streakDays} $dayWord in a row",
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
            )

            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(pillCount) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(AccentLavender),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = dateRange,
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }
    }
}

// ── Promo Banner Card for Insights Tab ────────────────────────────────────────
@Composable
fun YearlyRecapBannerCard(
    year: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, AccentLavender.copy(alpha = 0.28f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFF1D1838), Color(0xFF152038)),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$year YEAR IN REVIEW",
                        fontSize = 10.sp,
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentLavender,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "My $year Yearly Recap",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Top series, biggest day, streaks & shareable poster",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentLavender.copy(alpha = 0.18f))
                        .border(1.dp, AccentLavender.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "Open",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentLavender,
                    )
                }
            }
        }
    }
}
