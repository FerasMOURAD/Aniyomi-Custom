package eu.kanade.tachiyomi.ui.stats.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.stats.RecapScreenContent
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

private val TopBarBg = Color(0xFF0A0A10)
private val TopBarContent = Color(0xFFF5F6FA)
private val YearChipBg = Color(0xFF1D1E2E)
private val YearChipAccent = Color(0xFFB7A6FF)

data class YearlyRecapScreen(
    val initialYear: Int = LocalDate.now().year,
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val imageSaver: ImageSaver = remember { Injekt.get() }
        val screenModel = rememberScreenModel { YearlyRecapScreenModel(initialYear = initialYear) }
        val state by screenModel.state.collectAsState()

        var showYearMenu by remember { mutableStateOf(false) }
        var isExporting by remember { mutableStateOf(false) }

        val successData = (state as? YearlyRecapState.Success)?.data

        Scaffold(
            containerColor = TopBarBg,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Yearly Recap",
                                fontWeight = FontWeight.Bold,
                                color = TopBarContent,
                                fontSize = 20.sp,
                            )
                            if (successData != null) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(YearChipBg)
                                            .clickable(enabled = successData.availableYears.size > 1) {
                                                showYearMenu = true
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = successData.year.toString(),
                                            color = YearChipAccent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (successData.availableYears.size > 1) {
                                            Icon(
                                                imageVector = Icons.Outlined.ArrowDropDown,
                                                contentDescription = "Select year",
                                                tint = YearChipAccent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = showYearMenu,
                                        onDismissRequest = { showYearMenu = false },
                                    ) {
                                        successData.availableYears.forEach { yearOption ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = yearOption.toString(),
                                                        fontWeight = if (yearOption == successData.year) {
                                                            FontWeight.Bold
                                                        } else {
                                                            FontWeight.Normal
                                                        },
                                                    )
                                                },
                                                onClick = {
                                                    showYearMenu = false
                                                    screenModel.selectYear(yearOption)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = navigator::pop) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                tint = TopBarContent,
                            )
                        }
                    },
                    actions = {
                        if (successData != null && !successData.isEmpty) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(end = 16.dp)
                                        .size(22.dp),
                                    color = YearChipAccent,
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                IconButton(
                                    onClick = {
                                        isExporting = true
                                        scope.launch {
                                            try {
                                                RecapImageExporter.saveToGallery(context, imageSaver, successData)
                                                context.toast("Saved ${successData.year} Recap to Gallery")
                                            } catch (e: Exception) {
                                                logcat(LogPriority.ERROR, throwable = e)
                                                context.toast("Failed to save Recap image")
                                            } finally {
                                                isExporting = false
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = "Save image",
                                        tint = TopBarContent,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        isExporting = true
                                        scope.launch {
                                            try {
                                                val uri = RecapImageExporter.exportForShare(context, imageSaver, successData)
                                                context.startActivity(
                                                    uri.toShareIntent(context, type = "image/png"),
                                                )
                                            } catch (e: Exception) {
                                                logcat(LogPriority.ERROR, throwable = e)
                                                context.toast("Failed to share Recap image")
                                            } finally {
                                                isExporting = false
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = "Share image",
                                        tint = TopBarContent,
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = TopBarBg,
                        titleContentColor = TopBarContent,
                    ),
                )
            },
        ) { contentPadding ->
            when (val current = state) {
                is YearlyRecapState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TopBarBg)
                            .padding(contentPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = YearChipAccent)
                    }
                }
                is YearlyRecapState.Success -> {
                    RecapScreenContent(
                        data = current.data,
                        contentPadding = contentPadding,
                    )
                }
            }
        }
    }
}
