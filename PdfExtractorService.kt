package com.example.service

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfExtractionOutput(
    val fileName: String,
    val totalPages: Int,
    val selectedPages: List<Int>,
    val extractedText: String
)

class PdfExtractorService(private val context: Context) {

    @Volatile
    private var initialized = false

    private fun ensureInit() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    suspend fun inspectAndExtract(
        uri: Uri,
        rangeExpression: String
    ): Result<PdfExtractionOutput> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            val fileName = resolveFileName(uri) ?: "document.pdf"
            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream).use { document ->
                    val totalPages = document.numberOfPages
                    if (totalPages <= 0) error("The selected PDF contains 0 pages.")

                    val pages = parsePageRanges(rangeExpression, totalPages)
                    if (pages.isEmpty()) {
                        error("No valid pages matched '$rangeExpression'. Total pages: $totalPages.")
                    }

                    val stripper = PDFTextStripper().apply {
                        sortByPosition = true
                    }
                    val sb = StringBuilder()
                    for (page in pages) {
                        stripper.startPage = page
                        stripper.endPage = page
                        val pageText = stripper.getText(document).trim()
                        if (pageText.isNotEmpty()) {
                            sb.append("--- Page ").append(page).append(" ---\n")
                            sb.append(pageText).append("\n\n")
                        }
                    }
                    val finalText = sb.toString().trim()
                    PdfExtractionOutput(
                        fileName = fileName,
                        totalPages = totalPages,
                        selectedPages = pages,
                        extractedText = finalText.ifBlank {
                            "[No selectable text found on pages ${pages.joinToString(", ")}. If this is a scanned PDF, take screenshots/photos and upload them in the Image / Scan tab.]"
                        }
                    )
                }
            } ?: error("Unable to open PDF file.")
        }
    }

    fun parsePageRanges(expr: String, maxPage: Int): List<Int> {
        val cleaned = expr.trim()
        if (cleaned.isEmpty()) {
            return (1..minOf(maxPage, 10)).toList()
        }
        val result = linkedSetOf<Int>()
        val tokens = cleaned.split(",")
        for (raw in tokens) {
            val token = raw.trim()
            if (token.isEmpty()) continue
            if (token.contains("-")) {
                val parts = token.split("-", limit = 2)
                val start = parts[0].trim().toIntOrNull()
                val end = parts[1].trim().toIntOrNull()
                if (start != null && end != null) {
                    val low = minOf(start, end).coerceAtLeast(1)
                    val high = maxOf(start, end).coerceAtMost(maxPage)
                    if (low <= high) {
                        for (p in low..high) result.add(p)
                    }
                }
            } else {
                val single = token.toIntOrNull()
                if (single != null && single in 1..maxPage) {
                    result.add(single)
                }
            }
        }
        return result.toList().sorted()
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }
}
