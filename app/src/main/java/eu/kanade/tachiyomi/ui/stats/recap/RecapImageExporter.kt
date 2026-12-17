package eu.kanade.tachiyomi.ui.stats.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import eu.kanade.presentation.more.stats.data.RecapData
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.util.system.getBitmapOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

object RecapImageExporter {

    private const val WIDTH = 1080
    private const val MARGIN_X = 48f
    private const val CARD_W = WIDTH - MARGIN_X * 2f
    private const val CARD_RADIUS = 48f
    private const val CARD_PAD = 52f
    private const val CARD_GAP = 36f

    private const val COLOR_BG = 0xFF0A0A10.toInt()
    private const val COLOR_BORDER = 0x24FFFFFF
    private const val COLOR_TEXT_PRIMARY = 0xFFF5F6FA.toInt()
    private const val COLOR_TEXT_SECONDARY = 0xFF9498AC.toInt()
    private const val COLOR_TEXT_EYEBROW = 0xFF8388A0.toInt()
    private const val COLOR_LAVENDER = 0xFFB7A6FF.toInt()
    private const val COLOR_SKY = 0xFF9BC2FF.toInt()
    private const val COLOR_BAR_MUTED = 0xFF282A3B.toInt()
    private const val COLOR_PILL_INACTIVE = 0xFF232535.toInt()

    suspend fun exportForShare(
        context: Context,
        imageSaver: ImageSaver,
        data: RecapData,
    ): Uri = withContext(Dispatchers.IO) {
        val pngBytes = renderRecapPng(context, data)
        imageSaver.save(
            Image.Page(
                inputStream = { ByteArrayInputStream(pngBytes) },
                name = "Aniyomi_${data.year}_Recap",
                location = Location.Cache,
            ),
        )
    }

    suspend fun saveToGallery(
        context: Context,
        imageSaver: ImageSaver,
        data: RecapData,
    ): Uri = withContext(Dispatchers.IO) {
        val pngBytes = renderRecapPng(context, data)
        imageSaver.save(
            Image.Page(
                inputStream = { ByteArrayInputStream(pngBytes) },
                name = "Aniyomi_${data.year}_Recap",
                location = Location.Pictures.create("Recap"),
            ),
        )
    }

    private suspend fun renderRecapPng(context: Context, data: RecapData): ByteArray {
        // Preload cover bitmaps in parallel via Coil 3
        val uniqueCovers = buildList {
            addAll(data.heroCovers)
            data.topSeries.mapNotNull { it.coverData }.let { addAll(it) }
            data.topOneSeries?.coverData?.let { add(it) }
        }.distinct()

        val coverBitmaps: Map<Any, Bitmap> = coroutineScope {
            uniqueCovers.map { cover ->
                async {
                    val bmp = loadCoverBitmap(context, cover)
                    if (bmp != null) cover to bmp else null
                }
            }.awaitAll().filterNotNull().toMap()
        }

        // Compute exact vertical height
        val hasBreakdown = data.mangaDurationMs > 0L && data.animeDurationMs > 0L
        val heroHeight = if (hasBreakdown) 770f else 716f
        val topSeriesHeight = if (data.topSeries.isNotEmpty()) {
            280f + data.topSeries.size * 136f + if (data.topSeriesSharePercent > 0) 64f else 24f
        } else {
            0f
        }
        val spotlightHeight = if (data.topOneSeries != null) 540f else 0f
        val biggestDayHeight = if (data.biggestDay != null) 450f else 0f
        val comebackHeight = if (data.comebackStory != null) 470f else 0f
        val stayedHeight = if (data.stayedStory != null) 480f else 0f
        val weeklyHeight = if (data.weeklyRhythm != null) 570f else 0f
        val monthHeight = if (data.biggestMonth != null) {
            val hasComp = data.biggestMonth.comparisonMonth != null &&
                (data.biggestMonth.comparisonMultiplier ?: 0f) >= 1.1f
            if (hasComp) 610f else 560f
        } else {
            0f
        }
        val streakHeight = if (data.longestStreak != null) 380f else 0f
        val footerHeight = 110f

        val cardHeights = listOf(
            heroHeight,
            topSeriesHeight,
            spotlightHeight,
            biggestDayHeight,
            comebackHeight,
            stayedHeight,
            weeklyHeight,
            monthHeight,
            streakHeight,
        ).filter { it > 0f }

        val totalHeight = (
            48f +
                cardHeights.sum() +
                CARD_GAP * cardHeights.size +
                footerHeight
            ).toInt().coerceAtLeast(800)

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_BG)

        var y = 48f

        // Card 1: Hero
        drawHeroCard(canvas, y, heroHeight, data, coverBitmaps)
        y += heroHeight + CARD_GAP

        // Card 2: Top Series
        if (data.topSeries.isNotEmpty()) {
            drawTopSeriesCard(canvas, y, topSeriesHeight, data, coverBitmaps)
            y += topSeriesHeight + CARD_GAP
        }

        // Card 3: #1 Spotlight
        data.topOneSeries?.let { topOne ->
            drawSpotlightCard(canvas, y, spotlightHeight, data.year, topOne, coverBitmaps)
            y += spotlightHeight + CARD_GAP
        }

        // Card 4: Biggest Day
        data.biggestDay?.let { day ->
            drawBiggestDayCard(canvas, y, biggestDayHeight, data.year, day)
            y += biggestDayHeight + CARD_GAP
        }

        // Card 5: Comeback Story
        data.comebackStory?.let { comeback ->
            drawComebackCard(canvas, y, comebackHeight, data.year, comeback)
            y += comebackHeight + CARD_GAP
        }

        // Card 6: Stayed With You
        data.stayedStory?.let { stayed ->
            drawStayedCard(canvas, y, stayedHeight, data.year, stayed)
            y += stayedHeight + CARD_GAP
        }

        // Card 7: Weekly Rhythm
        data.weeklyRhythm?.let { rhythm ->
            drawWeeklyRhythmCard(canvas, y, weeklyHeight, data.year, rhythm)
            y += weeklyHeight + CARD_GAP
        }

        // Card 8: Biggest Month
        data.biggestMonth?.let { monthStat ->
            drawBiggestMonthCard(canvas, y, monthHeight, data.year, monthStat)
            y += monthHeight + CARD_GAP
        }

        // Card 9: Longest Streak
        data.longestStreak?.let { streak ->
            drawLongestStreakCard(canvas, y, streakHeight, data.year, streak)
            y += streakHeight + CARD_GAP
        }

        // Footer
        drawFooter(canvas, y, data.year)

        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        bitmap.recycle()
        return baos.toByteArray()
    }

    private suspend fun loadCoverBitmap(context: Context, coverData: Any): Bitmap? {
        return try {
            val request = ImageRequest.Builder(context)
                .data(coverData)
                .size(320, 480)
                .build()
            val drawable = context.imageLoader.execute(request).image?.asDrawable(context.resources)
            val bmp = drawable?.getBitmapOrNull() ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
                bmp.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bmp
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun drawCardBackground(
        canvas: Canvas,
        top: Float,
        height: Float,
        topColor: Int,
        bottomColor: Int,
    ): RectF {
        val rect = RectF(MARGIN_X, top, MARGIN_X + CARD_W, top + height)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.left,
                rect.bottom,
                topColor,
                bottomColor,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, CARD_RADIUS, CARD_RADIUS, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = COLOR_BORDER
        }
        canvas.drawRoundRect(rect, CARD_RADIUS, CARD_RADIUS, borderPaint)
        return rect
    }

    private fun drawCardHeader(canvas: Canvas, rect: RectF, year: Int) {
        val eyebrowPaint = textPaint(24f, COLOR_TEXT_EYEBROW, bold = true).apply {
            letterSpacing = 0.14f
        }
        val yearPaint = textPaint(26f, COLOR_TEXT_EYEBROW, bold = false).apply {
            textAlign = Paint.Align.RIGHT
        }
        val headerY = rect.top + CARD_PAD + 20f
        canvas.drawText("ANIYOMI", rect.left + CARD_PAD, headerY, eyebrowPaint)
        canvas.drawText(year.toString(), rect.right - CARD_PAD, headerY, yearPaint)
    }

    // ── Card 1: Hero ──────────────────────────────────────────────────────────
    private fun drawHeroCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        data: RecapData,
        bitmaps: Map<Any, Bitmap>,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF19172B.toInt(), 0xFF12111D.toInt())
        val collageHeight = 520f

        canvas.save()
        val clipPath = Path().apply {
            addRoundRect(rect, CARD_RADIUS, CARD_RADIUS, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        // Angled 2x4 cover collage
        val collageCovers = data.heroCovers.mapNotNull { bitmaps[it] }
        if (collageCovers.isNotEmpty()) {
            canvas.save()
            canvas.rotate(-11f, rect.centerX(), rect.top + collageHeight * 0.45f)
            val tileW = 240f
            val tileH = 340f
            val gap = 18f
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 215
            }
            for (r in 0..1) {
                for (c in 0..3) {
                    val bmp = collageCovers[(r * 4 + c) % collageCovers.size]
                    val lx = rect.left - 30f + c * (tileW + gap) + if (r == 1) 40f else 0f
                    val ty = rect.top - 95f + r * (tileH + gap)
                    drawRoundedBitmap(canvas, bmp, RectF(lx, ty, lx + tileW, ty + tileH), 22f, imgPaint)
                }
            }
            canvas.restore()
        }

        // Bottom dark fade over collage
        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.left,
                rect.top + collageHeight + 20f,
                intArrayOf(0x280A0A10, 0x9913121E.toInt(), 0xFF13121F.toInt()),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + collageHeight + 20f, fadePaint)

        // Solid bottom region for KPIs
        val bottomFill = Paint().apply { color = 0xFF13121F.toInt() }
        canvas.drawRect(rect.left, rect.top + collageHeight, rect.right, rect.bottom, bottomFill)

        // Title over bottom of collage
        val titlePaint = textPaint(74f, COLOR_TEXT_PRIMARY, bold = true)
        canvas.drawText("My ${data.year}", rect.left + CARD_PAD, rect.top + collageHeight - 130f, titlePaint)
        canvas.drawText("Yearly Recap", rect.left + CARD_PAD, rect.top + collageHeight - 48f, titlePaint)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        canvas.drawText("Aniyomi · Anime & Manga", rect.left + CARD_PAD, rect.top + collageHeight - 2f, subPaint)

        // KPI row
        val kpiLabelY = rect.top + collageHeight + 66f
        val kpiValY = kpiLabelY + 52f
        val labelPaint = textPaint(26f, COLOR_TEXT_SECONDARY, bold = false)
        val valPaint = textPaint(42f, COLOR_TEXT_PRIMARY, bold = true)

        val col1X = rect.left + CARD_PAD
        val col2X = rect.left + CARD_PAD + 410f
        val col3X = rect.left + CARD_PAD + 700f

        canvas.drawText("Total time", col1X, kpiLabelY, labelPaint)
        canvas.drawText(RecapFormatters.formatDuration(data.totalDurationMs), col1X, kpiValY, valPaint)

        canvas.drawText("Active days", col2X, kpiLabelY, labelPaint)
        canvas.drawText(data.activeDays.toString(), col2X, kpiValY, valPaint)

        canvas.drawText("Titles", col3X, kpiLabelY, labelPaint)
        canvas.drawText(data.titlesCount.toString(), col3X, kpiValY, valPaint)

        if (data.mangaDurationMs > 0L && data.animeDurationMs > 0L) {
            val splitPaint = textPaint(25f, COLOR_TEXT_SECONDARY, bold = false)
            val splitText = "Manga ${RecapFormatters.formatDuration(data.mangaDurationMs)}  ·  Anime ${RecapFormatters.formatDuration(data.animeDurationMs)}"
            canvas.drawText(splitText, col1X, kpiValY + 56f, splitPaint)
        }

        canvas.restore()

        // Re-stroke border on top of clipped content
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = COLOR_BORDER
        }
        canvas.drawRoundRect(rect, CARD_RADIUS, CARD_RADIUS, borderPaint)
    }

    // ── Card 2: Top Series ────────────────────────────────────────────────────
    private fun drawTopSeriesCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        data: RecapData,
        bitmaps: Map<Any, Bitmap>,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF171824.toInt(), 0xFF101118.toInt())
        drawCardHeader(canvas, rect, data.year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(56f, COLOR_TEXT_PRIMARY, bold = true)
        canvas.drawText("By time spent", rect.left + CARD_PAD, rect.top + 148f, subPaint)
        canvas.drawText("Your Top Series", rect.left + CARD_PAD, rect.top + 216f, titlePaint)

        val rankPaint = textPaint(30f, COLOR_TEXT_SECONDARY, bold = true)
        val rowTitlePaint = textPaint(32f, COLOR_TEXT_PRIMARY, bold = true)
        val rowTagPaint = textPaint(24f, COLOR_TEXT_EYEBROW, bold = false)
        val rowDurPaint = textPaint(29f, COLOR_TEXT_SECONDARY, bold = false).apply {
            textAlign = Paint.Align.RIGHT
        }
        val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BAR_MUTED }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        var rowY = rect.top + 266f
        data.topSeries.forEachIndexed { idx, series ->
            val centerY = rowY + 54f
            canvas.drawText("${idx + 1}.", rect.left + CARD_PAD, centerY + 10f, rankPaint)

            val coverRect = RectF(rect.left + CARD_PAD + 56f, rowY, rect.left + CARD_PAD + 130f, rowY + 108f)
            val bmp = series.coverData?.let { bitmaps[it] }
            if (bmp != null) {
                drawRoundedBitmap(canvas, bmp, coverRect, 14f, bmpPaint)
            } else {
                canvas.drawRoundRect(coverRect, 14f, 14f, placeholderPaint)
            }

            val durText = RecapFormatters.formatDuration(series.durationMs)
            val durWidth = rowDurPaint.measureText(durText)
            val textX = coverRect.right + 28f
            val maxTitleW = (rect.right - CARD_PAD - durWidth - 24f - textX).coerceAtLeast(120f)
            val ellipsized = TextUtils.ellipsize(series.title, rowTitlePaint, maxTitleW, TextUtils.TruncateAt.END).toString()

            canvas.drawText(ellipsized, textX, centerY - 2f, rowTitlePaint)
            canvas.drawText(if (series.isAnime) "Anime" else "Manga", textX, centerY + 34f, rowTagPaint)
            canvas.drawText(durText, rect.right - CARD_PAD, centerY + 10f, rowDurPaint)

            rowY += 136f
        }

        if (data.topSeriesSharePercent > 0) {
            canvas.drawText(
                "Together, ${data.topSeriesSharePercent}% of your time",
                rect.left + CARD_PAD,
                rect.bottom - 44f,
                subPaint,
            )
        }
    }

    // ── Card 3: #1 Spotlight ──────────────────────────────────────────────────
    private fun drawSpotlightCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        series: RecapData.RecapSeriesStat,
        bitmaps: Map<Any, Bitmap>,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF19172B.toInt(), 0xFF11111A.toInt())

        canvas.save()
        val clipPath = Path().apply {
            addRoundRect(rect, CARD_RADIUS, CARD_RADIUS, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val bmp = series.coverData?.let { bitmaps[it] }
        if (bmp != null) {
            val coverRect = RectF(rect.left + rect.width() * 0.35f, rect.top, rect.right, rect.bottom)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 150 }
            drawBitmapCenterCrop(canvas, bmp, coverRect, imgPaint)
        }

        // Left-to-right scrim
        val hScrim = Paint().apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.top,
                intArrayOf(0xFF141322.toInt(), 0xE6141322.toInt(), 0x33141322),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, hScrim)

        // Bottom scrim
        val vScrim = Paint().apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.left,
                rect.bottom,
                intArrayOf(0x66141322, 0x33141322, 0xF012111D.toInt()),
                floatArrayOf(0f, 0.6f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, vScrim)

        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(60f, COLOR_TEXT_PRIMARY, bold = true)
        val pctPaint = textPaint(98f, COLOR_LAVENDER, bold = true)

        val label = if (series.isAnime) "Your most-watched series" else "Your most-read series"
        canvas.drawText(label, rect.left + CARD_PAD, rect.top + 168f, subPaint)

        val maxTitleW = rect.width() - CARD_PAD * 2f
        val ellipsizedTitle = TextUtils.ellipsize(series.title, titlePaint, maxTitleW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipsizedTitle, rect.left + CARD_PAD, rect.top + 240f, titlePaint)

        series.author?.takeIf { it.isNotBlank() }?.let { author ->
            val ellipAuthor = TextUtils.ellipsize("By $author", subPaint, maxTitleW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellipAuthor, rect.left + CARD_PAD, rect.top + 286f, subPaint)
        }

        val pctText = "${series.sharePercent}%"
        val pctY = rect.bottom - 102f
        canvas.drawText(pctText, rect.left + CARD_PAD, pctY, pctPaint)

        val pctW = pctPaint.measureText(pctText)
        val shareDescX = rect.left + CARD_PAD + pctW + 28f
        canvas.drawText("Share of your time", shareDescX, pctY - 38f, subPaint)
        canvas.drawText("this year", shareDescX, pctY - 4f, subPaint)

        // Progress bar
        val barTop = rect.bottom - 62f
        val barRect = RectF(rect.left + CARD_PAD, barTop, rect.right - CARD_PAD, barTop + 12f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BAR_MUTED }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_LAVENDER }
        canvas.drawRoundRect(barRect, 6f, 6f, trackPaint)
        val fillW = barRect.width() * series.shareFraction.coerceIn(0.03f, 1f)
        canvas.drawRoundRect(RectF(barRect.left, barRect.top, barRect.left + fillW, barRect.bottom), 6f, 6f, fillPaint)

        canvas.restore()

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = COLOR_BORDER
        }
        canvas.drawRoundRect(rect, CARD_RADIUS, CARD_RADIUS, borderPaint)
    }

    // ── Card 4: Biggest Day ───────────────────────────────────────────────────
    private fun drawBiggestDayCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        stat: RecapData.BiggestDayStat,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF141C30.toInt(), 0xFF11121B.toInt())
        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(60f, COLOR_TEXT_PRIMARY, bold = true)
        val metricPaint = textPaint(86f, COLOR_SKY, bold = true)

        canvas.drawText(RecapFormatters.formatFullDayDate(stat.date), rect.left + CARD_PAD, rect.top + 150f, subPaint)
        canvas.drawText("Your biggest day", rect.left + CARD_PAD, rect.top + 220f, titlePaint)
        canvas.drawText(RecapFormatters.formatDuration(stat.totalDurationMs), rect.left + CARD_PAD, rect.top + 324f, metricPaint)

        val lineY = rect.top + 362f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xA69BC2FF.toInt() }
        canvas.drawRoundRect(RectF(rect.left + CARD_PAD, lineY, rect.right - CARD_PAD, lineY + 6f), 3f, 3f, linePaint)

        val caption = "${RecapFormatters.formatDuration(stat.topSeriesDurationMs)} on that day with ${stat.topSeriesTitle}"
        val ellipCaption = TextUtils.ellipsize(caption, subPaint, rect.width() - CARD_PAD * 2f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipCaption, rect.left + CARD_PAD, lineY + 48f, subPaint)
    }

    // ── Card 5: Comeback Story ────────────────────────────────────────────────
    private fun drawComebackCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        stat: RecapData.ComebackStoryStat,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF1D162C.toInt(), 0xFF12111A.toInt())
        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(56f, COLOR_TEXT_PRIMARY, bold = true)
        val metricPaint = textPaint(80f, COLOR_LAVENDER, bold = true)
        val datePaint = textPaint(28f, COLOR_TEXT_PRIMARY, bold = true)
        val dateRightPaint = textPaint(28f, COLOR_TEXT_PRIMARY, bold = true).apply {
            textAlign = Paint.Align.RIGHT
        }

        canvas.drawText("A story you picked up again", rect.left + CARD_PAD, rect.top + 148f, subPaint)
        val ellipTitle = TextUtils.ellipsize(stat.title, titlePaint, rect.width() - CARD_PAD * 2f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipTitle, rect.left + CARD_PAD, rect.top + 216f, titlePaint)
        canvas.drawText("${stat.gapDays} days", rect.left + CARD_PAD, rect.top + 314f, metricPaint)
        canvas.drawText("Between sessions", rect.left + CARD_PAD, rect.top + 356f, subPaint)

        // Timeline bar
        val tlY = rect.bottom - 52f
        val fromStr = RecapFormatters.formatShortDate(stat.fromDate)
        val toStr = RecapFormatters.formatShortDate(stat.toDate)
        canvas.drawText(fromStr, rect.left + CARD_PAD, tlY + 8f, datePaint)
        canvas.drawText(toStr, rect.right - CARD_PAD, tlY + 8f, dateRightPaint)

        val lineStartX = rect.left + CARD_PAD + datePaint.measureText(fromStr) + 28f
        val lineEndX = rect.right - CARD_PAD - datePaint.measureText(toStr) - 28f
        if (lineEndX > lineStartX + 20f) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_LAVENDER }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x77B7A6FF
                strokeWidth = 5f
            }
            canvas.drawLine(lineStartX, tlY, lineEndX, tlY, linePaint)
            canvas.drawCircle(lineStartX, tlY, 9f, dotPaint)
            canvas.drawCircle(lineEndX, tlY, 9f, dotPaint)
        }
    }

    // ── Card 6: Stayed With You ───────────────────────────────────────────────
    private fun drawStayedCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        stat: RecapData.StayedStoryStat,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF19172B.toInt(), 0xFF11111A.toInt())
        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(56f, COLOR_TEXT_PRIMARY, bold = true)
        val metricPaint = textPaint(80f, COLOR_LAVENDER, bold = true)

        canvas.drawText("A story that stayed with you", rect.left + CARD_PAD, rect.top + 148f, subPaint)
        val ellipTitle = TextUtils.ellipsize(stat.title, titlePaint, rect.width() - CARD_PAD * 2f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipTitle, rect.left + CARD_PAD, rect.top + 216f, titlePaint)

        val monthWord = if (stat.activeMonthsCount == 1) "month" else "months"
        canvas.drawText("${stat.activeMonthsCount} $monthWord", rect.left + CARD_PAD, rect.top + 312f, metricPaint)
        canvas.drawText("You came back on ${stat.activeDaysCount} different days", rect.left + CARD_PAD, rect.top + 354f, subPaint)

        // 12-month pill strip
        val stripTop = rect.bottom - 94f
        val gap = 12f
        val availW = rect.width() - CARD_PAD * 2f
        val pillW = (availW - gap * 11f) / 12f
        val pillH = 28f
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_LAVENDER }
        val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PILL_INACTIVE }

        for (m in 1..12) {
            val active = m in stat.activeMonthNumbers
            val px = rect.left + CARD_PAD + (m - 1) * (pillW + gap)
            canvas.drawRoundRect(RectF(px, stripTop, px + pillW, stripTop + pillH), 9f, 9f, if (active) activePaint else inactivePaint)
            val numPaint = textPaint(22f, if (active) COLOR_TEXT_PRIMARY else COLOR_TEXT_EYEBROW, bold = active).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(m.toString(), px + pillW / 2f, stripTop + pillH + 30f, numPaint)
        }
    }

    // ── Card 7: Weekly Rhythm ─────────────────────────────────────────────────
    private fun drawWeeklyRhythmCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        stat: RecapData.WeeklyRhythmStat,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF1D162C.toInt(), 0xFF12111A.toInt())
        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(56f, COLOR_TEXT_PRIMARY, bold = true)
        val peakName = RecapFormatters.formatDayOfWeekFull(stat.peakDay)
        val dayWord = if (stat.peakDayCount == 1) "active day" else "active days"

        canvas.drawText("Your weekly rhythm", rect.left + CARD_PAD, rect.top + 148f, subPaint)
        canvas.drawText("$peakName was", rect.left + CARD_PAD, rect.top + 216f, titlePaint)
        canvas.drawText("your favorite day", rect.left + CARD_PAD, rect.top + 278f, titlePaint)
        canvas.drawText("$peakName · ${stat.peakDayCount} $dayWord", rect.left + CARD_PAD, rect.top + 324f, subPaint)

        // 7-bar chart
        val chartBottom = rect.bottom - 76f
        val maxBarH = 148f
        val maxCount = stat.countsByDay.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        val gap = 18f
        val availW = rect.width() - CARD_PAD * 2f
        val barW = (availW - gap * 6f) / 7f
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_LAVENDER }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BAR_MUTED }

        stat.countsByDay.forEachIndexed { idx, (dow, count) ->
            val isPeak = dow == stat.peakDay
            val frac = if (count > 0) (count.toFloat() / maxCount.toFloat()).coerceIn(0.14f, 1f) else 0.06f
            val bh = maxBarH * frac
            val bx = rect.left + CARD_PAD + idx * (barW + gap)
            canvas.drawRoundRect(
                RectF(bx, chartBottom - bh, bx + barW, chartBottom),
                16f,
                16f,
                if (isPeak) peakPaint else mutedPaint,
            )
            val lblPaint = textPaint(24f, if (isPeak) COLOR_TEXT_PRIMARY else COLOR_TEXT_EYEBROW, bold = isPeak).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(RecapFormatters.formatDayOfWeekShort(dow), bx + barW / 2f, chartBottom + 36f, lblPaint)
        }
    }

    // ── Card 8: Biggest Month ─────────────────────────────────────────────────
    private fun drawBiggestMonthCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        stat: RecapData.BiggestMonthStat,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF141C30.toInt(), 0xFF11121B.toInt())
        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(62f, COLOR_TEXT_PRIMARY, bold = true)
        val metricPaint = textPaint(76f, COLOR_SKY, bold = true)

        canvas.drawText("Your biggest month", rect.left + CARD_PAD, rect.top + 148f, subPaint)
        canvas.drawText(RecapFormatters.formatMonthFull(stat.peakMonth), rect.left + CARD_PAD, rect.top + 220f, titlePaint)
        canvas.drawText(RecapFormatters.formatDuration(stat.peakDurationMs), rect.left + CARD_PAD, rect.top + 308f, metricPaint)

        val hasComp = stat.comparisonMonth != null && (stat.comparisonMultiplier ?: 0f) >= 1.1f
        val chartBottom = if (hasComp) rect.bottom - 122f else rect.bottom - 76f
        val maxBarH = 148f
        val maxDur = stat.durationsByMonth.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val gap = 12f
        val availW = rect.width() - CARD_PAD * 2f
        val barW = (availW - gap * 11f) / 12f
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SKY }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BAR_MUTED }

        stat.durationsByMonth.forEachIndexed { idx, dur ->
            val m = idx + 1
            val isPeak = m == stat.peakMonth
            val frac = if (dur > 0L) (dur.toDouble() / maxDur.toDouble()).toFloat().coerceIn(0.12f, 1f) else 0.05f
            val bh = maxBarH * frac
            val bx = rect.left + CARD_PAD + idx * (barW + gap)
            canvas.drawRoundRect(
                RectF(bx, chartBottom - bh, bx + barW, chartBottom),
                12f,
                12f,
                if (isPeak) peakPaint else mutedPaint,
            )
            val lblPaint = textPaint(22f, if (isPeak) COLOR_TEXT_PRIMARY else COLOR_TEXT_EYEBROW, bold = isPeak).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(m.toString(), bx + barW / 2f, chartBottom + 32f, lblPaint)
        }

        if (hasComp) {
            val compName = RecapFormatters.formatMonthFull(stat.comparisonMonth!!)
            val multStr = RecapFormatters.formatMultiplier(stat.comparisonMultiplier!!)
            canvas.drawText("$multStr the time in $compName", rect.left + CARD_PAD, rect.bottom - 44f, subPaint)
        }
    }

    // ── Card 9: Longest Streak ────────────────────────────────────────────────
    private fun drawLongestStreakCard(
        canvas: Canvas,
        top: Float,
        height: Float,
        year: Int,
        stat: RecapData.LongestStreakStat,
    ) {
        val rect = drawCardBackground(canvas, top, height, 0xFF171824.toInt(), 0xFF101118.toInt())
        drawCardHeader(canvas, rect, year)

        val subPaint = textPaint(28f, COLOR_TEXT_SECONDARY, bold = false)
        val titlePaint = textPaint(60f, COLOR_TEXT_PRIMARY, bold = true)
        val dayWord = if (stat.streakDays == 1) "day" else "days"

        canvas.drawText("Your longest streak", rect.left + CARD_PAD, rect.top + 150f, subPaint)
        canvas.drawText("${stat.streakDays} $dayWord in a row", rect.left + CARD_PAD, rect.top + 222f, titlePaint)

        val pillCount = stat.streakDays.coerceIn(1, 14)
        val pillTop = rect.top + 272f
        val pillH = 22f
        val gap = 12f
        val availW = rect.width() - CARD_PAD * 2f
        val pillW = (availW - gap * (pillCount - 1)) / pillCount
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_LAVENDER }

        for (i in 0 until pillCount) {
            val px = rect.left + CARD_PAD + i * (pillW + gap)
            canvas.drawRoundRect(RectF(px, pillTop, px + pillW, pillTop + pillH), 11f, 11f, pillPaint)
        }

        val dateRange = if (stat.startDate == stat.endDate) {
            RecapFormatters.formatShortDate(stat.startDate)
        } else {
            "${RecapFormatters.formatShortDate(stat.startDate)} – ${RecapFormatters.formatShortDate(stat.endDate)}"
        }
        canvas.drawText(dateRange, rect.left + CARD_PAD, pillTop + pillH + 46f, subPaint)
    }

    private fun drawFooter(canvas: Canvas, top: Float, year: Int) {
        val footerPaint = textPaint(26f, COLOR_TEXT_SECONDARY, bold = false).apply {
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Aniyomi · $year Yearly Recap", WIDTH / 2f, top + 46f, footerPaint)
    }

    private fun textPaint(sizePx: Float, colorInt: Int, bold: Boolean): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizePx
            color = colorInt
            typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
        }
    }

    private fun drawRoundedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        dest: RectF,
        radius: Float,
        paint: Paint,
    ) {
        canvas.save()
        val path = Path().apply { addRoundRect(dest, radius, radius, Path.Direction.CW) }
        canvas.clipPath(path)
        drawBitmapCenterCrop(canvas, bitmap, dest, paint)
        canvas.restore()
    }

    private fun drawBitmapCenterCrop(
        canvas: Canvas,
        bitmap: Bitmap,
        dest: RectF,
        paint: Paint,
    ) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val destRatio = dest.width() / dest.height()
        val srcRatio = bw / bh
        val srcRect = if (srcRatio > destRatio) {
            val cropW = bh * destRatio
            val left = ((bw - cropW) / 2f).toInt()
            Rect(left, 0, (left + cropW).toInt(), bitmap.height)
        } else {
            val cropH = bw / destRatio
            val top = ((bh - cropH) / 2f).toInt()
            Rect(0, top, bitmap.width, (top + cropH).toInt())
        }
        canvas.drawBitmap(bitmap, srcRect, dest, paint)
    }
}
