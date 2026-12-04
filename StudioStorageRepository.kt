package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.DimensionUnit
import com.example.model.ExamLanguage
import com.example.model.ExamPaper
import com.example.model.MarginPreset
import com.example.model.McqQuestion
import com.example.model.PageLayoutConfig
import com.example.model.PageOrientation
import com.example.model.PageSizePreset
import com.example.model.QuestionRulesConfig
import com.example.model.SchoolProfile
import com.example.model.StudioBackup
import com.example.model.SubjectiveQuestion
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioPrefs: DataStore<Preferences> by preferencesDataStore(name = "smart_paper_prefs")

class StudioStorageRepository(private val context: Context) {

    companion object {
        private const val DATA_FILE_NAME = "smart_paper_studio_data.json"
        private val KEY_API_KEY = stringPreferencesKey("gemini_api_key")
        private val KEY_MODEL = stringPreferencesKey("gemini_model")
        private val KEY_PASTE_MATERIAL = stringPreferencesKey("paste_material_text")
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }

    private val dataFile: File get() = File(context.filesDir, DATA_FILE_NAME)

    val userApiKeyFlow: Flow<String> = context.studioPrefs.data.map { it[KEY_API_KEY].orEmpty() }

    val selectedModelFlow: Flow<String> = context.studioPrefs.data.map {
        it[KEY_MODEL]?.takeIf { m -> m.isNotBlank() } ?: DEFAULT_MODEL
    }

    val pastedMaterialFlow: Flow<String> = context.studioPrefs.data.map {
        it[KEY_PASTE_MATERIAL].orEmpty()
    }

    suspend fun getEffectiveApiKey(): String {
        val saved = context.studioPrefs.data.first()[KEY_API_KEY].orEmpty().trim()
        if (saved.isNotEmpty()) return saved
        val envKey = BuildConfig.GEMINI_API_KEY.trim()
        return if (envKey.isNotEmpty() && envKey != "MY_GEMINI_API_KEY") envKey else ""
    }

    fun hasEnvironmentFallbackKey(): Boolean {
        val envKey = BuildConfig.GEMINI_API_KEY.trim()
        return envKey.isNotEmpty() && envKey != "MY_GEMINI_API_KEY"
    }

    suspend fun saveApiSettings(apiKey: String, model: String) {
        context.studioPrefs.edit { prefs ->
            prefs[KEY_API_KEY] = apiKey.trim()
            prefs[KEY_MODEL] = model.trim().ifEmpty { DEFAULT_MODEL }
        }
    }

    suspend fun savePastedMaterial(text: String) {
        context.studioPrefs.edit { prefs ->
            prefs[KEY_PASTE_MATERIAL] = text
        }
    }

    suspend fun loadStudioBackup(): StudioBackup = withContext(Dispatchers.IO) {
        if (!dataFile.exists()) {
            val defaultProfile = SchoolProfile()
            return@withContext StudioBackup(
                activeProfileId = defaultProfile.id,
                profiles = listOf(defaultProfile),
                currentDraftPaper = createStarterPaper(defaultProfile.id)
            )
        }
        runCatching {
            val raw = dataFile.readText(Charsets.UTF_8)
            decodeBackup(raw)
        }.getOrElse {
            val defaultProfile = SchoolProfile()
            StudioBackup(
                activeProfileId = defaultProfile.id,
                profiles = listOf(defaultProfile),
                currentDraftPaper = createStarterPaper(defaultProfile.id)
            )
        }
    }

    suspend fun saveStudioBackup(backup: StudioBackup) = withContext(Dispatchers.IO) {
        val json = encodeBackup(backup)
        val tmp = File(context.filesDir, "$DATA_FILE_NAME.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        tmp.renameTo(dataFile)
    }

    suspend fun exportBackupToUri(uri: Uri, backup: StudioBackup): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = encodeBackup(backup.copy(exportedAt = System.currentTimeMillis()))
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Unable to open destination file.")
            }
        }

    suspend fun importBackupFromUri(uri: Uri): Result<StudioBackup> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Unable to read selected backup file.")
                val restored = decodeBackup(text)
                if (restored.profiles.isEmpty()) {
                    error("Backup file does not contain any valid Smart Paper Studio data.")
                }
                saveStudioBackup(restored)
                restored
            }
        }

    suspend fun compressUriToBase64(
        uri: Uri,
        maxDimensionPx: Int,
        jpegQuality: Int,
        preserveTransparency: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: error("Could not decode selected image.")

            val scaled = scaleBitmap(decoded, maxDimensionPx)
            val baos = ByteArrayOutputStream()
            val format = if (preserveTransparency && scaled.hasAlpha()) {
                Bitmap.CompressFormat.PNG
            } else {
                Bitmap.CompressFormat.JPEG
            }
            scaled.compress(format, jpegQuality, baos)
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (height > maxDim || width > maxDim) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= maxDim && (halfWidth / inSampleSize) >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun scaleBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxCurrent = maxOf(bitmap.width, bitmap.height)
        if (maxCurrent <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxCurrent.toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun encodeBackup(backup: StudioBackup): String {
        val root = JSONObject()
        root.put("app", "SmartPaperStudio")
        root.put("version", backup.version)
        root.put("exportedAt", backup.exportedAt)
        root.put("activeProfileId", backup.activeProfileId)

        val profilesArr = JSONArray()
        backup.profiles.forEach { p ->
            profilesArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("schoolName", p.schoolName)
                    put("campusAddress", p.campusAddress)
                    put("principalOrTeacher", p.principalOrTeacher)
                    put("logoBase64", p.logoBase64 ?: JSONObject.NULL)
                }
            )
        }
        root.put("profiles", profilesArr)

        val papersArr = JSONArray()
        backup.savedPapers.forEach { papersArr.put(encodeExamPaper(it)) }
        root.put("savedPapers", papersArr)

        if (backup.currentDraftPaper != null) {
            root.put("currentDraftPaper", encodeExamPaper(backup.currentDraftPaper))
        }
        root.put("questionRules", encodeRules(backup.questionRules))
        root.put("layoutConfig", encodeLayout(backup.layoutConfig))
        return root.toString(2)
    }

    fun decodeBackup(raw: String): StudioBackup {
        val root = JSONObject(raw)
        val profilesArr = root.optJSONArray("profiles") ?: JSONArray()
        val profiles = (0 until profilesArr.length()).map { i ->
            val o = profilesArr.getJSONObject(i)
            SchoolProfile(
                id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                schoolName = o.optString("schoolName", "School Academy"),
                campusAddress = o.optString("campusAddress", ""),
                principalOrTeacher = o.optString("principalOrTeacher", ""),
                logoBase64 = if (o.isNull("logoBase64")) null else o.optString("logoBase64").takeIf { it.isNotBlank() }
            )
        }
        val papersArr = root.optJSONArray("savedPapers") ?: JSONArray()
        val savedPapers = (0 until papersArr.length()).map { i ->
            decodeExamPaper(papersArr.getJSONObject(i))
        }
        val draftObj = root.optJSONObject("currentDraftPaper")
        val draftPaper = draftObj?.let { decodeExamPaper(it) }
        val rulesObj = root.optJSONObject("questionRules")
        val rules = if (rulesObj != null) decodeRules(rulesObj) else QuestionRulesConfig()
        val layoutObj = root.optJSONObject("layoutConfig")
        val layout = if (layoutObj != null) decodeLayout(layoutObj) else PageLayoutConfig()

        val activeId = root.optString("activeProfileId")
            .takeIf { id -> profiles.any { it.id == id } }
            ?: profiles.firstOrNull()?.id.orEmpty()

        return StudioBackup(
            version = root.optInt("version", 1),
            exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
            activeProfileId = activeId,
            profiles = profiles,
            savedPapers = savedPapers,
            currentDraftPaper = draftPaper,
            questionRules = rules,
            layoutConfig = layout
        )
    }

    private fun encodeLayout(c: PageLayoutConfig): JSONObject = JSONObject().apply {
        put("preset", c.preset.name)
        put("customWidth", c.customWidth.toDouble())
        put("customHeight", c.customHeight.toDouble())
        put("customUnit", c.customUnit.name)
        put("orientation", c.orientation.name)
        put("marginPreset", c.marginPreset.name)
        put("fontSizeSp", c.fontSizeSp.toDouble())
        put("mcqColumns", c.mcqColumns)
    }

    private fun decodeLayout(o: JSONObject): PageLayoutConfig = PageLayoutConfig(
        preset = runCatching { PageSizePreset.valueOf(o.optString("preset")) }.getOrDefault(PageSizePreset.A4),
        customWidth = o.optDouble("customWidth", 210.0).toFloat(),
        customHeight = o.optDouble("customHeight", 297.0).toFloat(),
        customUnit = runCatching { DimensionUnit.valueOf(o.optString("customUnit")) }.getOrDefault(DimensionUnit.MM),
        orientation = runCatching { PageOrientation.valueOf(o.optString("orientation")) }.getOrDefault(PageOrientation.PORTRAIT),
        marginPreset = runCatching { MarginPreset.valueOf(o.optString("marginPreset")) }.getOrDefault(MarginPreset.NORMAL),
        fontSizeSp = o.optDouble("fontSizeSp", 11.5).toFloat(),
        mcqColumns = o.optInt("mcqColumns", 2).coerceIn(1, 2)
    )

    private fun encodeRules(r: QuestionRulesConfig): JSONObject = JSONObject().apply {
        put("classGrade", r.classGrade)
        put("subject", r.subject)
        put("examTitle", r.examTitle)
        put("date", r.date)
        put("timeAllowed", r.timeAllowed)
        put("totalMarks", r.totalMarks)
        put("language", r.language.name)
        put("mcqCount", r.mcqCount)
        put("mcqMarksEach", r.mcqMarksEach)
        put("shortCount", r.shortCount)
        put("shortMarksEach", r.shortMarksEach)
        put("shortAttemptCount", r.shortAttemptCount)
        put("longCount", r.longCount)
        put("longMarksEach", r.longMarksEach)
        put("longAttemptCount", r.longAttemptCount)
        put("customInstructions", r.customInstructions)
    }

    private fun decodeRules(o: JSONObject): QuestionRulesConfig = QuestionRulesConfig(
        classGrade = o.optString("classGrade", "Grade 9"),
        subject = o.optString("subject", "General Science"),
        examTitle = o.optString("examTitle", "Mid-Term Examination"),
        date = o.optString("date", "2026-12-10"),
        timeAllowed = o.optString("timeAllowed", "2 Hours"),
        totalMarks = o.optInt("totalMarks", 50),
        language = runCatching { ExamLanguage.valueOf(o.optString("language")) }.getOrDefault(ExamLanguage.ENGLISH),
        mcqCount = o.optInt("mcqCount", 10),
        mcqMarksEach = o.optInt("mcqMarksEach", 1),
        shortCount = o.optInt("shortCount", 8),
        shortMarksEach = o.optInt("shortMarksEach", 2),
        shortAttemptCount = o.optInt("shortAttemptCount", 5),
        longCount = o.optInt("longCount", 4),
        longMarksEach = o.optInt("longMarksEach", 10),
        longAttemptCount = o.optInt("longAttemptCount", 3),
        customInstructions = o.optString("customInstructions", "")
    )

    private fun encodeExamPaper(p: ExamPaper): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("profileId", p.profileId)
        put("examTitle", p.examTitle)
        put("classGrade", p.classGrade)
        put("subject", p.subject)
        put("date", p.date)
        put("timeAllowed", p.timeAllowed)
        put("totalMarks", p.totalMarks)
        put("language", p.language.name)
        put("generalInstructions", p.generalInstructions)
        put("mcqHeading", p.mcqHeading)
        put("mcqInstruction", p.mcqInstruction)
        put("mcqs", JSONArray().apply {
            p.mcqs.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("prompt", m.prompt)
                    put("options", JSONArray(m.options))
                    put("correctIndex", m.correctIndex)
                    put("marks", m.marks)
                })
            }
        })
        put("shortHeading", p.shortHeading)
        put("shortInstruction", p.shortInstruction)
        put("shortAttemptCount", p.shortAttemptCount)
        put("shortQuestions", JSONArray().apply {
            p.shortQuestions.forEach { q ->
                put(JSONObject().apply {
                    put("id", q.id)
                    put("prompt", q.prompt)
                    put("marks", q.marks)
                    put("sampleAnswer", q.sampleAnswer)
                })
            }
        })
        put("longHeading", p.longHeading)
        put("longInstruction", p.longInstruction)
        put("longAttemptCount", p.longAttemptCount)
        put("longQuestions", JSONArray().apply {
            p.longQuestions.forEach { q ->
                put(JSONObject().apply {
                    put("id", q.id)
                    put("prompt", q.prompt)
                    put("marks", q.marks)
                    put("sampleAnswer", q.sampleAnswer)
                })
            }
        })
        put("showAnswerKey", p.showAnswerKey)
        put("layoutConfig", encodeLayout(p.layoutConfig))
        put("updatedAt", p.updatedAt)
    }

    private fun decodeExamPaper(o: JSONObject): ExamPaper {
        val mcqArr = o.optJSONArray("mcqs") ?: JSONArray()
        val mcqs = (0 until mcqArr.length()).map { i ->
            val m = mcqArr.getJSONObject(i)
            val optsArr = m.optJSONArray("options") ?: JSONArray()
            val opts = (0 until optsArr.length()).map { j -> optsArr.optString(j) }
            McqQuestion(
                id = m.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                prompt = m.optString("prompt"),
                options = if (opts.size >= 4) opts.take(4) else opts + List(4 - opts.size) { "" },
                correctIndex = m.optInt("correctIndex", 0).coerceIn(0, 3),
                marks = m.optInt("marks", 1)
            )
        }

        fun parseSubjective(arr: JSONArray?): List<SubjectiveQuestion> {
            val a = arr ?: JSONArray()
            return (0 until a.length()).map { i ->
                val q = a.getJSONObject(i)
                SubjectiveQuestion(
                    id = q.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    prompt = q.optString("prompt"),
                    marks = q.optInt("marks", 2),
                    sampleAnswer = q.optString("sampleAnswer", "")
                )
            }
        }

        return ExamPaper(
            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            profileId = o.optString("profileId"),
            examTitle = o.optString("examTitle", "Examination"),
            classGrade = o.optString("classGrade", "Grade 9"),
            subject = o.optString("subject", "Subject"),
            date = o.optString("date", ""),
            timeAllowed = o.optString("timeAllowed", "2 Hours"),
            totalMarks = o.optInt("totalMarks", 50),
            language = runCatching { ExamLanguage.valueOf(o.optString("language")) }.getOrDefault(ExamLanguage.ENGLISH),
            generalInstructions = o.optString("generalInstructions"),
            mcqHeading = o.optString("mcqHeading", "Section A — Objective"),
            mcqInstruction = o.optString("mcqInstruction"),
            mcqs = mcqs,
            shortHeading = o.optString("shortHeading", "Section B — Short Answer Questions"),
            shortInstruction = o.optString("shortInstruction"),
            shortAttemptCount = o.optInt("shortAttemptCount", 5),
            shortQuestions = parseSubjective(o.optJSONArray("shortQuestions")),
            longHeading = o.optString("longHeading", "Section C — Long / Essay Questions"),
            longInstruction = o.optString("longInstruction"),
            longAttemptCount = o.optInt("longAttemptCount", 3),
            longQuestions = parseSubjective(o.optJSONArray("longQuestions")),
            showAnswerKey = o.optBoolean("showAnswerKey", false),
            layoutConfig = o.optJSONObject("layoutConfig")?.let { decodeLayout(it) } ?: PageLayoutConfig(),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    fun createStarterPaper(profileId: String): ExamPaper = ExamPaper(
        profileId = profileId,
        examTitle = "Mid-Term Assessment",
        classGrade = "Grade 9",
        subject = "General Science",
        date = "2026-12-10",
        timeAllowed = "1 Hour 30 Mins",
        totalMarks = 20,
        generalInstructions = "Read every question carefully before answering. Write clearly in the spaces provided.",
        mcqHeading = "Section A — Multiple Choice Questions",
        mcqInstruction = "Select the correct option (A, B, C, or D).",
        mcqs = listOf(
            McqQuestion(
                prompt = "Which organelle is known as the powerhouse of the cell?",
                options = listOf("Nucleus", "Mitochondria", "Ribosome", "Golgi body"),
                correctIndex = 1,
                marks = 1
            ),
            McqQuestion(
                prompt = "What is the SI unit of force?",
                options = listOf("Joule", "Watt", "Newton", "Pascal"),
                correctIndex = 2,
                marks = 1
            )
        ),
        shortHeading = "Section B — Short Answer Questions",
        shortInstruction = "Attempt any 2 out of 3 questions.",
        shortAttemptCount = 2,
        shortQuestions = listOf(
            SubjectiveQuestion(
                prompt = "Define photosynthesis and write its balanced word equation.",
                marks = 4,
                sampleAnswer = "Photosynthesis converts carbon dioxide and water into glucose and oxygen using sunlight and chlorophyll."
            ),
            SubjectiveQuestion(
                prompt = "Differentiate between mass and weight with one example.",
                marks = 4,
                sampleAnswer = "Mass is the quantity of matter (kg); weight is gravitational force on an object (N)."
            ),
            SubjectiveQuestion(
                prompt = "State two applications of thermal expansion in daily life.",
                marks = 4,
                sampleAnswer = "Gaps in railway tracks and bimetallic strips in thermostats."
            )
        ),
        longHeading = "Section C — Long / Essay Questions",
        longInstruction = "Attempt any 1 out of 2 questions.",
        longAttemptCount = 1,
        longQuestions = listOf(
            SubjectiveQuestion(
                prompt = "Explain Newton's three laws of motion with everyday examples.",
                marks = 10,
                sampleAnswer = "1st Law (inertia), 2nd Law (F = ma), 3rd Law (action and reaction)."
            ),
            SubjectiveQuestion(
                prompt = "Describe the structure and functions of a plant cell compared to an animal cell.",
                marks = 10,
                sampleAnswer = "Plant cells have cell walls, chloroplasts, and a large central vacuole."
            )
        )
    )
}
