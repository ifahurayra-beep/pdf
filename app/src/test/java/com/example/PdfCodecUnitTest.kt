package com.example

import com.example.model.AnnotationItem
import com.example.model.BlankPageStyle
import com.example.model.DocKind
import com.example.model.NormPoint
import com.example.model.PageSource
import com.example.model.PageSpec
import com.example.model.PaperSize
import com.example.model.ShapeKind
import com.example.model.SupportedFormats
import com.example.pdf.OfficeAndFileCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfCodecUnitTest {

    @Test
    fun `page spec normalizes positive and negative rotations`() {
        val p0 = PageSpec(source = PageSource.BlankPage(BlankPageStyle.PLAIN), rotationDegrees = 0)
        val p90 = PageSpec(source = PageSource.BlankPage(BlankPageStyle.RULED), rotationDegrees = 450)
        val pNeg = PageSpec(source = PageSource.BlankPage(BlankPageStyle.GRID), rotationDegrees = -90)

        assertEquals(0, p0.normalizedRotation)
        assertEquals(90, p90.normalizedRotation)
        assertEquals(270, pNeg.normalizedRotation)
    }

    @Test
    fun `paper sizes match standard PDF point dimensions`() {
        assertEquals(595, PaperSize.A4.widthPt)
        assertEquals(842, PaperSize.A4.heightPt)
        assertEquals(612, PaperSize.LETTER.widthPt)
        assertEquals(792, PaperSize.LETTER.heightPt)
    }

    @Test
    fun `annotation models preserve normalized coordinates and styles`() {
        val ink = AnnotationItem.InkStroke(
            points = listOf(NormPoint(0.1f, 0.2f), NormPoint(0.6f, 0.7f)),
            colorArgb = 0xFFD9381EL,
            strokeWidthNorm = 0.0055f,
            isHighlighter = false,
        )
        val shape = AnnotationItem.ShapeAnnotation(
            kind = ShapeKind.ARROW,
            startX = 0.2f,
            startY = 0.2f,
            endX = 0.8f,
            endY = 0.4f,
            colorArgb = 0xFF235789L,
        )
        assertEquals(2, ink.points.size)
        assertTrue(!ink.isHighlighter)
        assertEquals(ShapeKind.ARROW, shape.kind)
    }

    @Test
    fun `supported formats resolve office code and pdf kinds accurately`() {
        assertEquals(DocKind.PDF, SupportedFormats.resolveKindForExtension("pdf"))
        assertEquals(DocKind.DOCX, SupportedFormats.resolveKindForExtension("docx"))
        assertEquals(DocKind.DOCX, SupportedFormats.resolveKindForExtension("doc"))
        assertEquals(DocKind.XLSX, SupportedFormats.resolveKindForExtension("xlsx"))
        assertEquals(DocKind.XLSX, SupportedFormats.resolveKindForExtension("csv"))
        assertEquals(DocKind.PPTX, SupportedFormats.resolveKindForExtension("pptx"))
        assertEquals(DocKind.PPTX, SupportedFormats.resolveKindForExtension("ppt"))
        assertEquals(DocKind.TEXT, SupportedFormats.resolveKindForExtension("java"))
        assertEquals(DocKind.TEXT, SupportedFormats.resolveKindForExtension("js"))
        assertEquals(DocKind.TEXT, SupportedFormats.resolveKindForExtension("json"))
        assertEquals(DocKind.TEXT, SupportedFormats.resolveKindForExtension("xml"))
        assertEquals(DocKind.TEXT, SupportedFormats.resolveKindForExtension("html"))
        assertEquals(DocKind.PDF, SupportedFormats.resolveKindForExtension("ai"))
        assertEquals("application/octet-stream", SupportedFormats.mimeTypeForExtension("ai"))
        assertEquals("application/pdf", SupportedFormats.mimeTypeForExtension("pdf"))
    }

    @Test
    fun `csv round trip and column naming work properly`() {
        assertEquals("A", OfficeAndFileCodec.colIndexToName(0))
        assertEquals("Z", OfficeAndFileCodec.colIndexToName(25))
        assertEquals("AA", OfficeAndFileCodec.colIndexToName(26))

        val csvInput = "Item,Qty,\"Note, Extra\"\nPen,10,\"Red, blue\"\n"
        val parsed = OfficeAndFileCodec.parseCsv(csvInput)
        val output = OfficeAndFileCodec.toCsv(parsed)
        assertTrue(output.contains("\"Note, Extra\""))
        assertTrue(output.contains("\"Red, blue\""))
    }
}
