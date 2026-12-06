package com.example.model

import java.util.UUID

enum class BlankPageStyle(val label: String) {
    PLAIN("Blank"),
    RULED("Ruled"),
    GRID("Grid"),
    DOTTED("Dotted"),
}

enum class PaperSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4 (210×297 mm)", 595, 842),
    LETTER("US Letter (8.5×11 in)", 612, 792),
    WIDE("Slide 16:9", 842, 474),
}

sealed class PageSource {
    data class OriginalPage(
        val sourcePdfPath: String,
        val sourcePageIndex: Int,
    ) : PageSource()

    data class BlankPage(
        val style: BlankPageStyle,
        val widthPt: Int = PaperSize.A4.widthPt,
        val heightPt: Int = PaperSize.A4.heightPt,
    ) : PageSource()

    data class ImagePage(
        val imagePath: String,
        val widthPt: Int = PaperSize.A4.widthPt,
        val heightPt: Int = PaperSize.A4.heightPt,
    ) : PageSource()
}

data class PageSpec(
    val pageId: String = UUID.randomUUID().toString(),
    val source: PageSource,
    val rotationDegrees: Int = 0,
) {
    val normalizedRotation: Int
        get() = ((rotationDegrees % 360) + 360) % 360
}

data class NormPoint(
    val x: Float,
    val y: Float,
)

enum class AnnotationTool(val label: String) {
    VIEW("Read"),
    PEN("Pen"),
    HIGHLIGHTER("Highlight"),
    TEXT("Text"),
    SHAPE("Shape"),
    SIGNATURE("Sign"),
    STAMP("Stamp"),
    ERASER("Erase"),
}

enum class ShapeKind(val label: String) {
    RECTANGLE("Box"),
    OVAL("Circle"),
    LINE("Line"),
    ARROW("Arrow"),
}

enum class PaperFilter(val label: String) {
    ORIGINAL("Original"),
    SEPIA("Warm Sepia"),
    NIGHT("Night Ink"),
    HIGH_CONTRAST("Crisp B&W"),
}

enum class ScrollDirection(val label: String) {
    VERTICAL("Vertical"),
    SINGLE_PAGE("Page Flip"),
}

sealed class AnnotationItem {
    abstract val id: String

    data class InkStroke(
        override val id: String = UUID.randomUUID().toString(),
        val points: List<NormPoint>,
        val colorArgb: Long,
        val strokeWidthNorm: Float,
        val isHighlighter: Boolean = false,
    ) : AnnotationItem()

    data class TextNote(
        override val id: String = UUID.randomUUID().toString(),
        val x: Float,
        val y: Float,
        val text: String,
        val colorArgb: Long,
        val fontSizeNorm: Float = 0.026f,
        val hasBackground: Boolean = true,
    ) : AnnotationItem()

    data class ShapeAnnotation(
        override val id: String = UUID.randomUUID().toString(),
        val kind: ShapeKind,
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val colorArgb: Long,
        val strokeWidthNorm: Float = 0.0045f,
        val filled: Boolean = false,
    ) : AnnotationItem()

    data class SignatureAnnotation(
        override val id: String = UUID.randomUUID().toString(),
        val signatureId: String,
        val strokes: List<List<NormPoint>>,
        val x: Float,
        val y: Float,
        val width: Float = 0.28f,
        val height: Float = 0.10f,
        val colorArgb: Long,
    ) : AnnotationItem()

    data class StampAnnotation(
        override val id: String = UUID.randomUUID().toString(),
        val label: String,
        val colorArgb: Long,
        val x: Float,
        val y: Float,
        val width: Float = 0.24f,
        val height: Float = 0.075f,
    ) : AnnotationItem()

    data class ImageOverlayAnnotation(
        override val id: String = UUID.randomUUID().toString(),
        val imagePath: String,
        val x: Float,
        val y: Float,
        val width: Float = 0.28f,
        val height: Float = 0.20f,
    ) : AnnotationItem()
}

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val pageId: String,
    val pageNumberOneBased: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class SavedSignature(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val strokes: List<List<NormPoint>>,
    val colorArgb: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

data class PdfDocumentRecord(
    val id: String,
    val title: String,
    val primaryPdfPath: String,
    val fileSizeBytes: Long,
    val pages: List<PageSpec>,
    val annotationsByPage: Map<String, List<AnnotationItem>>,
    val bookmarks: List<BookmarkItem>,
    val lastOpenedPage: Int,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val docKind: DocKind = DocKind.PDF,
    val fileExtension: String = "pdf",
    val structuredContent: String = "",
)
