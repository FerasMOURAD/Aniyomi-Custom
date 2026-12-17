package eu.kanade.tachiyomi.ui.entries

import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.tachiyomi.network.services.AniListRecommendation
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.anime.isLocalOrStub
import eu.kanade.tachiyomi.source.manga.isLocalOrStub
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.GlobalAnimeSearchScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.GlobalMangaSearchScreen
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object RecommendationResolver {

    private const val SEARCH_TIMEOUT_MS = 10_000L

    private val EDITION_TAG_REGEX = Regex(
        """\s*[\(\[](official|colored|full color|digital|digital colored|manga|anime|tv|dub|sub|uncensored|remastered|hd|eng|english)[\)\]]\s*""",
        RegexOption.IGNORE_CASE,
    )
    private val PUNCTUATION_REGEX = Regex("""[^\p{L}\p{N}]+""")
    private val ALNUM_STRIP_REGEX = Regex("""[^\p{L}\p{N}]""")

    private val SPINOFF_WORDS = listOf(
        "gaiden",
        "boruto",
        "next generations",
        "shippuden",
        "doujinshi",
        "dj",
        "anthology",
        "spin off",
        "spinoff",
        "side story",
        "parody",
        "one shot",
        "oneshot",
        "ova",
        "ona",
        "movie",
        "special",
        "recap",
        "season 2",
        "season 3",
        "2nd season",
        "3rd season",
        "part 2",
    )

    suspend fun openMangaRecommendation(
        navigator: Navigator,
        sourceId: Long?,
        recommendation: AniListRecommendation,
    ) {
        val localMangaId = if (sourceId != null) {
            findMangaInSource(sourceId, recommendation)
        } else {
            null
        }

        withContext(Dispatchers.Main) {
            if (localMangaId != null) {
                navigator.push(MangaScreen(localMangaId, fromSource = true))
            } else {
                navigator.push(GlobalMangaSearchScreen(recommendation.title))
            }
        }
    }

    suspend fun openAnimeRecommendation(
        navigator: Navigator,
        sourceId: Long?,
        recommendation: AniListRecommendation,
    ) {
        val localAnimeId = if (sourceId != null) {
            findAnimeInSource(sourceId, recommendation)
        } else {
            null
        }

        withContext(Dispatchers.Main) {
            if (localAnimeId != null) {
                navigator.push(AnimeScreen(localAnimeId, fromSource = true))
            } else {
                navigator.push(GlobalAnimeSearchScreen(recommendation.title))
            }
        }
    }

    private suspend fun findMangaInSource(
        sourceId: Long,
        recommendation: AniListRecommendation,
    ): Long? = withContext(Dispatchers.IO) {
        val sourceManager: MangaSourceManager = Injekt.get()
        val networkToLocalManga: NetworkToLocalManga = Injekt.get()
        val source = sourceManager.get(sourceId) as? CatalogueSource ?: return@withContext null
        if (source.isLocalOrStub()) return@withContext null

        val candidateQueries = recommendation.allTitles().take(2)
        for (query in candidateQueries) {
            try {
                val page = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                    source.getSearchManga(1, query, source.getFilterList())
                } ?: continue

                val matched = findBestMatch(page.mangas, recommendation.allTitles()) { it.title }
                if (matched != null) {
                    val localManga = networkToLocalManga.await(matched.toDomainManga(source.id))
                    return@withContext localManga.id
                }
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "In-source manga search failed for $query on ${source.name}" }
            }
        }
        null
    }

    private suspend fun findAnimeInSource(
        sourceId: Long,
        recommendation: AniListRecommendation,
    ): Long? = withContext(Dispatchers.IO) {
        val sourceManager: AnimeSourceManager = Injekt.get()
        val networkToLocalAnime: NetworkToLocalAnime = Injekt.get()
        val source = sourceManager.get(sourceId) ?: return@withContext null
        if (source.isLocalOrStub()) return@withContext null

        val candidateQueries = recommendation.allTitles().take(2)
        for (query in candidateQueries) {
            try {
                val page = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                    source.getSearchAnime(1, query, source.getFilterList())
                } ?: continue

                val matched = findBestMatch(page.animes, recommendation.allTitles()) { it.title }
                if (matched != null) {
                    val localAnime = networkToLocalAnime.await(matched.toDomainAnime(source.id))
                    return@withContext localAnime.id
                }
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "In-source anime search failed for $query on ${source.name}" }
            }
        }
        null
    }

    private fun <T> findBestMatch(
        candidates: List<T>,
        queryTitles: List<String>,
        titleOf: (T) -> String,
    ): T? {
        if (candidates.isEmpty() || queryTitles.isEmpty()) return null

        val normalizedQueries = queryTitles
            .map { normalize(it) }
            .filter { it.isNotBlank() }
            .distinct()
        val alnumQueries = queryTitles
            .map { stripAlnum(it) }
            .filter { it.isNotBlank() }
            .distinct()

        if (normalizedQueries.isEmpty()) return null

        // Tier 1: Exact normalized title match (or exact after stripping edition tags like "(Colored)")
        val exactMatch = candidates.firstOrNull { candidate ->
            val raw = titleOf(candidate)
            val norm = normalize(raw)
            val stripped = normalize(EDITION_TAG_REGEX.replace(raw, " "))
            val alnum = stripAlnum(raw)
            norm in normalizedQueries || stripped in normalizedQueries || alnum in alnumQueries
        }
        if (exactMatch != null) return exactMatch

        // Tier 2: Candidate starts with the exact query title (avoiding sequels/spinoffs unless requested)
        val prefixMatches = candidates.mapNotNull { candidate ->
            val raw = titleOf(candidate)
            val norm = normalize(raw)
            val matchedQuery = normalizedQueries.firstOrNull { q ->
                norm.startsWith("$q ") && !hasUnrequestedSpinoff(norm, q)
            } ?: return@mapNotNull null
            val extraLen = norm.length - matchedQuery.length
            if (extraLen <= 22) candidate to extraLen else null
        }
        if (prefixMatches.isNotEmpty()) {
            return prefixMatches.minByOrNull { it.second }?.first
        }

        // Tier 3: Longer title contained with small length delta (e.g., leading "The " or minor subtitle)
        val closeMatches = candidates.mapNotNull { candidate ->
            val raw = titleOf(candidate)
            val norm = normalize(raw)
            val matchedQuery = normalizedQueries.firstOrNull { q ->
                q.length >= 6 &&
                    (norm.contains(q) || q.contains(norm)) &&
                    !hasUnrequestedSpinoff(norm, q)
            } ?: return@mapNotNull null
            val diff = kotlin.math.abs(norm.length - matchedQuery.length)
            if (diff <= 14) candidate to diff else null
        }
        return closeMatches.minByOrNull { it.second }?.first
    }

    private fun hasUnrequestedSpinoff(normCandidate: String, normQuery: String): Boolean {
        return SPINOFF_WORDS.any { word ->
            val candidateHas = containsWord(normCandidate, word)
            val queryHas = containsWord(normQuery, word)
            candidateHas && !queryHas
        }
    }

    private fun containsWord(text: String, word: String): Boolean {
        return text == word ||
            text.startsWith("$word ") ||
            text.endsWith(" $word") ||
            text.contains(" $word ")
    }

    private fun normalize(text: String): String {
        return PUNCTUATION_REGEX.replace(text.lowercase(), " ").trim()
    }

    private fun stripAlnum(text: String): String {
        return ALNUM_STRIP_REGEX.replace(text.lowercase(), "")
    }
}
