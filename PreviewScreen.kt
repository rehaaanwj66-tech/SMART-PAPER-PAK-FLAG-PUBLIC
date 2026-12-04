package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.export.PaperPrintAndPdfExporter
import com.example.model.AiGenerationState
import com.example.model.DimensionUnit
import com.example.model.ExamLanguage
import com.example.model.ExamPaper
import com.example.model.ExamSectionType
import com.example.model.MarginPreset
import com.example.model.McqQuestion
import com.example.model.PageLayoutConfig
import com.example.model.PageOrientation
import com.example.model.PageSizePreset
import com.example.model.SubjectiveQuestion
import com.example.ui.components.Base64Image
import com.example.ui.components.EditMcqDialog
import com.example.ui.components.EditPaperHeaderDialog
import com.example.ui.components.EditSectionMetaDialog
import com.example.ui.components.EditSubjectiveDialog
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.InkNavy
import com.example.ui.theme.LibreBaskervilleFamily
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NibAmber
import com.example.ui.theme.NotoNastaliqUrduFamily
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.PureSheetWhite
import com.example.viewmodel.PaperStudioUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreviewScreen(
    state: PaperStudioUiState,
    onSelectPreset: (PageSizePreset) -> Unit,
    onToggleOrientation: (PageOrientation) -> Unit,
    onSelectMargins: (MarginPreset) -> Unit,
    onUpdateLayout: ((PageLayoutConfig) -> PageLayoutConfig) -> Unit,
    onUpdatePaper: ((ExamPaper) -> ExamPaper) -> Unit,
    onToggleAnswerKey: () -> Unit,
    onUpdateMcq: (Int, McqQuestion) -> Unit,
    onAddMcq: () -> Unit,
    onDeleteMcq: (Int) -> Unit,
    onMoveMcq: (Int, Int) -> Unit,
    onUpdateSubjective: (Boolean, Int, SubjectiveQuestion) -> Unit,
    onAddSubjective: (Boolean) -> Unit,
    onDeleteSubjective: (Boolean, Int) -> Unit,
    onMoveSubjective: (Boolean, Int, Int) -> Unit,
    onRegenerateSection: (ExamSectionType) -> Unit,
    onSaveToLibrary: () -> Unit,
    onExportPdfUri: (Uri) -> Unit,
    onSharePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val paper = state.currentPaper
    val profile = state.activeProfile
    val layout = state.layoutConfig

    var showLayoutPanel by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(true) }
    var showHeaderDialog by remember { mutableStateOf(false) }
    var editingSectionMeta by remember { mutableStateOf<ExamSectionType?>(null) }
    var editingMcqPair by remember { mutableStateOf<Pair<Int, McqQuestion>?>(null) }
    var editingSubjectiveTriple by remember { mutableStateOf<Triple<Boolean, Int, SubjectiveQuestion>?>(null) }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri?.let(onExportPdfUri)
    }

    val isRegenerating = state.aiState is AiGenerationState.Loading

    Column(modifier = modifier.fillMaxSize()) {
        // Top Toolbar Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = showLayoutPanel,
                        onClick = { showLayoutPanel = !showLayoutPanel },
                        label = { Text("Page Layout") },
                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("toggle_layout_panel")
                    )
                    FilterChip(
                        selected = editMode,
                        onClick = { editMode = !editMode },
                        label = { Text(if (editMode) "Editing On" else "Clean Sheet") },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("toggle_edit_mode")
                    )
                    FilterChip(
                        selected = paper.showAnswerKey,
                        onClick = onToggleAnswerKey,
                        label = { Text("Answer Key") },
                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("toggle_answer_key")
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveToLibrary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_paper_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val act = context as? Activity
                            if (act != null) {
                                PaperPrintAndPdfExporter.printPaperViaPrintManager(act, paper, profile)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_paper_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Print", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val cleanTitle = "${paper.subject}_${paper.examTitle}".replace(Regex("[^A-Za-z0-9_-]+"), "_")
                            pdfExportLauncher.launch("${cleanTitle.ifBlank { "ExamPaper" }}.pdf")
                        },
                        enabled = !state.isExportingPdf,
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("download_pdf_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                    IconButton(
                        onClick = onSharePdf,
                        enabled = !state.isExportingPdf,
                        modifier = Modifier.testTag("share_pdf_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share PDF")
                    }
                }
            }
        }

        // Expandable Page Layout Engine
        AnimatedVisibility(visible = showLayoutPanel) {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Page Size: ${layout.effectiveWidthMm().roundToInt()} × ${layout.effectiveHeightMm().roundToInt()} mm (${layout.orientation.label})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageSizePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = layout.preset == preset,
                                onClick = { onSelectPreset(preset) },
                                label = { Text(preset.displayName) }
                            )
                        }
                    }

                    if (layout.preset == PageSizePreset.CUSTOM) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = layout.customWidth.toString(),
                                onValueChange = { raw ->
                                    raw.toFloatOrNull()?.let { v -> onUpdateLayout { it.copy(customWidth = v) } }
                                },
                                label = { Text("Width") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = layout.customHeight.toString(),
                                onValueChange = { raw ->
                                    raw.toFloatOrNull()?.let { v -> onUpdateLayout { it.copy(customHeight = v) } }
                                },
                                label = { Text("Height") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            DimensionUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = layout.customUnit == unit,
                                    onClick = { onUpdateLayout { it.copy(customUnit = unit) } },
                                    label = { Text(unit.label) }
                                )
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageOrientation.entries.forEach { orient ->
                            FilterChip(
                                selected = layout.orientation == orient,
                                onClick = { onToggleOrientation(orient) },
                                label = { Text(orient.label) }
                            )
                        }
                        MarginPreset.entries.forEach { margin ->
                            FilterChip(
                                selected = layout.marginPreset == margin,
                                onClick = { onSelectMargins(margin) },
                                label = { Text("${margin.label} Margin") }
                            )
                        }
                        FilterChip(
                            selected = layout.mcqColumns == 1,
                            onClick = { onUpdateLayout { it.copy(mcqColumns = 1) } },
                            label = { Text("1-Col MCQs") }
                        )
                        FilterChip(
                            selected = layout.mcqColumns == 2,
                            onClick = { onUpdateLayout { it.copy(mcqColumns = 2) } },
                            label = { Text("2-Col MCQs") }
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Font Size: ${layout.fontSizeSp.roundToInt()}pt", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(12.dp))
                        Slider(
                            value = layout.fontSizeSp,
                            onValueChange = { s -> onUpdateLayout { it.copy(fontSizeSp = s) } },
                            valueRange = 9f..15.5f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (isRegenerating) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    (state.aiState as AiGenerationState.Loading).statusMessage,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Formal Paper Sheet Canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val isRtl = paper.language == ExamLanguage.URDU
            val paperBodyFont = if (isRtl) NotoNastaliqUrduFamily else PlusJakartaSansFamily
            val baseFontSize = layout.fontSizeSp.sp
            val sheetMaxWidth = if (layout.orientation == PageOrientation.LANDSCAPE) 860.dp else 660.dp
            val sheetPadding = when (layout.marginPreset) {
                MarginPreset.NARROW -> 12.dp
                MarginPreset.NORMAL -> 18.dp
                MarginPreset.WIDE -> 26.dp
            }

            CompositionLocalProvider(LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Surface(
                    color = PureSheetWhite,
                    contentColor = CharcoalInk,
                    shadowElevation = 4.dp,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .widthIn(max = sheetMaxWidth)
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFD5CFC4), RoundedCornerShape(4.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(sheetPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Page Spec Pill
                        Text(
                            text = "${layout.preset.displayName} (${layout.effectiveWidthMm().roundToInt()}×${layout.effectiveHeightMm().roundToInt()}mm) • ${layout.orientation.label} • ${layout.marginPreset.label} Margin",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Header (Tap to edit in Edit Mode)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = editMode) { showHeaderDialog = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!profile.logoBase64.isNullOrBlank()) {
                                Base64Image(
                                    base64 = profile.logoBase64,
                                    contentDescription = "School Logo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(56.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = profile.schoolName.ifBlank { "School Name" },
                                    fontFamily = LibreBaskervilleFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (layout.fontSizeSp + 5f).sp,
                                    color = InkNavy,
                                    textAlign = TextAlign.Center
                                )
                                val sub = listOfNotNull(
                                    profile.campusAddress.takeIf { it.isNotBlank() },
                                    profile.principalOrTeacher.takeIf { it.isNotBlank() }?.let { "Prepared by: $it" }
                                ).joinToString(" • ")
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        fontSize = (layout.fontSizeSp - 2f).sp,
                                        color = MutedSlate,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Text(
                                    text = paper.examTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (layout.fontSizeSp + 2f).sp,
                                    color = NibAmber,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (editMode) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit header",
                                    tint = MutedSlate,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        HorizontalDivider(thickness = 2.dp, color = InkNavy)

                        // Exam Metadata Strip
                        Surface(
                            color = Color(0xFFF1EDE4),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFFC9C2B6))
                                .clickable(enabled = editMode) { showHeaderDialog = true }
                        ) {
                            Text(
                                text = "Class: ${paper.classGrade}  |  Subject: ${paper.subject}  |  Time: ${paper.timeAllowed}  |  Total Marks: ${paper.totalMarks}",
                                fontFamily = paperBodyFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (layout.fontSizeSp - 0.5f).sp,
                                color = CharcoalInk,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(8.dp)
                            )
                        }

                        // Student Info Strip
                        Surface(
                            color = PureSheetWhite,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFFC9C2B6))
                        ) {
                            Text(
                                text = if (isRtl) {
                                    "نام: __________________  رول نمبر: ________  سیکشن: _____  تاریخ: ${paper.date}"
                                } else {
                                    "Name: _____________________  Roll No: ________  Section: _____  Date: ${paper.date}"
                                },
                                fontFamily = paperBodyFont,
                                fontSize = (layout.fontSizeSp - 1f).sp,
                                color = CharcoalInk,
                                modifier = Modifier.padding(8.dp)
                            )
                        }

                        if (paper.generalInstructions.isNotBlank()) {
                            Text(
                                text = "Instructions: ${paper.generalInstructions}",
                                fontFamily = paperBodyFont,
                                fontSize = (layout.fontSizeSp - 1f).sp,
                                fontStyle = FontStyle.Italic,
                                color = MutedSlate
                            )
                        }

                        // Section A: MCQs
                        SectionBlockHeader(
                            heading = paper.mcqHeading,
                            instruction = paper.mcqInstruction,
                            marksLabel = "Marks: ${paper.mcqs.sumOf { it.marks }}",
                            fontFamily = paperBodyFont,
                            fontSizeSp = layout.fontSizeSp,
                            editMode = editMode,
                            onEditMeta = { editingSectionMeta = ExamSectionType.MCQ },
                            onAddQuestion = onAddMcq,
                            onRegenerate = { onRegenerateSection(ExamSectionType.MCQ) }
                        )

                        if (layout.mcqColumns == 2) {
                            val pairs = paper.mcqs.chunked(2)
                            pairs.forEachIndexed { pairIdx, pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEachIndexed { subIdx, q ->
                                        val globalIdx = pairIdx * 2 + subIdx
                                        McqPaperItem(
                                            index = globalIdx,
                                            total = paper.mcqs.size,
                                            question = q,
                                            fontFamily = paperBodyFont,
                                            fontSize = baseFontSize,
                                            editMode = editMode,
                                            onEdit = { editingMcqPair = globalIdx to q },
                                            onMoveUp = { onMoveMcq(globalIdx, -1) },
                                            onMoveDown = { onMoveMcq(globalIdx, 1) },
                                            onDelete = { onDeleteMcq(globalIdx) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            paper.mcqs.forEachIndexed { idx, q ->
                                McqPaperItem(
                                    index = idx,
                                    total = paper.mcqs.size,
                                    question = q,
                                    fontFamily = paperBodyFont,
                                    fontSize = baseFontSize,
                                    editMode = editMode,
                                    onEdit = { editingMcqPair = idx to q },
                                    onMoveUp = { onMoveMcq(idx, -1) },
                                    onMoveDown = { onMoveMcq(idx, 1) },
                                    onDelete = { onDeleteMcq(idx) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Section B: Short Questions
                        val shortMarks = paper.shortQuestions
                            .take(paper.shortAttemptCount.coerceIn(0, paper.shortQuestions.size))
                            .sumOf { it.marks }
                        SectionBlockHeader(
                            heading = paper.shortHeading,
                            instruction = paper.shortInstruction,
                            marksLabel = "Marks: $shortMarks",
                            fontFamily = paperBodyFont,
                            fontSizeSp = layout.fontSizeSp,
                            editMode = editMode,
                            onEditMeta = { editingSectionMeta = ExamSectionType.SHORT },
                            onAddQuestion = { onAddSubjective(false) },
                            onRegenerate = { onRegenerateSection(ExamSectionType.SHORT) }
                        )
                        paper.shortQuestions.forEachIndexed { idx, q ->
                            SubjectivePaperItem(
                                index = idx,
                                total = paper.shortQuestions.size,
                                question = q,
                                fontFamily = paperBodyFont,
                                fontSize = baseFontSize,
                                editMode = editMode,
                                onEdit = { editingSubjectiveTriple = Triple(false, idx, q) },
                                onMoveUp = { onMoveSubjective(false, idx, -1) },
                                onMoveDown = { onMoveSubjective(false, idx, 1) },
                                onDelete = { onDeleteSubjective(false, idx) }
                            )
                        }

                        // Section C: Long Questions
                        val longMarks = paper.longQuestions
                            .take(paper.longAttemptCount.coerceIn(0, paper.longQuestions.size))
                            .sumOf { it.marks }
                        SectionBlockHeader(
                            heading = paper.longHeading,
                            instruction = paper.longInstruction,
                            marksLabel = "Marks: $longMarks",
                            fontFamily = paperBodyFont,
                            fontSizeSp = layout.fontSizeSp,
                            editMode = editMode,
                            onEditMeta = { editingSectionMeta = ExamSectionType.LONG },
                            onAddQuestion = { onAddSubjective(true) },
                            onRegenerate = { onRegenerateSection(ExamSectionType.LONG) }
                        )
                        paper.longQuestions.forEachIndexed { idx, q ->
                            SubjectivePaperItem(
                                index = idx,
                                total = paper.longQuestions.size,
                                question = q,
                                fontFamily = paperBodyFont,
                                fontSize = baseFontSize,
                                editMode = editMode,
                                onEdit = { editingSubjectiveTriple = Triple(true, idx, q) },
                                onMoveUp = { onMoveSubjective(true, idx, -1) },
                                onMoveDown = { onMoveSubjective(true, idx, 1) },
                                onDelete = { onDeleteSubjective(true, idx) }
                            )
                        }

                        // Separate Answer Key Preview
                        if (paper.showAnswerKey) {
                            HorizontalDivider(thickness = 2.dp, color = InkNavy)
                            Text(
                                text = "ANSWER KEY",
                                fontFamily = LibreBaskervilleFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = (layout.fontSizeSp + 2f).sp,
                                color = InkNavy,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (paper.mcqs.isNotEmpty()) {
                                val keyLine = paper.mcqs.mapIndexed { i, q ->
                                    "${i + 1}. ${'A' + q.correctIndex.coerceIn(0, 3)}"
                                }.joinToString("   |   ")
                                Text("MCQs: $keyLine", fontFamily = paperBodyFont, fontSize = baseFontSize)
                            }
                            paper.shortQuestions.forEachIndexed { i, q ->
                                if (q.sampleAnswer.isNotBlank()) {
                                    Text(
                                        "Short Q${i + 1}: ${q.sampleAnswer}",
                                        fontFamily = paperBodyFont,
                                        fontSize = (layout.fontSizeSp - 0.5f).sp,
                                        color = MutedSlate
                                    )
                                }
                            }
                            paper.longQuestions.forEachIndexed { i, q ->
                                if (q.sampleAnswer.isNotBlank()) {
                                    Text(
                                        "Long Q${i + 1}: ${q.sampleAnswer}",
                                        fontFamily = paperBodyFont,
                                        fontSize = (layout.fontSizeSp - 0.5f).sp,
                                        color = MutedSlate
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHeaderDialog) {
        EditPaperHeaderDialog(
            paper = paper,
            onDismiss = { showHeaderDialog = false },
            onSave = { updated ->
                onUpdatePaper { updated }
                showHeaderDialog = false
            }
        )
    }

    editingSectionMeta?.let { sec ->
        val (h, inst, att) = when (sec) {
            ExamSectionType.MCQ -> Triple(paper.mcqHeading, paper.mcqInstruction, null)
            ExamSectionType.SHORT -> Triple(paper.shortHeading, paper.shortInstruction, paper.shortAttemptCount)
            ExamSectionType.LONG -> Triple(paper.longHeading, paper.longInstruction, paper.longAttemptCount)
        }
        EditSectionMetaDialog(
            heading = h,
            instruction = inst,
            attemptCount = att,
            onDismiss = { editingSectionMeta = null },
            onSave = { newH, newInst, newAtt ->
                onUpdatePaper { p ->
                    when (sec) {
                        ExamSectionType.MCQ -> p.copy(mcqHeading = newH, mcqInstruction = newInst)
                        ExamSectionType.SHORT -> p.copy(
                            shortHeading = newH,
                            shortInstruction = newInst,
                            shortAttemptCount = newAtt ?: p.shortAttemptCount
                        )
                        ExamSectionType.LONG -> p.copy(
                            longHeading = newH,
                            longInstruction = newInst,
                            longAttemptCount = newAtt ?: p.longAttemptCount
                        )
                    }
                }
                editingSectionMeta = null
            }
        )
    }

    editingMcqPair?.let { (idx, q) ->
        EditMcqDialog(
            mcq = q,
            onDismiss = { editingMcqPair = null },
            onSave = { updated ->
                onUpdateMcq(idx, updated)
                editingMcqPair = null
            }
        )
    }

    editingSubjectiveTriple?.let { (isLong, idx, q) ->
        EditSubjectiveDialog(
            question = q,
            isLong = isLong,
            onDismiss = { editingSubjectiveTriple = null },
            onSave = { updated ->
                onUpdateSubjective(isLong, idx, updated)
                editingSubjectiveTriple = null
            }
        )
    }
}

@Composable
private fun SectionBlockHeader(
    heading: String,
    instruction: String,
    marksLabel: String,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontSizeSp: Float,
    editMode: Boolean,
    onEditMeta: () -> Unit,
    onAddQuestion: () -> Unit,
    onRegenerate: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            color = Color(0xFFF1EDE4),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, Color(0xFFD5CFC4))
                .clickable(enabled = editMode) { onEditMeta() }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = heading,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (fontSizeSp + 0.5f).sp,
                    color = InkNavy,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = marksLabel,
                    fontWeight = FontWeight.Bold,
                    fontSize = (fontSizeSp - 1f).sp,
                    color = InkNavy
                )
            }
        }
        if (instruction.isNotBlank()) {
            Text(
                text = instruction,
                fontFamily = fontFamily,
                fontStyle = FontStyle.Italic,
                fontSize = (fontSizeSp - 1f).sp,
                color = MutedSlate
            )
        }
        if (editMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAddQuestion) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Question", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onRegenerate) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Regenerate AI", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun McqPaperItem(
    index: Int,
    total: Int,
    question: McqQuestion,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontSize: androidx.compose.ui.unit.TextUnit,
    editMode: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val letters = listOf("A", "B", "C", "D")
    Column(
        modifier = modifier
            .border(if (editMode) 0.5.dp else 0.dp, if (editMode) Color(0xFFE0DAD0) else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(enabled = editMode) { onEdit() }
            .padding(if (editMode) 6.dp else 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = "${index + 1}. ${question.prompt} [${question.marks}]",
            fontFamily = fontFamily,
            fontSize = fontSize,
            color = CharcoalInk
        )
        Text(
            text = question.options.mapIndexed { idx, opt -> "(${letters.getOrElse(idx) { "?" }}) $opt" }.joinToString("   "),
            fontFamily = fontFamily,
            fontSize = (fontSize.value - 0.8f).sp,
            color = MutedSlate
        )
        if (editMode) {
            QuestionActionMiniBar(
                canMoveUp = index > 0,
                canMoveDown = index < total - 1,
                onEdit = onEdit,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun SubjectivePaperItem(
    index: Int,
    total: Int,
    question: SubjectiveQuestion,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontSize: androidx.compose.ui.unit.TextUnit,
    editMode: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(if (editMode) 0.5.dp else 0.dp, if (editMode) Color(0xFFE0DAD0) else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(enabled = editMode) { onEdit() }
            .padding(if (editMode) 6.dp else 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Q${index + 1}. ${question.prompt}",
                fontFamily = fontFamily,
                fontSize = fontSize,
                color = CharcoalInk,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "[${question.marks}]",
                fontWeight = FontWeight.SemiBold,
                fontSize = (fontSize.value - 1f).sp,
                color = MutedSlate
            )
        }
        if (editMode) {
            QuestionActionMiniBar(
                canMoveUp = index > 0,
                canMoveDown = index < total - 1,
                onEdit = onEdit,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun QuestionActionMiniBar(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Edit, contentDescription = "Edit question", modifier = Modifier.size(15.dp), tint = InkNavy)
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(15.dp))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(15.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Delete question", modifier = Modifier.size(15.dp), tint = Color(0xFFB3261E))
        }
    }
}
