package eu.kanade.tachiyomi.ui.entries

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.network.services.AniListRecommendation
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding

data class RecommendationsScreen(
    val title: String,
    val recommendations: List<AniListRecommendation>,
    val isManga: Boolean,
    val sourceId: Long? = null,
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        var resolvingTitle by remember { mutableStateOf<String?>(null) }

        Scaffold(
            topBar = {
                AppBar(
                    title = "Suggestions for ${this.title}",
                    navigateUp = { navigator.pop() },
                )
            },
        ) { contentPadding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                contentPadding = PaddingValues(
                    start = MaterialTheme.padding.medium,
                    end = MaterialTheme.padding.medium,
                    top = contentPadding.calculateTopPadding() + MaterialTheme.padding.small,
                    bottom = contentPadding.calculateBottomPadding() + MaterialTheme.padding.small,
                ),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                items(recommendations) { recommendation ->
                    RecommendationGridItem(
                        recommendation = recommendation,
                        isLoading = resolvingTitle == recommendation.title,
                        enabled = resolvingTitle == null,
                        onClick = {
                            if (resolvingTitle != null) return@RecommendationGridItem
                            resolvingTitle = recommendation.title
                            scope.launch {
                                try {
                                    if (isManga) {
                                        RecommendationResolver.openMangaRecommendation(
                                            navigator = navigator,
                                            sourceId = sourceId,
                                            recommendation = recommendation,
                                        )
                                    } else {
                                        RecommendationResolver.openAnimeRecommendation(
                                            navigator = navigator,
                                            sourceId = sourceId,
                                            recommendation = recommendation,
                                        )
                                    }
                                } finally {
                                    resolvingTitle = null
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun RecommendationGridItem(
        recommendation: AniListRecommendation,
        isLoading: Boolean,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        Column(
            modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                AsyncImage(
                    model = recommendation.coverImage,
                    contentDescription = recommendation.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = Color.White,
                        )
                    }
                }
            }
            Text(
                text = recommendation.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
