package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.MainTab
import com.example.ui.components.SettingsDialog
import com.example.ui.components.StudioTopBar
import com.example.ui.screens.GenerateScreen
import com.example.ui.screens.MaterialScreen
import com.example.ui.screens.PreviewScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.SmartPaperStudioTheme
import com.example.viewmodel.PaperStudioViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartPaperStudioTheme {
                SmartPaperStudioApp()
            }
        }
    }
}

@Composable
fun SmartPaperStudioApp(
    viewModel: PaperStudioViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (state.currentTab != MainTab.SETUP) {
        BackHandler {
            viewModel.selectMainTab(MainTab.SETUP)
        }
    }

    val hasConfiguredKey = state.userApiKey.isNotBlank() || state.hasEnvFallbackKey

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                StudioTopBar(
                    activeProfile = state.activeProfile,
                    hasConfiguredKey = hasConfiguredKey,
                    selectedModel = state.selectedModel,
                    onOpenSettings = viewModel::openSettings
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = state.currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectMainTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = state.currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectMainTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.currentTab) {
                        MainTab.SETUP -> SetupScreen(
                            state = state,
                            onSwitchProfile = viewModel::switchProfile,
                            onCreateProfile = viewModel::createNewProfile,
                            onDeleteProfile = viewModel::deleteActiveProfile,
                            onUpdateProfile = viewModel::updateActiveProfile,
                            onUploadLogo = viewModel::uploadLogoForActiveProfile,
                            onClearLogo = viewModel::clearActiveProfileLogo,
                            onExportBackup = viewModel::exportBackupToUri,
                            onImportBackup = viewModel::importBackupFromUri
                        )

                        MainTab.MATERIAL -> MaterialScreen(
                            state = state,
                            onSelectMaterialTab = viewModel::selectMaterialTab,
                            onUpdatePastedText = viewModel::updatePastedText,
                            onPickPdfUri = viewModel::loadPdfUri,
                            onUpdatePdfRange = viewModel::updatePdfPageRangeInput,
                            onReExtractPdf = viewModel::reExtractPdfPages,
                            onCopyPdfToPaste = viewModel::appendPdfToPasteText,
                            onClearPdf = viewModel::clearPdf,
                            onAddImages = viewModel::addScannedImages,
                            onRemoveImage = viewModel::removeScannedImage,
                            onClearImages = viewModel::clearScannedImages,
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )

                        MainTab.GENERATE -> GenerateScreen(
                            state = state,
                            onUpdateRules = viewModel::updateQuestionRules,
                            onGenerateClick = viewModel::generatePaperWithAi,
                            onOpenSettings = viewModel::openSettings
                        )

                        MainTab.PREVIEW -> PreviewScreen(
                            state = state,
                            onSelectPreset = viewModel::selectPreset,
                            onToggleOrientation = viewModel::toggleOrientation,
                            onSelectMargins = viewModel::selectMargins,
                            onUpdateLayout = viewModel::updateLayoutConfig,
                            onUpdatePaper = viewModel::updatePaper,
                            onToggleAnswerKey = viewModel::toggleAnswerKey,
                            onUpdateMcq = viewModel::updateMcq,
                            onAddMcq = viewModel::addMcq,
                            onDeleteMcq = viewModel::deleteMcq,
                            onMoveMcq = viewModel::moveMcq,
                            onUpdateSubjective = viewModel::updateSubjective,
                            onAddSubjective = viewModel::addSubjective,
                            onDeleteSubjective = viewModel::deleteSubjective,
                            onMoveSubjective = viewModel::moveSubjective,
                            onRegenerateSection = viewModel::regenerateSectionWithAi,
                            onSaveToLibrary = viewModel::saveCurrentPaperToLibrary,
                            onExportPdfUri = viewModel::exportPdfToUri,
                            onSharePdf = viewModel::sharePdf
                        )

                        MainTab.SAVED -> SavedScreen(
                            state = state,
                            onOpenPaper = viewModel::loadSavedPaper,
                            onDuplicatePaper = viewModel::duplicateSavedPaper,
                            onDeletePaper = viewModel::deleteSavedPaper
                        )
                    }
                }
            }
        }
    }

    if (state.showSettingsDialog) {
        SettingsDialog(
            currentApiKey = state.userApiKey,
            currentModel = state.selectedModel,
            hasEnvFallback = state.hasEnvFallbackKey,
            onDismiss = viewModel::dismissSettings,
            onSave = viewModel::saveApiSettings
        )
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean): ImageVector = when (tab) {
    MainTab.SETUP -> if (selected) Icons.Filled.School else Icons.Outlined.School
    MainTab.MATERIAL -> if (selected) Icons.Filled.MenuBook else Icons.Outlined.MenuBook
    MainTab.GENERATE -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    MainTab.PREVIEW -> if (selected) Icons.Filled.Description else Icons.Outlined.Description
    MainTab.SAVED -> if (selected) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder
}
