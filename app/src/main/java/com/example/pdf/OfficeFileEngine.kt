package com.example.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.BlankPageStyle
import com.example.model.DocKind
import com.example.model.PaperSize
import com.example.model.PdfDocumentRecord
import com.example.model.PresentationContent
import com.example.model.SpreadsheetContent
import com.example.model.SupportedFormats
import com.example.model.WordBlockType
import com.example.model.WordDocumentContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

class OfficeFileEngine(
    private val context: Context,
    private val pdfEngine: PdfEngine,
) {
    private val exportsDir: File by lazy {
        File(context.cacheDir, "exports").apply { mkdirs() }
    }
    private val docsDir: File by lazy {
        File(context.filesDir, "documents").apply { mkdirs() }
    }

    suspend fun importAnyFile(uri: Uri): PdfDocumentRecord = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Document_${System.currentTimeMillis() % 10000}"
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val title = if (displayName.contains('.')) displayName.substringBeforeLast('.') else displayName

        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open selected file.")

        val isPdfMagic = rawBytes.size >= 4 &&
            rawBytes[0] == '%'.code.toByte() &&
            rawBytes[1] == 'P'.code.toByte() &&
            rawBytes[2] == 'D'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte()

        val isZipMagic = rawBytes.size >= 2 &&
            rawBytes[0] == 'P'.code.toByte() &&
            rawBytes[1] == 'K'.code.toByte()

        val now = System.currentTimeMillis()

        // 1. PDF or PDF-backed Adobe Illustrator (.ai)
        if (isPdfMagic || ext == "pdf") {
            val info = pdfEngine.importPdfFromUri(uri)
            return@withContext PdfDocumentRecord(
                id = info.id,
                title = title.ifBlank { info.title },
                primaryPdfPath = info.localPdfPath,
                fileSizeBytes = info.fileSizeBytes,
                pages = info.pages,
                annotationsByPage = emptyMap(),
                bookmarks = emptyList(),
                lastOpenedPage = 0,
                isPinned = false,
                createdAt = now,
                updatedAt = now,
                docKind = DocKind.PDF,
                fileExtension = if (ext == "ai") "ai" else "pdf",
                structuredContent = "",
            )
        }

        // 2. OOXML ZIP Office formats (.docx, .xlsx, .pptx)
        if (isZipMagic) {
            val entries = OfficeAndFileCodec.readZipEntries(ByteArrayInputStream(rawBytes))
            when {
                entries.containsKey("word/document.xml") || ext == "docx" -> {
                    val word = OfficeAndFileCodec.parseDocxFromEntries(entries)
                    return@withContext PdfDocumentRecord(
                        id = UUID.randomUUID().toString(),
                        title = title.ifBlank { "Word Document" },
                        primaryPdfPath = "",
                        fileSizeBytes = rawBytes.size.toLong(),
                        pages = emptyList(),
                        annotationsByPage = emptyMap(),
                        bookmarks = emptyList(),
                        lastOpenedPage = 0,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now,
                        docKind = DocKind.DOCX,
                        fileExtension = "docx",
                        structuredContent = OfficeAndFileCodec.encodeWord(word),
                    )
                }
                entries.containsKey("xl/workbook.xml") || ext == "xlsx" -> {
                    val sheet = OfficeAndFileCodec.parseXlsxFromEntries(entries)
                    return@withContext PdfDocumentRecord(
                        id = UUID.randomUUID().toString(),
                        title = title.ifBlank { "Excel Workbook" },
                        primaryPdfPath = "",
                        fileSizeBytes = rawBytes.size.toLong(),
                        pages = emptyList(),
                        annotationsByPage = emptyMap(),
                        bookmarks = emptyList(),
                        lastOpenedPage = 0,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now,
                        docKind = DocKind.XLSX,
                        fileExtension = "xlsx",
                        structuredContent = OfficeAndFileCodec.encodeSpreadsheet(sheet),
                    )
                }
                entries.keys.any { it.startsWith("ppt/slides/") } || ext == "pptx" -> {
                    val pres = OfficeAndFileCodec.parsePptxFromEntries(entries)
                    return@withContext PdfDocumentRecord(
                        id = UUID.randomUUID().toString(),
                        title = title.ifBlank { "Presentation" },
                        primaryPdfPath = "",
                        fileSizeBytes = rawBytes.size.toLong(),
                        pages = emptyList(),
                        annotationsByPage = emptyMap(),
                        bookmarks = emptyList(),
                        lastOpenedPage = 0,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now,
                        docKind = DocKind.PPTX,
                        fileExtension = "pptx",
                        structuredContent = OfficeAndFileCodec.encodePresentation(pres),
                    )
                }
            }
        }

        // 3. CSV / TSV
        if (ext == "csv" || ext == "tsv") {
            val text = rawBytes.toString(Charsets.UTF_8)
            val sheet = OfficeAndFileCodec.parseCsv(text, if (ext == "tsv") '\t' else ',')
            return@withContext PdfDocumentRecord(
                id = UUID.randomUUID().toString(),
                title = title.ifBlank { "Spreadsheet" },
                primaryPdfPath = "",
                fileSizeBytes = rawBytes.size.toLong(),
                pages = emptyList(),
                annotationsByPage = emptyMap(),
                bookmarks = emptyList(),
                lastOpenedPage = 0,
                isPinned = false,
                createdAt = now,
                updatedAt = now,
                docKind = DocKind.XLSX,
                fileExtension = ext,
                structuredContent = OfficeAndFileCodec.encodeSpreadsheet(sheet),
            )
        }

        // 4. Legacy binary .doc / .xls / .ppt fallback text extraction
        if (ext == "doc" || ext == "xls" || ext == "ppt") {
            val extracted = extractPrintableTextFromLegacyBinary(rawBytes)
            return@withContext when (ext) {
                "doc" -> {
                    val blocks = extracted.lines().filter { it.isNotBlank() }.map {
                        com.example.model.WordBlock(text = it)
                    }.ifEmpty { WordDocumentContent().blocks }
                    PdfDocumentRecord(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        primaryPdfPath = "",
                        fileSizeBytes = rawBytes.size.toLong(),
                        pages = emptyList(),
                        annotationsByPage = emptyMap(),
                        bookmarks = emptyList(),
                        lastOpenedPage = 0,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now,
                        docKind = DocKind.DOCX,
                        fileExtension = "docx",
                        structuredContent = OfficeAndFileCodec.encodeWord(WordDocumentContent(blocks)),
                    )
                }
                "ppt" -> {
                    val slides = extracted.lines().filter { it.isNotBlank() }.chunked(5).mapIndexed { i, chunk ->
                        com.example.model.PresentationSlide(
                            title = chunk.firstOrNull() ?: "Slide ${i + 1}",
                            body = chunk.drop(1).joinToString("\n"),
                        )
                    }.ifEmpty { PresentationContent().slides }
                    PdfDocumentRecord(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        primaryPdfPath = "",
                        fileSizeBytes = rawBytes.size.toLong(),
                        pages = emptyList(),
                        annotationsByPage = emptyMap(),
                        bookmarks = emptyList(),
                        lastOpenedPage = 0,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now,
                        docKind = DocKind.PPTX,
                        fileExtension = "pptx",
                        structuredContent = OfficeAndFileCodec.encodePresentation(PresentationContent(slides)),
                    )
                }
                else -> {
                    val sheet = OfficeAndFileCodec.parseCsv(extracted)
                    PdfDocumentRecord(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        primaryPdfPath = "",
                        fileSizeBytes = rawBytes.size.toLong(),
                        pages = emptyList(),
                        annotationsByPage = emptyMap(),
                        bookmarks = emptyList(),
                        lastOpenedPage = 0,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now,
                        docKind = DocKind.XLSX,
                        fileExtension = "xlsx",
                        structuredContent = OfficeAndFileCodec.encodeSpreadsheet(sheet),
                    )
                }
            }
        }

        // 5. All Text, Code, Markup, and PostScript .ai files
        val textContent = rawBytes.toString(Charsets.UTF_8)
        val cleanExt = ext.ifBlank { "txt" }
        PdfDocumentRecord(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Untitled" },
            primaryPdfPath = "",
            fileSizeBytes = rawBytes.size.toLong(),
            pages = emptyList(),
            annotationsByPage = emptyMap(),
            bookmarks = emptyList(),
            lastOpenedPage = 0,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
            docKind = DocKind.TEXT,
            fileExtension = cleanExt,
            structuredContent = textContent,
        )
    }

    suspend fun createNewUniversalDocument(title: String, extension: String): PdfDocumentRecord = withContext(Dispatchers.IO) {
        val cleanExt = extension.lowercase().trimStart('.').ifBlank { "txt" }
        val kind = SupportedFormats.resolveKindForExtension(cleanExt)
        val preset = SupportedFormats.presets.find { it.extension == cleanExt }
        val cleanTitle = title.ifBlank { "Untitled" }
        val now = System.currentTimeMillis()

        if (kind == DocKind.PDF) {
            val info = pdfEngine.createBlankPdf(
                title = cleanTitle,
                style = BlankPageStyle.PLAIN,
                pageCount = 1,
                paperSize = PaperSize.A4,
            )
            return@withContext PdfDocumentRecord(
                id = info.id,
                title = info.title,
                primaryPdfPath = info.localPdfPath,
                fileSizeBytes = info.fileSizeBytes,
                pages = info.pages,
                annotationsByPage = emptyMap(),
                bookmarks = emptyList(),
                lastOpenedPage = 0,
                isPinned = false,
                createdAt = now,
                updatedAt = now,
                docKind = DocKind.PDF,
                fileExtension = cleanExt,
                structuredContent = "",
            )
        }

        val structured = when (kind) {
            DocKind.DOCX -> OfficeAndFileCodec.encodeWord(
                WordDocumentContent(
                    blocks = listOf(
                        com.example.model.WordBlock(
                            type = WordBlockType.HEADING_1,
                            text = cleanTitle,
                        ),
                        com.example.model.WordBlock(
                            type = WordBlockType.PARAGRAPH,
                            text = "",
                        ),
                    ),
                ),
            )
            DocKind.XLSX -> OfficeAndFileCodec.encodeSpreadsheet(SpreadsheetContent.createEmpty())
            DocKind.PPTX -> OfficeAndFileCodec.encodePresentation(PresentationContent())
            DocKind.TEXT -> preset?.defaultTemplate ?: ""
            DocKind.PDF -> ""
        }

        PdfDocumentRecord(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            primaryPdfPath = "",
            fileSizeBytes = structured.toByteArray(Charsets.UTF_8).size.toLong(),
            pages = emptyList(),
            annotationsByPage = emptyMap(),
            bookmarks = emptyList(),
            lastOpenedPage = 0,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
            docKind = kind,
            fileExtension = cleanExt,
            structuredContent = structured,
        )
    }

    suspend fun exportNativeFile(record: PdfDocumentRecord): File = withContext(Dispatchers.IO) {
        if (record.docKind == DocKind.PDF) {
            return@withContext pdfEngine.exportDocumentToPdf(record.pages, record.annotationsByPage, record.title)
        }
        val safeName = record.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "FolioFile" }
        val ext = record.fileExtension.ifBlank { "txt" }
        val destFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.$ext")

        when (record.docKind) {
            DocKind.DOCX -> {
                val word = OfficeAndFileCodec.decodeWord(record.structuredContent)
                OfficeAndFileCodec.writeDocxFile(word, destFile)
            }
            DocKind.XLSX -> {
                val sheet = OfficeAndFileCodec.decodeSpreadsheet(record.structuredContent)
                if (ext == "csv" || ext == "tsv") {
                    destFile.writeText(OfficeAndFileCodec.toCsv(sheet), Charsets.UTF_8)
                } else {
                    OfficeAndFileCodec.writeXlsxFile(sheet, destFile)
                }
            }
            DocKind.PPTX -> {
                val pres = OfficeAndFileCodec.decodePresentation(record.structuredContent)
                OfficeAndFileCodec.writePptxFile(pres, destFile)
            }
            DocKind.TEXT -> {
                destFile.writeText(record.structuredContent, Charsets.UTF_8)
            }
            DocKind.PDF -> Unit
        }
        destFile
    }

    suspend fun exportStructuredToPdf(record: PdfDocumentRecord): File = withContext(Dispatchers.IO) {
        if (record.docKind == DocKind.PDF) {
            return@withContext pdfEngine.exportDocumentToPdf(record.pages, record.annotationsByPage, record.title)
        }
        val safeName = record.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "FolioExport" }
        val destFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.pdf")
        val pdfDoc = PdfDocument()

        try {
            when (record.docKind) {
                DocKind.DOCX -> renderWordToPdf(pdfDoc, OfficeAndFileCodec.decodeWord(record.structuredContent))
                DocKind.XLSX -> renderSpreadsheetToPdf(pdfDoc, record.title, OfficeAndFileCodec.decodeSpreadsheet(record.structuredContent))
                DocKind.PPTX -> renderPresentationToPdf(pdfDoc, OfficeAndFileCodec.decodePresentation(record.structuredContent))
                DocKind.TEXT -> renderTextCodeToPdf(pdfDoc, "${record.title}.${record.fileExtension}", record.structuredContent)
                DocKind.PDF -> Unit
            }
            FileOutputStream(destFile).use { out -> pdfDoc.writeTo(out) }
        } finally {
            pdfDoc.close()
        }
        destFile
    }

    suspend fun convertToEditablePdfRecord(record: PdfDocumentRecord): PdfDocumentRecord = withContext(Dispatchers.IO) {
        val exportedPdf = exportStructuredToPdf(record)
        val newId = UUID.randomUUID().toString()
        val destPdf = File(docsDir, "$newId.pdf")
        exportedPdf.copyTo(destPdf, overwrite = true)
        val info = pdfEngine.importPdfFromUri(Uri.fromFile(destPdf))
        val now = System.currentTimeMillis()
        PdfDocumentRecord(
            id = newId,
            title = "${record.title} (PDF)",
            primaryPdfPath = info.localPdfPath,
            fileSizeBytes = info.fileSizeBytes,
            pages = info.pages,
            annotationsByPage = emptyMap(),
            bookmarks = emptyList(),
            lastOpenedPage = 0,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
            docKind = DocKind.PDF,
            fileExtension = "pdf",
            structuredContent = "",
        )
    }

    fun buildShareFileIntent(file: File, fileName: String, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // --- PDF Rendering helpers for Word / Excel / PPT / Text ---

    @Suppress("DEPRECATION")
    private fun renderWordToPdf(pdfDoc: PdfDocument, word: WordDocumentContent) {
        val pageW = PaperSize.A4.widthPt
        val pageH = PaperSize.A4.heightPt
        val margin = 48f
        val contentW = (pageW - margin * 2).toInt()
        var pageNum = 1
        var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        page.canvas.drawColor(Color.WHITE)
        var y = margin

        for (block in word.blocks) {
            val textSize = when (block.type) {
                WordBlockType.HEADING_1 -> 20f
                WordBlockType.HEADING_2 -> 15f
                else -> 11.5f
            }
            val text = when (block.type) {
                WordBlockType.BULLET -> "•  ${block.text}"
                else -> block.text
            }.ifEmpty { " " }

            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (block.type == WordBlockType.QUOTE) Color.DKGRAY else Color.rgb(26, 28, 30)
                this.textSize = textSize
                typeface = when (block.type) {
                    WordBlockType.HEADING_1, WordBlockType.HEADING_2 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    WordBlockType.QUOTE -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    else -> Typeface.SANS_SERIF
                }
            }
            val indent = if (block.type == WordBlockType.QUOTE || block.type == WordBlockType.BULLET) 16 else 0
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, tp, max(60, contentW - indent))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()

            if (y + layout.height > pageH - margin) {
                pdfDoc.finishPage(page)
                pageNum++
                page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                page.canvas.drawColor(Color.WHITE)
                y = margin
            }
            if (block.type == WordBlockType.QUOTE) {
                val barPaint = Paint().apply { color = Color.rgb(217, 56, 30) }
                page.canvas.drawRect(margin, y, margin + 3f, y + layout.height, barPaint)
            }
            page.canvas.save()
            page.canvas.translate(margin + indent, y)
            layout.draw(page.canvas)
            page.canvas.restore()
            y += layout.height + if (block.type == WordBlockType.HEADING_1) 12f else 8f
        }
        pdfDoc.finishPage(page)
    }

    private fun renderSpreadsheetToPdf(pdfDoc: PdfDocument, title: String, content: SpreadsheetContent) {
        val pageW = PaperSize.LETTER.heightPt // Landscape 792 x 612
        val pageH = PaperSize.LETTER.widthPt
        val margin = 32f
        val borderPaint = Paint().apply {
            color = Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerBg = Paint().apply { color = Color.rgb(237, 233, 224) }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 9.5f
            typeface = Typeface.SANS_SERIF
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        var pageNum = 1
        content.sheets.forEach { sheet ->
            val maxCols = max(1, (sheet.rows.maxOfOrNull { row -> row.indexOfLast { it.isNotEmpty() } + 1 } ?: 4).coerceAtLeast(4))
            val colW = ((pageW - margin * 2) / maxCols).coerceIn(50f, 150f)
            val rowH = 22f

            var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            page.canvas.drawColor(Color.WHITE)
            page.canvas.drawText("$title — ${sheet.name}", margin, margin + 12f, titlePaint)
            var y = margin + 26f

            sheet.rows.forEachIndexed { rIdx, row ->
                if (rIdx > 0 && row.all { it.isEmpty() } && rIdx > 10) return@forEachIndexed
                if (y + rowH > pageH - margin) {
                    pdfDoc.finishPage(page)
                    pageNum++
                    page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    page.canvas.drawColor(Color.WHITE)
                    y = margin
                }
                for (c in 0 until maxCols) {
                    val left = margin + c * colW
                    val rect = RectF(left, y, left + colW, y + rowH)
                    if (rIdx == 0) page.canvas.drawRect(rect, headerBg)
                    page.canvas.drawRect(rect, borderPaint)
                    val cellText = row.getOrElse(c) { "" }
                    if (cellText.isNotEmpty()) {
                        val clipped = if (cellText.length > 22) cellText.take(20) + "…" else cellText
                        page.canvas.drawText(clipped, left + 4f, y + 14.5f, textPaint)
                    }
                }
                y += rowH
            }
            pdfDoc.finishPage(page)
            pageNum++
        }
    }

    @Suppress("DEPRECATION")
    private fun renderPresentationToPdf(pdfDoc: PdfDocument, pres: PresentationContent) {
        val pageW = PaperSize.WIDE.widthPt
        val pageH = PaperSize.WIDE.heightPt
        pres.slides.forEachIndexed { idx, slide ->
            val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create())
            val canvas = page.canvas
            canvas.drawColor(slide.theme.bgColorArgb.toInt())

            val accentPaint = Paint().apply { color = slide.theme.accentArgb.toInt() }
            canvas.drawRect(0f, 0f, pageW.toFloat(), 10f, accentPaint)

            val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slide.theme.titleColorArgb.toInt()
                textSize = 28f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder
                .obtain(slide.title, 0, slide.title.length, titleTp, pageW - 96)
                .build()
            canvas.save()
            canvas.translate(48f, 52f)
            titleLayout.draw(canvas)
            canvas.restore()

            val bodyTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slide.theme.bodyColorArgb.toInt()
                textSize = 16f
                typeface = Typeface.SANS_SERIF
            }
            val bodyLayout = StaticLayout.Builder
                .obtain(slide.body, 0, slide.body.length, bodyTp, pageW - 96)
                .setLineSpacing(4f, 1.25f)
                .build()
            canvas.save()
            canvas.translate(48f, 64f + titleLayout.height + 20f)
            bodyLayout.draw(canvas)
            canvas.restore()

            pdfDoc.finishPage(page)
        }
    }

    @Suppress("DEPRECATION")
    private fun renderTextCodeToPdf(pdfDoc: PdfDocument, headerTitle: String, text: String) {
        val pageW = PaperSize.A4.widthPt
        val pageH = PaperSize.A4.heightPt
        val margin = 38f
        val contentW = (pageW - margin * 2).toInt()

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 94, 102)
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        val bodyTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
        }

        val lines = text.lines().ifEmpty { listOf("") }
        var pageNum = 1
        var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        page.canvas.drawColor(Color.WHITE)
        page.canvas.drawText(headerTitle, margin, margin, headerPaint)
        var y = margin + 18f

        lines.forEachIndexed { idx, line ->
            val numbered = String.format("%3d | %s", idx + 1, line)
            val layout = StaticLayout.Builder
                .obtain(numbered, 0, numbered.length, bodyTp, contentW)
                .build()
            if (y + layout.height > pageH - margin) {
                pdfDoc.finishPage(page)
                pageNum++
                page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                page.canvas.drawColor(Color.WHITE)
                y = margin
            }
            page.canvas.save()
            page.canvas.translate(margin, y)
            layout.draw(page.canvas)
            page.canvas.restore()
            y += layout.height + 2f
        }
        pdfDoc.finishPage(page)
    }

    private fun extractPrintableTextFromLegacyBinary(bytes: ByteArray): String {
        val sb = StringBuilder()
        val current = StringBuilder()
        for (b in bytes) {
            val ch = (b.toInt() and 0xFF).toChar()
            if (ch in ' '..'~' || ch == '\n' || ch == '\r' || ch == '\t') {
                current.append(ch)
            } else {
                if (current.length >= 5) {
                    sb.append(current).append('\n')
                }
                current.clear()
            }
        }
        if (current.length >= 5) sb.append(current)
        return sb.toString().ifBlank { "Imported document" }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }
}
