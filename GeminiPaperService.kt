package com.example.service

import com.example.model.ExamLanguage
import com.example.model.ExamPaper
import com.example.model.ExamSectionType
import com.example.model.McqQuestion
import com.example.model.PageLayoutConfig
import com.example.model.QuestionRulesConfig
import com.example.model.ScannedImageItem
import com.example.model.SubjectiveQuestion
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class GeminiPaperService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun generateFullPaper(
        apiKey: String,
        model: String,
        rules: QuestionRulesConfig,
        layoutConfig: PageLayoutConfig,
        profileId: String,
        pastedText: String,
        pdfText: String,
        scannedImages: List<ScannedImageItem>
    ): Result<ExamPaper> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) {
                error("Missing Gemini API Key. Tap the Settings gear icon in the top bar to save your Gemini API Key.")
            }
            val prompt = buildFullPaperPrompt(rules, pastedText, pdfText, scannedImages.size)
            val schema = buildFullPaperSchema()
            val rawJson = executeGeminiRequest(
                apiKey = apiKey,
                model = model,
                prompt = prompt,
                images = scannedImages,
                responseSchema = schema
            )
            parseFullPaperJson(rawJson, rules, layoutConfig, profileId)
        }
    }

    suspend fun regenerateSection(
        apiKey: String,
        model: String,
        sectionType: ExamSectionType,
        currentPaper: ExamPaper,
        rules: QuestionRulesConfig,
        pastedText: String,
        pdfText: String,
        scannedImages: List<ScannedImageItem>
    ): Result<ExamPaper> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) {
                error("Missing Gemini API Key. Tap the Settings gear icon in the top bar to save your Gemini API Key.")
            }
            val prompt = buildSectionPrompt(sectionType, currentPaper, rules, pastedText, pdfText, scannedImages.size)
            val schema = buildSectionSchema(sectionType)
            val rawJson = executeGeminiRequest(
                apiKey = apiKey,
                model = model,
                prompt = prompt,
                images = scannedImages,
                responseSchema = schema
            )
            applyRegeneratedSection(rawJson, sectionType, currentPaper)
        }
    }

    private fun executeGeminiRequest(
        apiKey: String,
        model: String,
        prompt: String,
        images: List<ScannedImageItem>,
        responseSchema: JSONObject
    ): String {
        val cleanModel = model.trim().ifEmpty { "gemini-2.5-flash" }.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            images.take(8).forEach { img ->
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject().apply {
                            put("mimeType", img.mimeType)
                            put("data", img.base64Jpeg)
                        }
                    )
                )
            }
        }

        val bodyJson = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.5)
                    put("maxOutputTokens", 8192)
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                }
            )
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw IOException("Network error contacting Gemini API: ${e.message ?: "Check internet connection."}", e)
        }

        response.use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val apiMsg = runCatching {
                    JSONObject(respBody).optJSONObject("error")?.optString("message")
                }.getOrNull()
                val detail = apiMsg?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}"
                error("Gemini API error (${resp.code}): $detail")
            }
            val root = JSONObject(respBody)
            val candidates = root.optJSONArray("candidates")
                ?: error("Gemini returned no candidates.")
            if (candidates.length() == 0) {
                error("Gemini returned an empty candidate list.")
            }
            val content = candidates.getJSONObject(0).optJSONObject("content")
                ?: error("Gemini response missing content.")
            val respParts = content.optJSONArray("parts") ?: error("Gemini response missing parts.")
            val textBuilder = StringBuilder()
            for (i in 0 until respParts.length()) {
                val t = respParts.getJSONObject(i).optString("text", "")
                if (t.isNotEmpty()) textBuilder.append(t)
            }
            val text = textBuilder.toString().trim()
            if (text.isEmpty()) error("Gemini returned an empty JSON text payload.")
            return text
        }
    }

    private fun languageGuidance(lang: ExamLanguage): String = when (lang) {
        ExamLanguage.ENGLISH -> "Write the entire exam paper, headings, instructions, questions, options, and answers in clear formal academic English."
        ExamLanguage.URDU -> "Write the entire exam paper, headings, instructions, questions, options, and answers in authentic academic Urdu script (اردو). Use proper Urdu terminology."
        ExamLanguage.BILINGUAL -> "Write every heading, instruction, question, and MCQ option bilingually with English followed by its Urdu translation (اردو) on the next line or separated by ' / '."
    }

    private fun combineMaterialSnippet(pastedText: String, pdfText: String, imageCount: Int): String {
        val sb = StringBuilder()
        if (pastedText.isNotBlank()) {
            sb.append("=== PASTED TEXT / NOTES ===\n")
            sb.append(pastedText.take(18_000)).append("\n\n")
        }
        if (pdfText.isNotBlank()) {
            sb.append("=== EXTRACTED BOOK PDF PAGES ===\n")
            sb.append(pdfText.take(18_000)).append("\n\n")
        }
        if (imageCount > 0) {
            sb.append("=== ATTACHED TEXTBOOK / NOTE IMAGES ===\n")
            sb.append("There are $imageCount attached image(s). Read all visible text, diagrams, formulas, or handwritten notes in the images carefully and incorporate them into the exam questions.\n\n")
        }
        if (sb.isEmpty()) {
            sb.append("No source text or images were uploaded. Generate curriculum-aligned questions appropriate for the requested Class/Grade and Subject.\n")
        }
        return sb.toString()
    }

    private fun buildFullPaperPrompt(
        rules: QuestionRulesConfig,
        pastedText: String,
        pdfText: String,
        imageCount: Int
    ): String = """
You are an expert academic examination paper setter. Generate a formal school exam paper strictly matching the requested rules and source material.

EXAM METADATA:
- Exam Title: ${rules.examTitle}
- Class / Grade: ${rules.classGrade}
- Subject: ${rules.subject}
- Total Marks: ${rules.totalMarks}
- Language Mode: ${rules.language.displayName}
${languageGuidance(rules.language)}

QUESTION COUNTS & MARKS RULES:
1. MCQs: Generate exactly ${rules.mcqCount} multiple-choice questions (${rules.mcqMarksEach} mark each). Each MCQ must have exactly 4 distinct options and a valid 0-based correctIndex (0..3).
2. Short Questions: Generate exactly ${rules.shortCount} short-answer questions (${rules.shortMarksEach} marks each), with rule "Attempt any ${rules.shortAttemptCount} out of ${rules.shortCount}".
3. Long Questions: Generate exactly ${rules.longCount} detailed/essay questions (${rules.longMarksEach} marks each), with rule "Attempt any ${rules.longAttemptCount} out of ${rules.longCount}".

CUSTOM TEACHER INSTRUCTIONS:
${rules.customInstructions.ifBlank { "None" }}

SOURCE MATERIAL:
${combineMaterialSnippet(pastedText, pdfText, imageCount)}

Return strict JSON matching the schema. Include concise sample answers for short and long questions for the Answer Key.
""".trimIndent()

    private fun buildSectionPrompt(
        sectionType: ExamSectionType,
        paper: ExamPaper,
        rules: QuestionRulesConfig,
        pastedText: String,
        pdfText: String,
        imageCount: Int
    ): String {
        val sectionDetail = when (sectionType) {
            ExamSectionType.MCQ -> "Regenerate ONLY the MCQs section: generate ${rules.mcqCount.coerceAtLeast(1)} fresh MCQs (${rules.mcqMarksEach} mark each) with 4 options and correctIndex (0..3)."
            ExamSectionType.SHORT -> "Regenerate ONLY the Short Questions section: generate ${rules.shortCount.coerceAtLeast(1)} fresh short questions (${rules.shortMarksEach} marks each), attempt rule ${rules.shortAttemptCount} out of ${rules.shortCount}."
            ExamSectionType.LONG -> "Regenerate ONLY the Long Questions section: generate ${rules.longCount.coerceAtLeast(1)} fresh long/essay questions (${rules.longMarksEach} marks each), attempt rule ${rules.longAttemptCount} out of ${rules.longCount}."
        }
        return """
You are an expert exam paper setter regenerating a single section of an existing paper.
- Class / Grade: ${paper.classGrade}
- Subject: ${paper.subject}
- Exam Title: ${paper.examTitle}
- Language: ${paper.language.displayName}. ${languageGuidance(paper.language)}
- Task: $sectionDetail
- Teacher Instructions: ${rules.customInstructions.ifBlank { "None" }}

SOURCE MATERIAL:
${combineMaterialSnippet(pastedText, pdfText, imageCount)}
""".trimIndent()
    }

    private fun buildFullPaperSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("generalInstructions", JSONObject().put("type", "STRING"))
                put("mcqHeading", JSONObject().put("type", "STRING"))
                put("mcqInstruction", JSONObject().put("type", "STRING"))
                put("mcqs", mcqArraySchema())
                put("shortHeading", JSONObject().put("type", "STRING"))
                put("shortInstruction", JSONObject().put("type", "STRING"))
                put("shortQuestions", subjectiveArraySchema())
                put("longHeading", JSONObject().put("type", "STRING"))
                put("longInstruction", JSONObject().put("type", "STRING"))
                put("longQuestions", subjectiveArraySchema())
            }
        )
        put(
            "required",
            JSONArray(
                listOf(
                    "generalInstructions",
                    "mcqHeading",
                    "mcqInstruction",
                    "mcqs",
                    "shortHeading",
                    "shortInstruction",
                    "shortQuestions",
                    "longHeading",
                    "longInstruction",
                    "longQuestions"
                )
            )
        )
    }

    private fun buildSectionSchema(sectionType: ExamSectionType): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        val props = JSONObject()
        val required = mutableListOf<String>()
        when (sectionType) {
            ExamSectionType.MCQ -> {
                props.put("mcqHeading", JSONObject().put("type", "STRING"))
                props.put("mcqInstruction", JSONObject().put("type", "STRING"))
                props.put("mcqs", mcqArraySchema())
                required.addAll(listOf("mcqHeading", "mcqInstruction", "mcqs"))
            }
            ExamSectionType.SHORT -> {
                props.put("shortHeading", JSONObject().put("type", "STRING"))
                props.put("shortInstruction", JSONObject().put("type", "STRING"))
                props.put("shortQuestions", subjectiveArraySchema())
                required.addAll(listOf("shortHeading", "shortInstruction", "shortQuestions"))
            }
            ExamSectionType.LONG -> {
                props.put("longHeading", JSONObject().put("type", "STRING"))
                props.put("longInstruction", JSONObject().put("type", "STRING"))
                props.put("longQuestions", subjectiveArraySchema())
                required.addAll(listOf("longHeading", "longInstruction", "longQuestions"))
            }
        }
        put("properties", props)
        put("required", JSONArray(required))
    }

    private fun mcqArraySchema(): JSONObject = JSONObject().apply {
        put("type", "ARRAY")
        put(
            "items",
            JSONObject().apply {
                put("type", "OBJECT")
                put(
                    "properties",
                    JSONObject().apply {
                        put("prompt", JSONObject().put("type", "STRING"))
                        put(
                            "options",
                            JSONObject().apply {
                                put("type", "ARRAY")
                                put("items", JSONObject().put("type", "STRING"))
                            }
                        )
                        put("correctIndex", JSONObject().put("type", "INTEGER"))
                        put("marks", JSONObject().put("type", "INTEGER"))
                    }
                )
                put("required", JSONArray(listOf("prompt", "options", "correctIndex", "marks")))
            }
        )
    }

    private fun subjectiveArraySchema(): JSONObject = JSONObject().apply {
        put("type", "ARRAY")
        put(
            "items",
            JSONObject().apply {
                put("type", "OBJECT")
                put(
                    "properties",
                    JSONObject().apply {
                        put("prompt", JSONObject().put("type", "STRING"))
                        put("marks", JSONObject().put("type", "INTEGER"))
                        put("sampleAnswer", JSONObject().put("type", "STRING"))
                    }
                )
                put("required", JSONArray(listOf("prompt", "marks", "sampleAnswer")))
            }
        )
    }

    private fun parseFullPaperJson(
        rawJson: String,
        rules: QuestionRulesConfig,
        layoutConfig: PageLayoutConfig,
        profileId: String
    ): ExamPaper {
        val clean = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(clean)

        val mcqs = parseMcqs(root.optJSONArray("mcqs"), rules.mcqMarksEach)
        val shorts = parseSubjectives(root.optJSONArray("shortQuestions"), rules.shortMarksEach)
        val longs = parseSubjectives(root.optJSONArray("longQuestions"), rules.longMarksEach)

        return ExamPaper(
            profileId = profileId,
            examTitle = rules.examTitle,
            classGrade = rules.classGrade,
            subject = rules.subject,
            date = rules.date,
            timeAllowed = rules.timeAllowed,
            totalMarks = rules.totalMarks,
            language = rules.language,
            generalInstructions = root.optString("generalInstructions").ifBlank {
                "Read all questions carefully. Attempt all sections according to instructions."
            },
            mcqHeading = root.optString("mcqHeading").ifBlank { "Section A — Multiple Choice Questions" },
            mcqInstruction = root.optString("mcqInstruction").ifBlank { "Choose the best option." },
            mcqs = mcqs,
            shortHeading = root.optString("shortHeading").ifBlank { "Section B — Short Answer Questions" },
            shortInstruction = root.optString("shortInstruction").ifBlank {
                "Attempt any ${rules.shortAttemptCount} out of ${shorts.size} questions."
            },
            shortAttemptCount = rules.shortAttemptCount.coerceIn(0, shorts.size),
            shortQuestions = shorts,
            longHeading = root.optString("longHeading").ifBlank { "Section C — Long / Essay Questions" },
            longInstruction = root.optString("longInstruction").ifBlank {
                "Attempt any ${rules.longAttemptCount} out of ${longs.size} questions."
            },
            longAttemptCount = rules.longAttemptCount.coerceIn(0, longs.size),
            longQuestions = longs,
            showAnswerKey = false,
            layoutConfig = layoutConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun applyRegeneratedSection(
        rawJson: String,
        sectionType: ExamSectionType,
        currentPaper: ExamPaper
    ): ExamPaper {
        val clean = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(clean)
        return when (sectionType) {
            ExamSectionType.MCQ -> {
                val defaultMarks = currentPaper.mcqs.firstOrNull()?.marks ?: 1
                val mcqs = parseMcqs(root.optJSONArray("mcqs"), defaultMarks)
                currentPaper.copy(
                    mcqHeading = root.optString("mcqHeading").ifBlank { currentPaper.mcqHeading },
                    mcqInstruction = root.optString("mcqInstruction").ifBlank { currentPaper.mcqInstruction },
                    mcqs = mcqs,
                    updatedAt = System.currentTimeMillis()
                )
            }
            ExamSectionType.SHORT -> {
                val defaultMarks = currentPaper.shortQuestions.firstOrNull()?.marks ?: 2
                val shorts = parseSubjectives(root.optJSONArray("shortQuestions"), defaultMarks)
                currentPaper.copy(
                    shortHeading = root.optString("shortHeading").ifBlank { currentPaper.shortHeading },
                    shortInstruction = root.optString("shortInstruction").ifBlank { currentPaper.shortInstruction },
                    shortQuestions = shorts,
                    updatedAt = System.currentTimeMillis()
                )
            }
            ExamSectionType.LONG -> {
                val defaultMarks = currentPaper.longQuestions.firstOrNull()?.marks ?: 10
                val longs = parseSubjectives(root.optJSONArray("longQuestions"), defaultMarks)
                currentPaper.copy(
                    longHeading = root.optString("longHeading").ifBlank { currentPaper.longHeading },
                    longInstruction = root.optString("longInstruction").ifBlank { currentPaper.longInstruction },
                    longQuestions = longs,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
    }

    private fun parseMcqs(arr: JSONArray?, defaultMarks: Int): List<McqQuestion> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val optsArr = o.optJSONArray("options") ?: JSONArray()
            val opts = (0 until optsArr.length()).map { j -> optsArr.optString(j) }
            val paddedOpts = if (opts.size >= 4) opts.take(4) else opts + List(4 - opts.size) { "Option ${('A' + it)}" }
            McqQuestion(
                prompt = o.optString("prompt"),
                options = paddedOpts,
                correctIndex = o.optInt("correctIndex", 0).coerceIn(0, 3),
                marks = o.optInt("marks", defaultMarks).coerceAtLeast(1)
            )
        }
    }

    private fun parseSubjectives(arr: JSONArray?, defaultMarks: Int): List<SubjectiveQuestion> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SubjectiveQuestion(
                prompt = o.optString("prompt"),
                marks = o.optInt("marks", defaultMarks).coerceAtLeast(1),
                sampleAnswer = o.optString("sampleAnswer", "")
            )
        }
    }
}
