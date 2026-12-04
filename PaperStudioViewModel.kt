package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StudioStorageRepository
import com.example.export.PaperPrintAndPdfExporter
import com.example.model.AiGenerationState
import com.example.model.DimensionUnit
import com.example.model.ExamPaper
import com.example.model.ExamSectionType
import com.example.model.MainTab
import com.example.model.MarginPreset
import com.example.model.MaterialTab
import com.example.model.McqQuestion
import com.example.model.PageLayoutConfig
import com.example.model.PageOrientation
import com.example.model.PageSizePreset
import com.example.model.PdfDocumentState
import com.example.model.QuestionRulesConfig
import com.example.model.ScannedImageItem
import com.example.model.SchoolProfile
import com.example.model.StudioBackup
import com.example.model.SubjectiveQuestion
import com.example.service.GeminiPaperService
import com.example.service.PdfExtractorService
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PaperStudioUiState(
    val currentTab: MainTab = MainTab.SETUP,
    val materialTab: MaterialTab = MaterialTab.PASTE,
    val profiles: List<SchoolProfile> = emptyList(),
    val activeProfileId: String = "",
    val pastedText: String = "",
    val pdfUri: Uri? = null,
    val pdfState: PdfDocumentState = PdfDocumentState(),
    val isExtractingPdf: Boolean = false,
    val scannedImages: List<ScannedImageItem> = emptyList(),
    val questionRules: QuestionRulesConfig = QuestionRulesConfig(),
    val layoutConfig: PageLayoutConfig = PageLayoutConfig(),
    val currentPaper: ExamPaper = ExamPaper(),
    val savedPapers: List<ExamPaper> = emptyList(),
    val aiState: AiGenerationState = AiGenerationState.Idle,
    val userApiKey: String = "",
    val selectedModel: String = StudioStorageRepository.DEFAULT_MODEL,
    val hasEnvFallbackKey: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val isExportingPdf: Boolean = false
) {
    val activeProfile: SchoolProfile
        get() = profiles.firstOrNull { it.id == activeProfileId }
            ?: profiles.firstOrNull()
            ?: SchoolProfile()
}

class PaperStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = StudioStorageRepository(application)
    private val pdfExtractor = PdfExtractorService(application)
    private val geminiService = GeminiPaperService()

    private val _uiState = MutableStateFlow(
        PaperStudioUiState(hasEnvFallbackKey = repo.hasEnvironmentFallbackKey())
    )
    val uiState: StateFlow<PaperStudioUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            val backup = repo.loadStudioBackup()
            val savedKey = repo.userApiKeyFlow.first()
            val savedModel = repo.selectedModelFlow.first()
            val savedPaste = repo.pastedMaterialFlow.first()

            _uiState.update {
                it.copy(
                    profiles = backup.profiles,
                    activeProfileId = backup.activeProfileId,
                    savedPapers = backup.savedPapers,
                    currentPaper = backup.currentDraftPaper ?: repo.createStarterPaper(backup.activeProfileId),
                    questionRules = backup.questionRules,
                    layoutConfig = backup.layoutConfig,
                    userApiKey = savedKey,
                    selectedModel = savedModel,
                    pastedText = savedPaste,
                    hasEnvFallbackKey = repo.hasEnvironmentFallbackKey()
                )
            }
        }
    }

    private fun persistCurrentState() {
        val state = _uiState.value
        val backup = StudioBackup(
            activeProfileId = state.activeProfileId,
            profiles = state.profiles,
            savedPapers = state.savedPapers,
            currentDraftPaper = state.currentPaper,
            questionRules = state.questionRules,
            layoutConfig = state.layoutConfig
        )
        viewModelScope.launch {
            repo.saveStudioBackup(backup)
        }
    }

    fun selectMainTab(tab: MainTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun selectMaterialTab(tab: MaterialTab) {
        _uiState.update { it.copy(materialTab = tab) }
    }

    // --- Settings Modal ---
    fun openSettings() {
        _uiState.update { it.copy(showSettingsDialog = true) }
    }

    fun dismissSettings() {
        _uiState.update { it.copy(showSettingsDialog = false) }
    }

    fun saveApiSettings(apiKey: String, model: String) {
        val cleanModel = model.trim().ifEmpty { StudioStorageRepository.DEFAULT_MODEL }
        viewModelScope.launch {
            repo.saveApiSettings(apiKey, cleanModel)
            _uiState.update {
                it.copy(
                    userApiKey = apiKey.trim(),
                    selectedModel = cleanModel,
                    showSettingsDialog = false
                )
            }
            _toastEvents.tryEmit("API settings saved ($cleanModel).")
        }
    }

    // --- School Profiles ---
    fun switchProfile(profileId: String) {
        _uiState.update {
            it.copy(
                activeProfileId = profileId,
                currentPaper = it.currentPaper.copy(profileId = profileId)
            )
        }
        persistCurrentState()
    }

    fun createNewProfile() {
        val newProfile = SchoolProfile(
            id = UUID.randomUUID().toString(),
            schoolName = "New School Profile",
            campusAddress = "",
            principalOrTeacher = "",
            logoBase64 = null
        )
        _uiState.update {
            it.copy(
                profiles = it.profiles + newProfile,
                activeProfileId = newProfile.id,
                currentPaper = it.currentPaper.copy(profileId = newProfile.id)
            )
        }
        persistCurrentState()
        _toastEvents.tryEmit("Created new school profile.")
    }

    fun updateActiveProfile(
        schoolName: String? = null,
        campusAddress: String? = null,
        principalOrTeacher: String? = null
    ) {
        _uiState.update { state ->
            val updated = state.profiles.map { p ->
                if (p.id == state.activeProfileId) {
                    p.copy(
                        schoolName = schoolName ?: p.schoolName,
                        campusAddress = campusAddress ?: p.campusAddress,
                        principalOrTeacher = principalOrTeacher ?: p.principalOrTeacher
                    )
                } else p
            }
            state.copy(profiles = updated)
        }
        persistCurrentState()
    }

    fun uploadLogoForActiveProfile(uri: Uri) {
        viewModelScope.launch {
            val res = repo.compressUriToBase64(
                uri = uri,
                maxDimensionPx = 280,
                jpegQuality = 85,
                preserveTransparency = true
            )
            res.onSuccess { b64 ->
                _uiState.update { state ->
                    val updated = state.profiles.map { p ->
                        if (p.id == state.activeProfileId) p.copy(logoBase64 = b64) else p
                    }
                    state.copy(profiles = updated)
                }
                persistCurrentState()
                _toastEvents.tryEmit("School logo updated & compressed.")
            }.onFailure { e ->
                _toastEvents.tryEmit(e.message ?: "Failed to load logo image.")
            }
        }
    }

    fun clearActiveProfileLogo() {
        _uiState.update { state ->
            val updated = state.profiles.map { p ->
                if (p.id == state.activeProfileId) p.copy(logoBase64 = null) else p
            }
            state.copy(profiles = updated)
        }
        persistCurrentState()
    }

    fun deleteActiveProfile() {
        val current = _uiState.value
        if (current.profiles.size <= 1) {
            _toastEvents.tryEmit("At least one school profile must remain.")
            return
        }
        val remaining = current.profiles.filterNot { it.id == current.activeProfileId }
        val nextId = remaining.first().id
        _uiState.update {
            it.copy(
                profiles = remaining,
                activeProfileId = nextId,
                currentPaper = it.currentPaper.copy(profileId = nextId)
            )
        }
        persistCurrentState()
        _toastEvents.tryEmit("School profile deleted.")
    }

    // --- Backup & Restore (.json) ---
    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val state = _uiState.value
            val backup = StudioBackup(
                activeProfileId = state.activeProfileId,
                profiles = state.profiles,
                savedPapers = state.savedPapers,
                currentDraftPaper = state.currentPaper,
                questionRules = state.questionRules,
                layoutConfig = state.layoutConfig
            )
            repo.exportBackupToUri(uri, backup)
                .onSuccess { _toastEvents.tryEmit("Backup exported (.json) with ${backup.profiles.size} profile(s) & ${backup.savedPapers.size} paper(s).") }
                .onFailure { _toastEvents.tryEmit(it.message ?: "Backup export failed.") }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            repo.importBackupFromUri(uri)
                .onSuccess { restored ->
                    _uiState.update {
                        it.copy(
                            profiles = restored.profiles,
                            activeProfileId = restored.activeProfileId,
                            savedPapers = restored.savedPapers,
                            currentPaper = restored.currentDraftPaper ?: it.currentPaper,
                            questionRules = restored.questionRules,
                            layoutConfig = restored.layoutConfig
                        )
                    }
                    _toastEvents.tryEmit("Backup restored: ${restored.profiles.size} profile(s), ${restored.savedPapers.size} paper(s).")
                }
                .onFailure { _toastEvents.tryEmit(it.message ?: "Invalid backup JSON file.") }
        }
    }

    // --- Material Inputs ---
    fun updatePastedText(text: String) {
        _uiState.update { it.copy(pastedText = text) }
        viewModelScope.launch {
            repo.savePastedMaterial(text)
        }
    }

    fun loadPdfUri(uri: Uri) {
        _uiState.update { it.copy(pdfUri = uri, isExtractingPdf = true) }
        val range = _uiState.value.pdfState.pageRangeInput
        extractPdfWithRange(uri, range)
    }

    fun updatePdfPageRangeInput(range: String) {
        _uiState.update { it.copy(pdfState = it.pdfState.copy(pageRangeInput = range)) }
    }

    fun reExtractPdfPages() {
        val uri = _uiState.value.pdfUri ?: run {
            _toastEvents.tryEmit("Please upload a PDF file first.")
            return
        }
        _uiState.update { it.copy(isExtractingPdf = true) }
        extractPdfWithRange(uri, _uiState.value.pdfState.pageRangeInput)
    }

    fun clearPdf() {
        _uiState.update {
            it.copy(pdfUri = null, pdfState = PdfDocumentState(), isExtractingPdf = false)
        }
    }

    private fun extractPdfWithRange(uri: Uri, range: String) {
        viewModelScope.launch {
            pdfExtractor.inspectAndExtract(uri, range)
                .onSuccess { out ->
                    _uiState.update {
                        it.copy(
                            isExtractingPdf = false,
                            pdfState = PdfDocumentState(
                                fileName = out.fileName,
                                totalPages = out.totalPages,
                                pageRangeInput = range,
                                extractedText = out.extractedText,
                                selectedPagesSummary = "Pages ${out.selectedPages.joinToString(", ")} of ${out.totalPages}"
                            )
                        )
                    }
                    _toastEvents.tryEmit("Extracted ${out.selectedPages.size} page(s) from ${out.fileName}.")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isExtractingPdf = false) }
                    _toastEvents.tryEmit(e.message ?: "Failed to read PDF.")
                }
        }
    }

    fun appendPdfToPasteText() {
        val extracted = _uiState.value.pdfState.extractedText
        if (extracted.isBlank()) return
        val combined = listOf(_uiState.value.pastedText, extracted)
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        updatePastedText(combined)
        _toastEvents.tryEmit("Copied PDF text to Paste Text.")
    }

    fun addScannedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newItems = mutableListOf<ScannedImageItem>()
            uris.forEachIndexed { idx, uri ->
                repo.compressUriToBase64(uri, maxDimensionPx = 1280, jpegQuality = 82)
                    .onSuccess { b64 ->
                        newItems.add(
                            ScannedImageItem(
                                name = "Scan ${(_uiState.value.scannedImages.size + idx + 1)}",
                                base64Jpeg = b64
                            )
                        )
                    }
            }
            if (newItems.isNotEmpty()) {
                _uiState.update { it.copy(scannedImages = (it.scannedImages + newItems).take(8)) }
                _toastEvents.tryEmit("Added ${newItems.size} scan image(s).")
            }
        }
    }

    fun removeScannedImage(id: String) {
        _uiState.update { state ->
            state.copy(scannedImages = state.scannedImages.filterNot { it.id == id })
        }
    }

    fun clearScannedImages() {
        _uiState.update { it.copy(scannedImages = emptyList()) }
    }

    // --- Question Rules & Generation ---
    fun updateQuestionRules(transform: (QuestionRulesConfig) -> QuestionRulesConfig) {
        _uiState.update { it.copy(questionRules = transform(it.questionRules)) }
        persistCurrentState()
    }

    fun generatePaperWithAi() {
        val state = _uiState.value
        viewModelScope.launch {
            val apiKey = repo.getEffectiveApiKey()
            if (apiKey.isBlank()) {
                _uiState.update {
                    it.copy(
                        aiState = AiGenerationState.Error("Gemini API Key is not set. Open Settings to enter your API key."),
                        showSettingsDialog = true
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(aiState = AiGenerationState.Loading("Generating ${state.questionRules.subject} paper with ${state.selectedModel}..."))
            }
            val res = geminiService.generateFullPaper(
                apiKey = apiKey,
                model = state.selectedModel,
                rules = state.questionRules,
                layoutConfig = state.layoutConfig,
                profileId = state.activeProfileId,
                pastedText = state.pastedText,
                pdfText = state.pdfState.extractedText,
                scannedImages = state.scannedImages
            )
            res.onSuccess { generated ->
                _uiState.update {
                    it.copy(
                        currentPaper = generated,
                        aiState = AiGenerationState.Success("Exam paper generated! Switched to Preview."),
                        currentTab = MainTab.PREVIEW
                    )
                }
                persistCurrentState()
            }.onFailure { e ->
                _uiState.update {
                    it.copy(aiState = AiGenerationState.Error(e.message ?: "Generation failed."))
                }
            }
        }
    }

    fun regenerateSectionWithAi(sectionType: ExamSectionType) {
        val state = _uiState.value
        viewModelScope.launch {
            val apiKey = repo.getEffectiveApiKey()
            if (apiKey.isBlank()) {
                _uiState.update {
                    it.copy(
                        aiState = AiGenerationState.Error("Gemini API Key is required. Please enter it in Settings."),
                        showSettingsDialog = true
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(aiState = AiGenerationState.Loading("Regenerating ${sectionType.label}..."))
            }
            geminiService.regenerateSection(
                apiKey = apiKey,
                model = state.selectedModel,
                sectionType = sectionType,
                currentPaper = state.currentPaper,
                rules = state.questionRules,
                pastedText = state.pastedText,
                pdfText = state.pdfState.extractedText,
                scannedImages = state.scannedImages
            ).onSuccess { updatedPaper ->
                _uiState.update {
                    it.copy(
                        currentPaper = updatedPaper,
                        aiState = AiGenerationState.Success("${sectionType.label} updated.")
                    )
                }
                persistCurrentState()
                _toastEvents.tryEmit("${sectionType.label} regenerated.")
            }.onFailure { e ->
                _uiState.update {
                    it.copy(aiState = AiGenerationState.Error(e.message ?: "Section regeneration failed."))
                }
                _toastEvents.tryEmit(e.message ?: "Section regeneration failed.")
            }
        }
    }

    fun clearAiStatus() {
        _uiState.update { it.copy(aiState = AiGenerationState.Idle) }
    }

    // --- Page Layout Engine ---
    fun updateLayoutConfig(transform: (PageLayoutConfig) -> PageLayoutConfig) {
        _uiState.update { state ->
            val updated = transform(state.layoutConfig)
            state.copy(
                layoutConfig = updated,
                currentPaper = state.currentPaper.copy(layoutConfig = updated)
            )
        }
        persistCurrentState()
    }

    fun selectPreset(preset: PageSizePreset) = updateLayoutConfig {
        it.copy(
            preset = preset,
            customWidth = if (preset == PageSizePreset.CUSTOM) it.customWidth else preset.widthMm,
            customHeight = if (preset == PageSizePreset.CUSTOM) it.customHeight else preset.heightMm,
            customUnit = if (preset == PageSizePreset.CUSTOM) it.customUnit else DimensionUnit.MM
        )
    }

    fun toggleOrientation(orientation: PageOrientation) = updateLayoutConfig {
        it.copy(orientation = orientation)
    }

    fun selectMargins(margin: MarginPreset) = updateLayoutConfig {
        it.copy(marginPreset = margin)
    }

    // --- Interactive Paper Editor ---
    fun updatePaper(transform: (ExamPaper) -> ExamPaper) {
        _uiState.update { state ->
            state.copy(currentPaper = transform(state.currentPaper).copy(updatedAt = System.currentTimeMillis()))
        }
        persistCurrentState()
    }

    fun toggleAnswerKey() = updatePaper { it.copy(showAnswerKey = !it.showAnswerKey) }

    fun updateMcq(index: Int, updated: McqQuestion) = updatePaper { paper ->
        val list = paper.mcqs.toMutableList()
        if (index in list.indices) list[index] = updated
        paper.copy(mcqs = list)
    }

    fun addMcq() = updatePaper { paper ->
        paper.copy(
            mcqs = paper.mcqs + McqQuestion(
                prompt = "New multiple choice question?",
                options = listOf("Option A", "Option B", "Option C", "Option D"),
                correctIndex = 0,
                marks = 1
            )
        )
    }

    fun deleteMcq(index: Int) = updatePaper { paper ->
        val list = paper.mcqs.toMutableList()
        if (index in list.indices) list.removeAt(index)
        paper.copy(mcqs = list)
    }

    fun moveMcq(index: Int, delta: Int) = updatePaper { paper ->
        val target = index + delta
        val list = paper.mcqs.toMutableList()
        if (index in list.indices && target in list.indices) {
            val item = list.removeAt(index)
            list.add(target, item)
        }
        paper.copy(mcqs = list)
    }

    fun updateSubjective(isLong: Boolean, index: Int, updated: SubjectiveQuestion) = updatePaper { paper ->
        val source = if (isLong) paper.longQuestions else paper.shortQuestions
        val list = source.toMutableList()
        if (index in list.indices) list[index] = updated
        if (isLong) paper.copy(longQuestions = list) else paper.copy(shortQuestions = list)
    }

    fun addSubjective(isLong: Boolean) = updatePaper { paper ->
        val newQ = SubjectiveQuestion(
            prompt = if (isLong) "New long / essay question?" else "New short answer question?",
            marks = if (isLong) 10 else 2,
            sampleAnswer = ""
        )
        if (isLong) paper.copy(longQuestions = paper.longQuestions + newQ)
        else paper.copy(shortQuestions = paper.shortQuestions + newQ)
    }

    fun deleteSubjective(isLong: Boolean, index: Int) = updatePaper { paper ->
        val list = (if (isLong) paper.longQuestions else paper.shortQuestions).toMutableList()
        if (index in list.indices) list.removeAt(index)
        if (isLong) paper.copy(longQuestions = list) else paper.copy(shortQuestions = list)
    }

    fun moveSubjective(isLong: Boolean, index: Int, delta: Int) = updatePaper { paper ->
        val list = (if (isLong) paper.longQuestions else paper.shortQuestions).toMutableList()
        val target = index + delta
        if (index in list.indices && target in list.indices) {
            val item = list.removeAt(index)
            list.add(target, item)
        }
        if (isLong) paper.copy(longQuestions = list) else paper.copy(shortQuestions = list)
    }

    // --- Saved Papers Library ---
    fun saveCurrentPaperToLibrary() {
        _uiState.update { state ->
            val paperToSave = state.currentPaper.copy(
                profileId = state.activeProfileId,
                updatedAt = System.currentTimeMillis()
            )
            val existingIdx = state.savedPapers.indexOfFirst { it.id == paperToSave.id }
            val updatedList = state.savedPapers.toMutableList().apply {
                if (existingIdx >= 0) set(existingIdx, paperToSave) else add(0, paperToSave)
            }
            state.copy(savedPapers = updatedList, currentPaper = paperToSave)
        }
        persistCurrentState()
        _toastEvents.tryEmit("Paper saved to library.")
    }

    fun loadSavedPaper(paper: ExamPaper) {
        _uiState.update {
            it.copy(
                currentPaper = paper,
                layoutConfig = paper.layoutConfig,
                currentTab = MainTab.PREVIEW
            )
        }
        persistCurrentState()
    }

    fun duplicateSavedPaper(paper: ExamPaper) {
        val copy = paper.copy(
            id = UUID.randomUUID().toString(),
            examTitle = "${paper.examTitle} (Copy)",
            updatedAt = System.currentTimeMillis()
        )
        _uiState.update { it.copy(savedPapers = listOf(copy) + it.savedPapers) }
        persistCurrentState()
        _toastEvents.tryEmit("Paper duplicated.")
    }

    fun deleteSavedPaper(paperId: String) {
        _uiState.update { state ->
            state.copy(savedPapers = state.savedPapers.filterNot { it.id == paperId })
        }
        persistCurrentState()
        _toastEvents.tryEmit("Saved paper removed.")
    }

    // --- PDF Export ---
    fun exportPdfToUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingPdf = true) }
            val state = _uiState.value
            PaperPrintAndPdfExporter.exportPdfToUri(
                context = getApplication(),
                uri = uri,
                paper = state.currentPaper,
                profile = state.activeProfile
            ).onSuccess {
                _toastEvents.tryEmit("PDF exported cleanly (${state.layoutConfig.preset.displayName}).")
            }.onFailure { e ->
                _toastEvents.tryEmit(e.message ?: "Failed to export PDF.")
            }
            _uiState.update { it.copy(isExportingPdf = false) }
        }
    }

    fun sharePdf() {
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingPdf = true) }
            val state = _uiState.value
            val ctx = getApplication<Application>()
            PaperPrintAndPdfExporter.createShareablePdfUri(ctx, state.currentPaper, state.activeProfile)
                .onSuccess { uri ->
                    PaperPrintAndPdfExporter.launchPdfShare(ctx, uri, state.currentPaper.examTitle)
                }
                .onFailure { e ->
                    _toastEvents.tryEmit(e.message ?: "Failed to create shareable PDF.")
                }
            _uiState.update { it.copy(isExportingPdf = false) }
        }
    }
}
