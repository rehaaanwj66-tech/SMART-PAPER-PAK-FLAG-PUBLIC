package com.example.model

import java.util.UUID

enum class MainTab(val label: String) {
    SETUP("Setup"),
    MATERIAL("Material"),
    GENERATE("Generate"),
    PREVIEW("Preview"),
    SAVED("Saved")
}

enum class MaterialTab(val label: String) {
    PASTE("Paste Text"),
    PDF("Book PDF"),
    IMAGE("Image / Scan")
}

enum class ExamLanguage(val displayName: String, val isRtl: Boolean) {
    ENGLISH("English", false),
    URDU("Urdu", true),
    BILINGUAL("Bilingual", false)
}

enum class PageSizePreset(
    val displayName: String,
    val widthMm: Float,
    val heightMm: Float,
    val summary: String
) {
    A4("A4", 210f, 297f, "210 × 297 mm"),
    LEGAL("Legal", 216f, 356f, "216 × 356 mm"),
    LETTER("Letter", 216f, 279f, "216 × 279 mm"),
    A5("A5 / Half", 148f, 210f, "148 × 210 mm"),
    CUSTOM("Custom", 210f, 297f, "Custom mm/in")
}

enum class DimensionUnit(val label: String) {
    MM("mm"),
    IN("in")
}

enum class PageOrientation(val label: String) {
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class MarginPreset(val label: String, val marginMm: Float) {
    NARROW("Narrow", 10f),
    NORMAL("Normal", 18f),
    WIDE("Wide", 25f)
}

enum class ExamSectionType(val label: String) {
    MCQ("Multiple Choice Questions"),
    SHORT("Short Answer Questions"),
    LONG("Long / Essay Questions")
}

data class SchoolProfile(
    val id: String = UUID.randomUUID().toString(),
    val schoolName: String = "Al-Fajar Model Academy",
    val campusAddress: String = "Main Campus, Academic Avenue",
    val principalOrTeacher: String = "Prof. Tariq Mahmood",
    val logoBase64: String? = null
)

data class PageLayoutConfig(
    val preset: PageSizePreset = PageSizePreset.A4,
    val customWidth: Float = 210f,
    val customHeight: Float = 297f,
    val customUnit: DimensionUnit = DimensionUnit.MM,
    val orientation: PageOrientation = PageOrientation.PORTRAIT,
    val marginPreset: MarginPreset = MarginPreset.NORMAL,
    val fontSizeSp: Float = 11.5f,
    val mcqColumns: Int = 2
) {
    fun baseWidthMm(): Float = when (preset) {
        PageSizePreset.CUSTOM -> {
            val raw = customWidth.coerceIn(if (customUnit == DimensionUnit.IN) 3f else 80f, if (customUnit == DimensionUnit.IN) 20f else 500f)
            if (customUnit == DimensionUnit.IN) raw * 25.4f else raw
        }
        else -> preset.widthMm
    }

    fun baseHeightMm(): Float = when (preset) {
        PageSizePreset.CUSTOM -> {
            val raw = customHeight.coerceIn(if (customUnit == DimensionUnit.IN) 4f else 100f, if (customUnit == DimensionUnit.IN) 25f else 650f)
            if (customUnit == DimensionUnit.IN) raw * 25.4f else raw
        }
        else -> preset.heightMm
    }

    fun effectiveWidthMm(): Float =
        if (orientation == PageOrientation.PORTRAIT) baseWidthMm() else baseHeightMm()

    fun effectiveHeightMm(): Float =
        if (orientation == PageOrientation.PORTRAIT) baseHeightMm() else baseWidthMm()
}

data class QuestionRulesConfig(
    val classGrade: String = "Grade 9",
    val subject: String = "General Science",
    val examTitle: String = "Mid-Term Examination",
    val date: String = "2026-12-10",
    val timeAllowed: String = "2 Hours",
    val totalMarks: Int = 50,
    val language: ExamLanguage = ExamLanguage.ENGLISH,
    val mcqCount: Int = 10,
    val mcqMarksEach: Int = 1,
    val shortCount: Int = 8,
    val shortMarksEach: Int = 2,
    val shortAttemptCount: Int = 5,
    val longCount: Int = 4,
    val longMarksEach: Int = 10,
    val longAttemptCount: Int = 3,
    val customInstructions: String = "Focus on conceptual understanding and clear exam-ready wording."
) {
    fun calculatedMarks(): Int {
        val mcqTotal = mcqCount * mcqMarksEach
        val shortEffective = shortAttemptCount.coerceAtMost(shortCount).coerceAtLeast(0)
        val shortTotal = shortEffective * shortMarksEach
        val longEffective = longAttemptCount.coerceAtMost(longCount).coerceAtLeast(0)
        val longTotal = longEffective * longMarksEach
        return mcqTotal + shortTotal + longTotal
    }
}

data class McqQuestion(
    val id: String = UUID.randomUUID().toString(),
    val prompt: String = "",
    val options: List<String> = listOf("", "", "", ""),
    val correctIndex: Int = 0,
    val marks: Int = 1
)

data class SubjectiveQuestion(
    val id: String = UUID.randomUUID().toString(),
    val prompt: String = "",
    val marks: Int = 2,
    val sampleAnswer: String = ""
)

data class ExamPaper(
    val id: String = UUID.randomUUID().toString(),
    val profileId: String = "",
    val examTitle: String = "Mid-Term Examination",
    val classGrade: String = "Grade 9",
    val subject: String = "General Science",
    val date: String = "2026-12-10",
    val timeAllowed: String = "2 Hours",
    val totalMarks: Int = 50,
    val language: ExamLanguage = ExamLanguage.ENGLISH,
    val generalInstructions: String = "All questions in Section A are compulsory. Neat diagrams carry credit.",
    val mcqHeading: String = "Section A — Objective (Multiple Choice Questions)",
    val mcqInstruction: String = "Circle or tick the most appropriate option.",
    val mcqs: List<McqQuestion> = emptyList(),
    val shortHeading: String = "Section B — Short Answer Questions",
    val shortInstruction: String = "Attempt any 5 questions from the following.",
    val shortAttemptCount: Int = 5,
    val shortQuestions: List<SubjectiveQuestion> = emptyList(),
    val longHeading: String = "Section C — Long / Essay Questions",
    val longInstruction: String = "Attempt any 3 questions in detail.",
    val longAttemptCount: Int = 3,
    val longQuestions: List<SubjectiveQuestion> = emptyList(),
    val showAnswerKey: Boolean = false,
    val layoutConfig: PageLayoutConfig = PageLayoutConfig(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun computeDynamicTotalMarks(): Int {
        val mcqSum = mcqs.sumOf { it.marks }
        val shortTake = shortAttemptCount.coerceIn(0, shortQuestions.size)
        val shortSum = shortQuestions.take(shortTake).sumOf { it.marks }
        val longTake = longAttemptCount.coerceIn(0, longQuestions.size)
        val longSum = longQuestions.take(longTake).sumOf { it.marks }
        return mcqSum + shortSum + longSum
    }
}

data class ScannedImageItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val base64Jpeg: String,
    val mimeType: String = "image/jpeg"
)

data class PdfDocumentState(
    val fileName: String = "",
    val totalPages: Int = 0,
    val pageRangeInput: String = "1-3",
    val extractedText: String = "",
    val selectedPagesSummary: String = ""
)

data class StudioBackup(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val activeProfileId: String = "",
    val profiles: List<SchoolProfile> = emptyList(),
    val savedPapers: List<ExamPaper> = emptyList(),
    val currentDraftPaper: ExamPaper? = null,
    val questionRules: QuestionRulesConfig = QuestionRulesConfig(),
    val layoutConfig: PageLayoutConfig = PageLayoutConfig()
)

sealed interface AiGenerationState {
    data object Idle : AiGenerationState
    data class Loading(val statusMessage: String) : AiGenerationState
    data class Success(val message: String) : AiGenerationState
    data class Error(val message: String) : AiGenerationState
}
