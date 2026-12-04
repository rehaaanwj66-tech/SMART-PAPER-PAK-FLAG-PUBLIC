package com.example.export

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.ExamLanguage
import com.example.model.ExamPaper
import com.example.model.PageOrientation
import com.example.model.SchoolProfile
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PaperPrintAndPdfExporter {

    private const val MM_TO_PT = 72f / 25.4f
    private const val MM_TO_MILS = 39.3701f

    fun printPaperViaPrintManager(
        activity: Activity,
        paper: ExamPaper,
        profile: SchoolProfile
    ) {
        val html = buildPrintHtml(paper, profile)
        val webView = WebView(activity)
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val jobName = "${paper.examTitle} - ${paper.subject}".ifBlank { "Smart Paper Studio" }
                val adapter = view.createPrintDocumentAdapter(jobName)
                val layout = paper.layoutConfig
                val wMils = (layout.effectiveWidthMm() * MM_TO_MILS).roundToInt().coerceAtLeast(1000)
                val hMils = (layout.effectiveHeightMm() * MM_TO_MILS).roundToInt().coerceAtLeast(1000)
                val mediaSize = PrintAttributes.MediaSize(
                    "CUSTOM_${wMils}x${hMils}",
                    layout.preset.displayName,
                    wMils,
                    hMils
                )
                val finalMediaSize = if (layout.orientation == PageOrientation.LANDSCAPE) {
                    mediaSize.asLandscape()
                } else {
                    mediaSize.asPortrait()
                }
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(finalMediaSize)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                printManager.print(jobName, adapter, attrs)
            }
        }
        webView.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
    }

    suspend fun exportPdfToUri(
        context: Context,
        uri: Uri,
        paper: ExamPaper,
        profile: SchoolProfile
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = buildNativePdfDocument(context, paper, profile)
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    doc.writeTo(out)
                    out.flush()
                } ?: error("Unable to open output file.")
            } finally {
                doc.close()
            }
        }
    }

    suspend fun createShareablePdfUri(
        context: Context,
        paper: ExamPaper,
        profile: SchoolProfile
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = "${paper.subject}_${paper.examTitle}".replace(Regex("[^A-Za-z0-9_-]+"), "_").take(40)
            val file = File(exportsDir, "${safeName.ifBlank { "ExamPaper" }}.pdf")
            val doc = buildNativePdfDocument(context, paper, profile)
            try {
                FileOutputStream(file).use { out ->
                    doc.writeTo(out)
                    out.flush()
                }
            } finally {
                doc.close()
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    fun launchPdfShare(context: Context, uri: Uri, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Exam PDF"))
    }

    private fun buildNativePdfDocument(
        context: Context,
        paper: ExamPaper,
        profile: SchoolProfile
    ): PdfDocument {
        val layout = paper.layoutConfig
        val pageWidthPt = (layout.effectiveWidthMm() * MM_TO_PT).roundToInt().coerceAtLeast(240)
        val pageHeightPt = (layout.effectiveHeightMm() * MM_TO_PT).roundToInt().coerceAtLeast(320)
        val marginPt = (layout.marginPreset.marginMm * MM_TO_PT)
        val contentWidth = (pageWidthPt - marginPt * 2f).coerceAtLeast(100f)

        val isUrdu = paper.language == ExamLanguage.URDU
        val serifTypeface = ResourcesCompat.getFont(context, R.font.libre_baskerville) ?: Typeface.SERIF
        val bodyTypeface = if (isUrdu) {
            ResourcesCompat.getFont(context, R.font.noto_nastaliq_urdu) ?: Typeface.DEFAULT
        } else {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
        }

        val baseFontPt = layout.fontSizeSp.coerceIn(8.5f, 16f)
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create())
        var canvas = page.canvas
        var y = marginPt

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1C3A56")
            strokeWidth = 1.4f
        }
        val thinBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B8B2A6")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val fillBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1EDE4")
            style = Paint.Style.FILL
        }

        fun startNewPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create())
            canvas = page.canvas
            y = marginPt
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > pageHeightPt - marginPt) {
                startNewPage()
            }
        }

        fun makeTextPaint(
            sizePt: Float,
            bold: Boolean = false,
            colorHex: String = "#1B2028",
            typeface: Typeface = bodyTypeface
        ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizePt
            color = Color.parseColor(colorHex)
            this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
        }

        fun buildStaticLayout(
            text: String,
            paint: TextPaint,
            width: Int,
            align: Layout.Alignment = if (isUrdu) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        ): StaticLayout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width.coerceAtLeast(20))
            .setAlignment(align)
            .setLineSpacing(2f, if (isUrdu) 1.25f else 1.12f)
            .build()

        fun drawLayout(staticLayout: StaticLayout, x: Float, topY: Float) {
            canvas.save()
            canvas.translate(x, topY)
            staticLayout.draw(canvas)
            canvas.restore()
        }

        // 1. Formal Header with optional School Logo
        val logoBitmap = decodeBase64Bitmap(profile.logoBase64)
        val headerStartY = y
        var headerTextLeft = marginPt
        var headerTextWidth = contentWidth
        if (logoBitmap != null) {
            val logoSize = 46f
            val dst = RectF(marginPt, y, marginPt + logoSize, y + logoSize)
            canvas.drawBitmap(logoBitmap, null, dst, null)
            headerTextLeft = marginPt + logoSize + 10f
            headerTextWidth = (contentWidth - logoSize - 10f).coerceAtLeast(100f)
        }

        val schoolTitleLayout = buildStaticLayout(
            profile.schoolName.ifBlank { "School Name" },
            makeTextPaint(baseFontPt + 5f, bold = true, colorHex = "#1C3A56", typeface = serifTypeface),
            headerTextWidth.roundToInt(),
            Layout.Alignment.ALIGN_CENTER
        )
        drawLayout(schoolTitleLayout, headerTextLeft, y)
        y += schoolTitleLayout.height + 2f

        val subLine = listOfNotNull(
            profile.campusAddress.takeIf { it.isNotBlank() },
            profile.principalOrTeacher.takeIf { it.isNotBlank() }?.let { "Prepared by: $it" }
        ).joinToString("  •  ")
        if (subLine.isNotEmpty()) {
            val subLayout = buildStaticLayout(
                subLine,
                makeTextPaint(baseFontPt - 1.5f, colorHex = "#5A6472"),
                headerTextWidth.roundToInt(),
                Layout.Alignment.ALIGN_CENTER
            )
            drawLayout(subLayout, headerTextLeft, y)
            y += subLayout.height + 2f
        }

        val examTitleLayout = buildStaticLayout(
            paper.examTitle.ifBlank { "Examination" },
            makeTextPaint(baseFontPt + 2f, bold = true, colorHex = "#B87314"),
            headerTextWidth.roundToInt(),
            Layout.Alignment.ALIGN_CENTER
        )
        drawLayout(examTitleLayout, headerTextLeft, y)
        y = maxOf(y + examTitleLayout.height + 6f, if (logoBitmap != null) headerStartY + 52f else y)
        logoBitmap?.recycle()

        // Double academic rule
        canvas.drawLine(marginPt, y, pageWidthPt - marginPt, y, linePaint)
        y += 3f
        canvas.drawLine(marginPt, y, pageWidthPt - marginPt, y, thinBorderPaint)
        y += 8f

        // 2. Metadata Bar & Student Info Box
        val metaText = "Class: ${paper.classGrade}   |   Subject: ${paper.subject}   |   Time: ${paper.timeAllowed}   |   Max Marks: ${paper.totalMarks}"
        val metaLayout = buildStaticLayout(
            metaText,
            makeTextPaint(baseFontPt - 0.5f, bold = true),
            contentWidth.roundToInt() - 12,
            Layout.Alignment.ALIGN_CENTER
        )
        canvas.drawRect(marginPt, y, pageWidthPt - marginPt, y + metaLayout.height + 10f, fillBandPaint)
        canvas.drawRect(marginPt, y, pageWidthPt - marginPt, y + metaLayout.height + 10f, thinBorderPaint)
        drawLayout(metaLayout, marginPt + 6f, y + 5f)
        y += metaLayout.height + 16f

        val studentFields = if (isUrdu) {
            "نام طالب علم: _____________________   رول نمبر: _________   سیکشن: ______   تاریخ: ${paper.date}"
        } else {
            "Student Name: _______________________   Roll No: __________   Section: ______   Date: ${paper.date}"
        }
        val studentLayout = buildStaticLayout(
            studentFields,
            makeTextPaint(baseFontPt - 1f),
            contentWidth.roundToInt() - 12
        )
        canvas.drawRect(marginPt, y, pageWidthPt - marginPt, y + studentLayout.height + 10f, thinBorderPaint)
        drawLayout(studentLayout, marginPt + 6f, y + 5f)
        y += studentLayout.height + 14f

        if (paper.generalInstructions.isNotBlank()) {
            val instLayout = buildStaticLayout(
                "Instructions: ${paper.generalInstructions}",
                makeTextPaint(baseFontPt - 1f, colorHex = "#444C56"),
                contentWidth.roundToInt()
            )
            ensureSpace(instLayout.height + 8f)
            drawLayout(instLayout, marginPt, y)
            y += instLayout.height + 10f
        }

        // 3. Section A: MCQs (1-Column or 2-Column)
        if (paper.mcqs.isNotEmpty()) {
            val secTotal = paper.mcqs.sumOf { it.marks }
            val secHead = buildStaticLayout(
                "${paper.mcqHeading}   [Marks: $secTotal]",
                makeTextPaint(baseFontPt + 1f, bold = true, colorHex = "#1C3A56", typeface = serifTypeface),
                contentWidth.roundToInt() - 10
            )
            ensureSpace(secHead.height + 24f)
            canvas.drawRect(marginPt, y, pageWidthPt - marginPt, y + secHead.height + 8f, fillBandPaint)
            drawLayout(secHead, marginPt + 5f, y + 4f)
            y += secHead.height + 10f

            if (paper.mcqInstruction.isNotBlank()) {
                val subInst = buildStaticLayout(
                    paper.mcqInstruction,
                    makeTextPaint(baseFontPt - 1f, colorHex = "#5A6472"),
                    contentWidth.roundToInt()
                )
                ensureSpace(subInst.height + 6f)
                drawLayout(subInst, marginPt, y)
                y += subInst.height + 6f
            }

            val cols = layout.mcqColumns.coerceIn(1, 2)
            if (cols == 2 && contentWidth >= 260f) {
                val gap = 14f
                val colW = ((contentWidth - gap) / 2f).roundToInt()
                var idx = 0
                while (idx < paper.mcqs.size) {
                    val leftQ = paper.mcqs[idx]
                    val rightQ = paper.mcqs.getOrNull(idx + 1)
                    val leftText = formatMcqText(idx + 1, leftQ)
                    val rightText = rightQ?.let { formatMcqText(idx + 2, it) }.orEmpty()
                    val qPaint = makeTextPaint(baseFontPt)
                    val leftLayout = buildStaticLayout(leftText, qPaint, colW)
                    val rightLayout = if (rightQ != null) buildStaticLayout(rightText, qPaint, colW) else null
                    val rowH = maxOf(leftLayout.height, rightLayout?.height ?: 0) + 8f
                    ensureSpace(rowH)
                    drawLayout(leftLayout, marginPt, y)
                    if (rightLayout != null) {
                        drawLayout(rightLayout, marginPt + colW + gap, y)
                    }
                    y += rowH
                    idx += 2
                }
            } else {
                paper.mcqs.forEachIndexed { i, q ->
                    val qLayout = buildStaticLayout(
                        formatMcqText(i + 1, q),
                        makeTextPaint(baseFontPt),
                        contentWidth.roundToInt()
                    )
                    ensureSpace(qLayout.height + 8f)
                    drawLayout(qLayout, marginPt, y)
                    y += qLayout.height + 8f
                }
            }
            y += 6f
        }

        // 4. Section B: Short Questions
        if (paper.shortQuestions.isNotEmpty()) {
            val take = paper.shortAttemptCount.coerceIn(0, paper.shortQuestions.size)
            val secMarks = paper.shortQuestions.take(take).sumOf { it.marks }
            val secHead = buildStaticLayout(
                "${paper.shortHeading}   [Marks: $secMarks]",
                makeTextPaint(baseFontPt + 1f, bold = true, colorHex = "#1C3A56", typeface = serifTypeface),
                contentWidth.roundToInt() - 10
            )
            ensureSpace(secHead.height + 24f)
            canvas.drawRect(marginPt, y, pageWidthPt - marginPt, y + secHead.height + 8f, fillBandPaint)
            drawLayout(secHead, marginPt + 5f, y + 4f)
            y += secHead.height + 10f

            val attemptRule = if (paper.shortInstruction.isNotBlank()) {
                paper.shortInstruction
            } else {
                "Attempt any $take out of ${paper.shortQuestions.size} questions."
            }
            val subInst = buildStaticLayout(
                attemptRule,
                makeTextPaint(baseFontPt - 0.5f, bold = true, colorHex = "#5A6472"),
                contentWidth.roundToInt()
            )
            ensureSpace(subInst.height + 6f)
            drawLayout(subInst, marginPt, y)
            y += subInst.height + 6f

            paper.shortQuestions.forEachIndexed { i, q ->
                val text = "Q${i + 1}. ${q.prompt}   [${q.marks} Marks]"
                val qLayout = buildStaticLayout(text, makeTextPaint(baseFontPt), contentWidth.roundToInt())
                ensureSpace(qLayout.height + 8f)
                drawLayout(qLayout, marginPt, y)
                y += qLayout.height + 8f
            }
            y += 6f
        }

        // 5. Section C: Long Questions
        if (paper.longQuestions.isNotEmpty()) {
            val take = paper.longAttemptCount.coerceIn(0, paper.longQuestions.size)
            val secMarks = paper.longQuestions.take(take).sumOf { it.marks }
            val secHead = buildStaticLayout(
                "${paper.longHeading}   [Marks: $secMarks]",
                makeTextPaint(baseFontPt + 1f, bold = true, colorHex = "#1C3A56", typeface = serifTypeface),
                contentWidth.roundToInt() - 10
            )
            ensureSpace(secHead.height + 24f)
            canvas.drawRect(marginPt, y, pageWidthPt - marginPt, y + secHead.height + 8f, fillBandPaint)
            drawLayout(secHead, marginPt + 5f, y + 4f)
            y += secHead.height + 10f

            val attemptRule = if (paper.longInstruction.isNotBlank()) {
                paper.longInstruction
            } else {
                "Attempt any $take out of ${paper.longQuestions.size} questions."
            }
            val subInst = buildStaticLayout(
                attemptRule,
                makeTextPaint(baseFontPt - 0.5f, bold = true, colorHex = "#5A6472"),
                contentWidth.roundToInt()
            )
            ensureSpace(subInst.height + 6f)
            drawLayout(subInst, marginPt, y)
            y += subInst.height + 6f

            paper.longQuestions.forEachIndexed { i, q ->
                val text = "Q${i + 1}. ${q.prompt}   [${q.marks} Marks]"
                val qLayout = buildStaticLayout(text, makeTextPaint(baseFontPt), contentWidth.roundToInt())
                ensureSpace(qLayout.height + 10f)
                drawLayout(qLayout, marginPt, y)
                y += qLayout.height + 10f
            }
        }

        // 6. Optional Separate Answer Key
        if (paper.showAnswerKey) {
            startNewPage()
            val keyTitle = buildStaticLayout(
                "ANSWER KEY — ${paper.examTitle} (${paper.subject})",
                makeTextPaint(baseFontPt + 2f, bold = true, colorHex = "#1C3A56", typeface = serifTypeface),
                contentWidth.roundToInt(),
                Layout.Alignment.ALIGN_CENTER
            )
            drawLayout(keyTitle, marginPt, y)
            y += keyTitle.height + 8f
            canvas.drawLine(marginPt, y, pageWidthPt - marginPt, y, linePaint)
            y += 10f

            if (paper.mcqs.isNotEmpty()) {
                val mcqKeyText = paper.mcqs.mapIndexed { i, q ->
                    val letter = ('A' + q.correctIndex.coerceIn(0, 3))
                    val ans = q.options.getOrNull(q.correctIndex).orEmpty()
                    "${i + 1}. $letter ($ans)"
                }.joinToString("   |   ")
                val l = buildStaticLayout(
                    "MCQs:\n$mcqKeyText",
                    makeTextPaint(baseFontPt),
                    contentWidth.roundToInt()
                )
                ensureSpace(l.height + 10f)
                drawLayout(l, marginPt, y)
                y += l.height + 12f
            }

            if (paper.shortQuestions.isNotEmpty()) {
                val head = buildStaticLayout(
                    "Short Questions — Key Points",
                    makeTextPaint(baseFontPt + 0.5f, bold = true, colorHex = "#1C3A56"),
                    contentWidth.roundToInt()
                )
                ensureSpace(head.height + 8f)
                drawLayout(head, marginPt, y)
                y += head.height + 6f
                paper.shortQuestions.forEachIndexed { i, q ->
                    val l = buildStaticLayout(
                        "${i + 1}. ${q.sampleAnswer.ifBlank { "Teacher rubric evaluation." }}",
                        makeTextPaint(baseFontPt - 0.5f),
                        contentWidth.roundToInt()
                    )
                    ensureSpace(l.height + 6f)
                    drawLayout(l, marginPt, y)
                    y += l.height + 6f
                }
                y += 8f
            }

            if (paper.longQuestions.isNotEmpty()) {
                val head = buildStaticLayout(
                    "Long Questions — Marking Rubric",
                    makeTextPaint(baseFontPt + 0.5f, bold = true, colorHex = "#1C3A56"),
                    contentWidth.roundToInt()
                )
                ensureSpace(head.height + 8f)
                drawLayout(head, marginPt, y)
                y += head.height + 6f
                paper.longQuestions.forEachIndexed { i, q ->
                    val l = buildStaticLayout(
                        "${i + 1}. ${q.sampleAnswer.ifBlank { "Structured explanation with examples." }}",
                        makeTextPaint(baseFontPt - 0.5f),
                        contentWidth.roundToInt()
                    )
                    ensureSpace(l.height + 6f)
                    drawLayout(l, marginPt, y)
                    y += l.height + 6f
                }
            }
        }

        pdf.finishPage(page)
        return pdf
    }

    private fun formatMcqText(number: Int, q: com.example.model.McqQuestion): String {
        val letters = listOf("A", "B", "C", "D")
        val opts = q.options.mapIndexed { idx, opt -> "(${letters.getOrElse(idx) { "?" }}) $opt" }.joinToString("   ")
        return "$number. ${q.prompt}\n    $opts"
    }

    private fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun buildPrintHtml(paper: ExamPaper, profile: SchoolProfile): String {
        val layout = paper.layoutConfig
        val wMm = layout.effectiveWidthMm()
        val hMm = layout.effectiveHeightMm()
        val mMm = layout.marginPreset.marginMm
        val dir = if (paper.language.isRtl) "rtl" else "ltr"
        val fontStack = if (paper.language.isRtl) {
            "'Noto Nastaliq Urdu', 'Jameel Noori Nastaleeq', serif"
        } else {
            "'Georgia', 'Times New Roman', serif"
        }
        val logoHtml = if (!profile.logoBase64.isNullOrBlank()) {
            """<img src="data:image/png;base64,${profile.logoBase64}" class="logo" alt="Logo" />"""
        } else {
            ""
        }

        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\n", "<br/>")

        val mcqColsCss = if (layout.mcqColumns == 2) "grid-template-columns: 1fr 1fr;" else "grid-template-columns: 1fr;"
        val mcqsHtml = if (paper.mcqs.isEmpty()) "" else {
            val items = paper.mcqs.mapIndexed { i, q ->
                val letters = listOf("A", "B", "C", "D")
                val opts = q.options.mapIndexed { idx, opt ->
                    "<span>(${letters.getOrElse(idx) { "?" }}) ${esc(opt)}</span>"
                }.joinToString(" &nbsp;&nbsp; ")
                """<div class="q-item"><strong>${i + 1}.</strong> ${esc(q.prompt)} <span class="marks">[${q.marks}]</span><div class="opts">$opts</div></div>"""
            }.joinToString("\n")
            """
            <div class="section">
              <div class="sec-head"><span>${esc(paper.mcqHeading)}</span><span>Marks: ${paper.mcqs.sumOf { it.marks }}</span></div>
              <div class="sec-inst">${esc(paper.mcqInstruction)}</div>
              <div class="mcq-grid">$items</div>
            </div>
            """.trimIndent()
        }

        val shortsHtml = if (paper.shortQuestions.isEmpty()) "" else {
            val take = paper.shortAttemptCount.coerceIn(0, paper.shortQuestions.size)
            val secMarks = paper.shortQuestions.take(take).sumOf { it.marks }
            val items = paper.shortQuestions.mapIndexed { i, q ->
                """<div class="q-item"><strong>Q${i + 1}.</strong> ${esc(q.prompt)} <span class="marks">[${q.marks} Marks]</span></div>"""
            }.joinToString("\n")
            """
            <div class="section">
              <div class="sec-head"><span>${esc(paper.shortHeading)}</span><span>Marks: $secMarks</span></div>
              <div class="sec-inst">${esc(paper.shortInstruction)}</div>
              $items
            </div>
            """.trimIndent()
        }

        val longsHtml = if (paper.longQuestions.isEmpty()) "" else {
            val take = paper.longAttemptCount.coerceIn(0, paper.longQuestions.size)
            val secMarks = paper.longQuestions.take(take).sumOf { it.marks }
            val items = paper.longQuestions.mapIndexed { i, q ->
                """<div class="q-item"><strong>Q${i + 1}.</strong> ${esc(q.prompt)} <span class="marks">[${q.marks} Marks]</span></div>"""
            }.joinToString("\n")
            """
            <div class="section">
              <div class="sec-head"><span>${esc(paper.longHeading)}</span><span>Marks: $secMarks</span></div>
              <div class="sec-inst">${esc(paper.longInstruction)}</div>
              $items
            </div>
            """.trimIndent()
        }

        val answerKeyHtml = if (!paper.showAnswerKey) "" else {
            val mcqAns = paper.mcqs.mapIndexed { i, q ->
                val l = ('A' + q.correctIndex.coerceIn(0, 3))
                "${i + 1}. $l (${esc(q.options.getOrNull(q.correctIndex).orEmpty())})"
            }.joinToString(" &nbsp;|&nbsp; ")
            val shortAns = paper.shortQuestions.mapIndexed { i, q ->
                "<div><strong>${i + 1}.</strong> ${esc(q.sampleAnswer)}</div>"
            }.joinToString("")
            val longAns = paper.longQuestions.mapIndexed { i, q ->
                "<div><strong>${i + 1}.</strong> ${esc(q.sampleAnswer)}</div>"
            }.joinToString("")
            """
            <div class="answer-key">
              <h2>Answer Key — ${esc(paper.examTitle)}</h2>
              ${if (paper.mcqs.isNotEmpty()) "<p><strong>MCQs:</strong> $mcqAns</p>" else ""}
              ${if (paper.shortQuestions.isNotEmpty()) "<h4>Short Questions</h4>$shortAns" else ""}
              ${if (paper.longQuestions.isNotEmpty()) "<h4>Long Questions</h4>$longAns" else ""}
            </div>
            """.trimIndent()
        }

        return """
        <!DOCTYPE html>
        <html dir="$dir">
        <head>
          <meta charset="utf-8" />
          <style>
            @page { size: ${wMm}mm ${hMm}mm; margin: ${mMm}mm; }
            @media print {
              body { margin: 0; }
              .q-item { break-inside: avoid; }
              .answer-key { page-break-before: always; }
            }
            body {
              font-family: $fontStack;
              font-size: ${layout.fontSizeSp}pt;
              color: #1B2028;
              line-height: 1.5;
            }
            .header {
              display: flex;
              align-items: center;
              gap: 12px;
              border-bottom: 2px solid #1C3A56;
              padding-bottom: 8px;
              margin-bottom: 8px;
            }
            .logo { width: 54px; height: 54px; object-fit: contain; }
            .header-text { flex: 1; text-align: center; }
            .school-name { font-size: 1.35em; font-weight: bold; color: #1C3A56; }
            .campus { font-size: 0.85em; color: #5A6472; }
            .exam-title { font-size: 1.1em; font-weight: bold; color: #B87314; margin-top: 2px; }
            .meta-bar, .student-bar {
              border: 1px solid #C5BFB5;
              padding: 5px 8px;
              margin-bottom: 6px;
              font-size: 0.9em;
            }
            .meta-bar { background: #F1EDE4; font-weight: bold; text-align: center; }
            .sec-head {
              background: #F1EDE4;
              border-left: 3px solid #1C3A56;
              padding: 4px 8px;
              font-weight: bold;
              display: flex;
              justify-content: space-between;
              margin-top: 10px;
            }
            .sec-inst { font-style: italic; font-size: 0.9em; color: #5A6472; margin: 4px 0 6px; }
            .mcq-grid { display: grid; $mcqColsCss gap: 8px 14px; }
            .q-item { margin-bottom: 6px; }
            .opts { margin-top: 2px; font-size: 0.95em; }
            .marks { font-size: 0.85em; color: #5A6472; }
          </style>
        </head>
        <body>
          <div class="header">
            $logoHtml
            <div class="header-text">
              <div class="school-name">${esc(profile.schoolName)}</div>
              <div class="campus">${esc(profile.campusAddress)} ${if (profile.principalOrTeacher.isNotBlank()) "• ${esc(profile.principalOrTeacher)}" else ""}</div>
              <div class="exam-title">${esc(paper.examTitle)}</div>
            </div>
          </div>
          <div class="meta-bar">Class: ${esc(paper.classGrade)} | Subject: ${esc(paper.subject)} | Time: ${esc(paper.timeAllowed)} | Total Marks: ${paper.totalMarks}</div>
          <div class="student-bar">Name: ________________________ &nbsp; Roll No: _________ &nbsp; Section: ______ &nbsp; Date: ${esc(paper.date)}</div>
          ${if (paper.generalInstructions.isNotBlank()) "<div style='font-size:0.9em;margin-bottom:8px;'><strong>Instructions:</strong> ${esc(paper.generalInstructions)}</div>" else ""}
          $mcqsHtml
          $shortsHtml
          $longsHtml
          $answerKeyHtml
        </body>
        </html>
        """.trimIndent()
    }
}
