package com.example.model

import java.util.UUID

enum class DocKind(val label: String) {
    PDF("PDF"),
    DOCX("Word"),
    XLSX("Excel"),
    PPTX("Slides"),
    TEXT("Text & Code"),
}

enum class LibraryFilterCategory(val label: String) {
    ALL("All"),
    PDF_AI("PDF & AI"),
    OFFICE("Office"),
    CODE_TEXT("Code & Text"),
}

data class FileFormatPreset(
    val extension: String,
    val displayName: String,
    val subtitle: String,
    val kind: DocKind,
    val mimeType: String,
    val defaultTemplate: String = "",
)

object SupportedFormats {
    val presets: List<FileFormatPreset> = listOf(
        FileFormatPreset("pdf", "PDF Document", "Pages, annotations & sign", DocKind.PDF, "application/pdf"),
        FileFormatPreset("docx", "Word (.docx)", "Rich document & headings", DocKind.DOCX, "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        FileFormatPreset("xlsx", "Excel (.xlsx)", "Spreadsheet grid & formulas", DocKind.XLSX, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
        FileFormatPreset("pptx", "PowerPoint (.pptx)", "Slide deck & presenter", DocKind.PPTX, "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
        FileFormatPreset(
            extension = "ai",
            displayName = "Illustrator (.ai)",
            subtitle = "Visual Artboard (PDF-compatible .ai)",
            kind = DocKind.PDF,
            mimeType = "application/octet-stream",
            defaultTemplate = "",
        ),
        FileFormatPreset(
            extension = "txt",
            displayName = "Plain Text (.txt)",
            subtitle = "Notes & plain writing",
            kind = DocKind.TEXT,
            mimeType = "text/plain",
            defaultTemplate = "",
        ),
        FileFormatPreset(
            extension = "md",
            displayName = "Markdown (.md)",
            subtitle = "Formatted notes & docs",
            kind = DocKind.TEXT,
            mimeType = "text/markdown",
            defaultTemplate = "# Document Title\n\nWrite your notes here...\n\n- Key point 1\n- Key point 2\n",
        ),
        FileFormatPreset(
            extension = "html",
            displayName = "HTML (.html)",
            subtitle = "Web page + live preview",
            kind = DocKind.TEXT,
            mimeType = "text/html",
            defaultTemplate = "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n  <title>Document</title>\n  <style>\n    body { font-family: sans-serif; padding: 24px; line-height: 1.6; }\n    h1 { color: #D9381E; }\n  </style>\n</head>\n<body>\n  <h1>Hello FolioPDF</h1>\n  <p>Edit this HTML and tap Preview to view it live.</p>\n</body>\n</html>\n",
        ),
        FileFormatPreset(
            extension = "json",
            displayName = "JSON (.json)",
            subtitle = "Structured data + format",
            kind = DocKind.TEXT,
            mimeType = "application/json",
            defaultTemplate = "{\n  \"name\": \"FolioPDF\",\n  \"version\": 1,\n  \"active\": true,\n  \"items\": [\n    \"document\",\n    \"spreadsheet\"\n  ]\n}\n",
        ),
        FileFormatPreset(
            extension = "xml",
            displayName = "XML (.xml)",
            subtitle = "Markup & Android config",
            kind = DocKind.TEXT,
            mimeType = "application/xml",
            defaultTemplate = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<document>\n  <title>Untitled XML</title>\n  <status>draft</status>\n</document>\n",
        ),
        FileFormatPreset(
            extension = "java",
            displayName = "Java (.java)",
            subtitle = "Java class source",
            kind = DocKind.TEXT,
            mimeType = "text/x-java-source",
            defaultTemplate = "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello, World!\");\n    }\n}\n",
        ),
        FileFormatPreset(
            extension = "js",
            displayName = "JavaScript (.js)",
            subtitle = "JS script & module",
            kind = DocKind.TEXT,
            mimeType = "application/javascript",
            defaultTemplate = "function greet(name) {\n  return `Hello, ${'$'}{name}!`;\n}\n\nconsole.log(greet(\"FolioPDF\"));\n",
        ),
        FileFormatPreset(
            extension = "kt",
            displayName = "Kotlin (.kt)",
            subtitle = "Kotlin source file",
            kind = DocKind.TEXT,
            mimeType = "text/x-kotlin",
            defaultTemplate = "fun main() {\n    val message = \"Hello from FolioPDF\"\n    println(message)\n}\n",
        ),
        FileFormatPreset(
            extension = "py",
            displayName = "Python (.py)",
            subtitle = "Python script",
            kind = DocKind.TEXT,
            mimeType = "text/x-python",
            defaultTemplate = "def main():\n    print(\"Hello from FolioPDF\")\n\nif __name__ == \"__main__\":\n    main()\n",
        ),
        FileFormatPreset(
            extension = "css",
            displayName = "CSS (.css)",
            subtitle = "Stylesheet rules",
            kind = DocKind.TEXT,
            mimeType = "text/css",
            defaultTemplate = "body {\n  margin: 0;\n  font-family: system-ui, sans-serif;\n  color: #1a1c1e;\n}\n",
        ),
        FileFormatPreset(
            extension = "csv",
            displayName = "CSV (.csv)",
            subtitle = "Comma-separated sheet",
            kind = DocKind.XLSX,
            mimeType = "text/csv",
        ),
        FileFormatPreset(
            extension = "sql",
            displayName = "SQL (.sql)",
            subtitle = "Database queries",
            kind = DocKind.TEXT,
            mimeType = "application/sql",
            defaultTemplate = "SELECT id, title, updated_at\nFROM documents\nORDER BY updated_at DESC;\n",
        ),
        FileFormatPreset(
            extension = "yaml",
            displayName = "YAML (.yaml)",
            subtitle = "Config & manifest",
            kind = DocKind.TEXT,
            mimeType = "text/yaml",
            defaultTemplate = "name: folio-project\nversion: 1.0.0\nsettings:\n  autosave: true\n",
        ),
    )

    fun resolveKindForExtension(ext: String): DocKind {
        return when (ext.lowercase().trimStart('.')) {
            "pdf", "ai" -> DocKind.PDF
            "docx", "doc" -> DocKind.DOCX
            "xlsx", "xls", "csv", "tsv" -> DocKind.XLSX
            "pptx", "ppt" -> DocKind.PPTX
            else -> DocKind.TEXT
        }
    }

    fun mimeTypeForExtension(ext: String): String {
        val clean = ext.lowercase().trimStart('.')
        return presets.find { it.extension == clean }?.mimeType ?: "text/plain"
    }
}

// Word (.docx) structured content
enum class WordBlockType(val label: String) {
    HEADING_1("H1"),
    HEADING_2("H2"),
    PARAGRAPH("Body"),
    BULLET("Bullet"),
    QUOTE("Quote"),
}

data class WordBlock(
    val id: String = UUID.randomUUID().toString(),
    val type: WordBlockType = WordBlockType.PARAGRAPH,
    val text: String = "",
)

data class WordDocumentContent(
    val blocks: List<WordBlock> = listOf(
        WordBlock(type = WordBlockType.HEADING_1, text = "Untitled Document"),
        WordBlock(type = WordBlockType.PARAGRAPH, text = ""),
    ),
)

// Excel (.xlsx / .csv) structured content
data class SpreadsheetSheet(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Sheet1",
    val rows: List<List<String>>,
)

data class SpreadsheetContent(
    val sheets: List<SpreadsheetSheet>,
) {
    companion object {
        fun createEmpty(rows: Int = 14, cols: Int = 6): SpreadsheetContent {
            val emptyGrid = List(rows) { List(cols) { "" } }
            return SpreadsheetContent(listOf(SpreadsheetSheet(name = "Sheet1", rows = emptyGrid)))
        }
    }
}

// PowerPoint (.pptx) structured content
enum class SlideTheme(
    val label: String,
    val bgColorArgb: Long,
    val titleColorArgb: Long,
    val bodyColorArgb: Long,
    val accentArgb: Long,
) {
    CLASSIC_WHITE("Classic", 0xFFFFFFFFL, 0xFF1A1C1EL, 0xFF3E434CL, 0xFFD9381EL),
    WARM_CREAM("Editorial", 0xFFFBF8F1L, 0xFF1A1C1EL, 0xFF4A4E57L, 0xFF235789L),
    MIDNIGHT_NAVY("Midnight", 0xFF172030L, 0xFFF7F5F0L, 0xFFCFD8E6L, 0xFFFF6B57L),
    FOREST_SLATE("Sage Desk", 0xFF142821L, 0xFFF5F7F2L, 0xFFCDE0D5L, 0xFF6CD4A4L),
}

data class PresentationSlide(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Slide Title",
    val body: String = "• Key point one\n• Key point two",
    val theme: SlideTheme = SlideTheme.CLASSIC_WHITE,
)

data class PresentationContent(
    val slides: List<PresentationSlide> = listOf(
        PresentationSlide(
            title = "Presentation Title",
            body = "Subtitle or overview notes",
            theme = SlideTheme.WARM_CREAM,
        ),
        PresentationSlide(
            title = "Key Takeaways",
            body = "• First point\n• Second point\n• Third point",
            theme = SlideTheme.CLASSIC_WHITE,
        ),
    ),
)
