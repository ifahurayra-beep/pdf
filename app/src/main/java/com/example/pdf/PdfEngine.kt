package com.example.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.FileProvider
import com.example.model.AnnotationItem
import com.example.model.BlankPageStyle
import com.example.model.NormPoint
import com.example.model.PageSource
import com.example.model.PageSpec
import com.example.model.PaperSize
import com.example.model.ShapeKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class ImportedPdfInfo(
    val id: String,
    val title: String,
    val localPdfPath: String,
    val fileSizeBytes: Long,
    val pages: List<PageSpec>,
)

data class PageDimensions(
    val widthPt: Int,
    val heightPt: Int,
)

class PdfEngine(private val context: Context) {

    private val renderMutex = Mutex()
    private val docsDir: File by lazy {
        File(context.filesDir, "documents").apply { mkdirs() }
    }
    private val assetsDir: File by lazy {
        File(docsDir, "assets").apply { mkdirs() }
    }
    private val exportsDir: File by lazy {
        File(context.cacheDir, "exports").apply { mkdirs() }
    }

    // Memory-safe LRU bitmap cache (up to ~36MB)
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
    private val cacheSizeKb = min(36 * 1024, maxMemoryKb / 6)
    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun clearCacheForDocument(docPages: List<PageSpec>) {
        val pageIds = docPages.map { it.pageId }.toSet()
        val snapshot = bitmapCache.snapshot().keys
        for (key in snapshot) {
            if (pageIds.any { key.startsWith(it) }) {
                bitmapCache.remove(key)
            }
        }
    }

    suspend fun importPdfFromUri(uri: Uri): ImportedPdfInfo = withContext(Dispatchers.IO) {
        val docId = UUID.randomUUID().toString()
        val displayName = queryDisplayName(uri) ?: "Document_${System.currentTimeMillis() % 10000}.pdf"
        val cleanTitle = displayName.removeSuffix(".pdf").removeSuffix(".PDF")
        val destFile = File(docsDir, "$docId.pdf")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to open selected PDF stream.")

        val pageCount = inspectPdfPageCount(destFile)
        if (pageCount <= 0) {
            destFile.delete()
            error("The selected file has no readable PDF pages.")
        }

        val pages = (0 until pageCount).map { idx ->
            PageSpec(
                source = PageSource.OriginalPage(
                    sourcePdfPath = destFile.absolutePath,
                    sourcePageIndex = idx,
                ),
            )
        }

        ImportedPdfInfo(
            id = docId,
            title = cleanTitle,
            localPdfPath = destFile.absolutePath,
            fileSizeBytes = destFile.length(),
            pages = pages,
        )
    }

    suspend fun importMergePages(uri: Uri): List<PageSpec> = withContext(Dispatchers.IO) {
        val mergeId = UUID.randomUUID().toString()
        val destFile = File(docsDir, "merge_$mergeId.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to read PDF for merging.")

        val pageCount = inspectPdfPageCount(destFile)
        if (pageCount <= 0) {
            destFile.delete()
            error("Selected merge PDF contains no pages.")
        }

        (0 until pageCount).map { idx ->
            PageSpec(
                source = PageSource.OriginalPage(
                    sourcePdfPath = destFile.absolutePath,
                    sourcePageIndex = idx,
                ),
            )
        }
    }

    suspend fun createBlankPdf(
        title: String,
        style: BlankPageStyle,
        pageCount: Int,
        paperSize: PaperSize,
    ): ImportedPdfInfo = withContext(Dispatchers.IO) {
        val docId = UUID.randomUUID().toString()
        val destFile = File(docsDir, "$docId.pdf")
        val safeCount = pageCount.coerceIn(1, 50)

        val pdfDoc = PdfDocument()
        try {
            for (i in 0 until safeCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    paperSize.widthPt,
                    paperSize.heightPt,
                    i + 1,
                ).create()
                val page = pdfDoc.startPage(pageInfo)
                drawBlankStationery(page.canvas, paperSize.widthPt.toFloat(), paperSize.heightPt.toFloat(), style)
                pdfDoc.finishPage(page)
            }
            FileOutputStream(destFile).use { out ->
                pdfDoc.writeTo(out)
            }
        } finally {
            pdfDoc.close()
        }

        val pages = (0 until safeCount).map {
            PageSpec(
                source = PageSource.BlankPage(
                    style = style,
                    widthPt = paperSize.widthPt,
                    heightPt = paperSize.heightPt,
                ),
            )
        }

        ImportedPdfInfo(
            id = docId,
            title = title.ifBlank { "Untitled Folio" },
            localPdfPath = destFile.absolutePath,
            fileSizeBytes = destFile.length(),
            pages = pages,
        )
    }

    suspend fun createPdfFromImages(
        title: String,
        imageUris: List<Uri>,
    ): ImportedPdfInfo = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) error("No images selected.")
        val docId = UUID.randomUUID().toString()
        val destFile = File(docsDir, "$docId.pdf")
        val pageSpecs = mutableListOf<PageSpec>()

        val pdfDoc = PdfDocument()
        try {
            imageUris.forEachIndexed { idx, uri ->
                val savedAssetPath = importImageAssetInternal(uri)
                val bitmap = decodeSampledBitmap(savedAssetPath, 1600)
                val pageWidth = PaperSize.A4.widthPt
                val pageHeight = PaperSize.A4.heightPt
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val page = pdfDoc.startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                if (bitmap != null) {
                    drawBitmapFitCenter(page.canvas, bitmap, pageWidth.toFloat(), pageHeight.toFloat(), marginPt = 24f)
                    bitmap.recycle()
                }
                pdfDoc.finishPage(page)
                pageSpecs.add(
                    PageSpec(
                        source = PageSource.ImagePage(
                            imagePath = savedAssetPath,
                            widthPt = pageWidth,
                            heightPt = pageHeight,
                        ),
                    ),
                )
            }
            FileOutputStream(destFile).use { out ->
                pdfDoc.writeTo(out)
            }
        } finally {
            pdfDoc.close()
        }

        ImportedPdfInfo(
            id = docId,
            title = title.ifBlank { "Scanned Photos" },
            localPdfPath = destFile.absolutePath,
            fileSizeBytes = destFile.length(),
            pages = pageSpecs,
        )
    }

    suspend fun importImageAsset(uri: Uri): String = withContext(Dispatchers.IO) {
        importImageAssetInternal(uri)
    }

    private fun importImageAssetInternal(uri: Uri): String {
        val assetFile = File(assetsDir, "${UUID.randomUUID()}.jpg")
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, boundsOpts)
            val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
            var sample = 1
            while (maxDim / sample > 2048) sample *= 2

            context.contentResolver.openInputStream(uri)?.use { stream2 ->
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeStream(stream2, null, decodeOpts)
            }
        } ?: error("Could not decode selected image.")

        FileOutputStream(assetFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bitmap.recycle()
        return assetFile.absolutePath
    }

    private fun inspectPdfPageCount(file: File): Int {
        if (!file.exists()) return 0
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.pageCount
            }
        }
    }

    suspend fun getPageDimensions(pageSpec: PageSpec): PageDimensions = withContext(Dispatchers.IO) {
        val raw = when (val src = pageSpec.source) {
            is PageSource.BlankPage -> PageDimensions(src.widthPt, src.heightPt)
            is PageSource.ImagePage -> PageDimensions(src.widthPt, src.heightPt)
            is PageSource.OriginalPage -> {
                val file = File(src.sourcePdfPath)
                if (!file.exists()) {
                    PageDimensions(PaperSize.A4.widthPt, PaperSize.A4.heightPt)
                } else {
                    renderMutex.withLock {
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                val idx = src.sourcePageIndex.coerceIn(0, max(0, renderer.pageCount - 1))
                                renderer.openPage(idx).use { page ->
                                    PageDimensions(page.width, page.height)
                                }
                            }
                        }
                    }
                }
            }
        }
        val rot = pageSpec.normalizedRotation
        if (rot == 90 || rot == 270) {
            PageDimensions(raw.heightPt, raw.widthPt)
        } else {
            raw
        }
    }

    suspend fun renderPageBitmap(
        pageSpec: PageSpec,
        targetWidthPx: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val clampedWidth = targetWidthPx.coerceIn(140, 2200)
        val cacheKey = "${pageSpec.pageId}_${pageSpec.normalizedRotation}_$clampedWidth"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        val rendered = when (val src = pageSpec.source) {
            is PageSource.OriginalPage -> renderOriginalPdfPage(src, pageSpec.normalizedRotation, clampedWidth)
            is PageSource.BlankPage -> renderBlankPageBitmap(src, pageSpec.normalizedRotation, clampedWidth)
            is PageSource.ImagePage -> renderImagePageBitmap(src, pageSpec.normalizedRotation, clampedWidth)
        }

        if (rendered != null) {
            bitmapCache.put(cacheKey, rendered)
        }
        rendered
    }

    private suspend fun renderOriginalPdfPage(
        src: PageSource.OriginalPage,
        rotationDegrees: Int,
        targetWidthPx: Int,
    ): Bitmap? {
        val file = File(src.sourcePdfPath)
        if (!file.exists()) return null

        val rawBitmap = renderMutex.withLock {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (src.sourcePageIndex !in 0 until renderer.pageCount) return null
                    renderer.openPage(src.sourcePageIndex).use { page ->
                        val isRotatedSwap = rotationDegrees == 90 || rotationDegrees == 270
                        val unrotatedTargetW = if (isRotatedSwap) {
                            (targetWidthPx * (page.width.toFloat() / max(1, page.height))).roundToInt()
                        } else {
                            targetWidthPx
                        }.coerceAtLeast(100)
                        val unrotatedTargetH = (unrotatedTargetW * (page.height.toFloat() / max(1, page.width)))
                            .roundToInt()
                            .coerceAtLeast(100)

                        val bmp = Bitmap.createBitmap(unrotatedTargetW, unrotatedTargetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }

        return rotateBitmapIfNeeded(rawBitmap, rotationDegrees)
    }

    private fun renderBlankPageBitmap(
        src: PageSource.BlankPage,
        rotationDegrees: Int,
        targetWidthPx: Int,
    ): Bitmap {
        val aspect = src.heightPt.toFloat() / max(1, src.widthPt)
        val w = targetWidthPx
        val h = (w * aspect).roundToInt().coerceAtLeast(100)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawBlankStationery(canvas, w.toFloat(), h.toFloat(), src.style)
        return rotateBitmapIfNeeded(bmp, rotationDegrees)
    }

    private fun renderImagePageBitmap(
        src: PageSource.ImagePage,
        rotationDegrees: Int,
        targetWidthPx: Int,
    ): Bitmap {
        val aspect = src.heightPt.toFloat() / max(1, src.widthPt)
        val w = targetWidthPx
        val h = (w * aspect).roundToInt().coerceAtLeast(100)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val img = decodeSampledBitmap(src.imagePath, max(w, h))
        if (img != null) {
            drawBitmapFitCenter(canvas, img, w.toFloat(), h.toFloat(), marginPt = w * 0.03f)
            img.recycle()
        }
        return rotateBitmapIfNeeded(bmp, rotationDegrees)
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
        val norm = ((rotationDegrees % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    suspend fun exportDocumentToPdf(
        pages: List<PageSpec>,
        annotationsByPage: Map<String, List<AnnotationItem>>,
        outputFileName: String,
    ): File = withContext(Dispatchers.IO) {
        val safeName = outputFileName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "FolioExport" }
        val destFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.pdf")
        val pdfDoc = PdfDocument()

        try {
            pages.forEachIndexed { index, pageSpec ->
                val dims = getPageDimensions(pageSpec)
                val pageInfo = PdfDocument.PageInfo.Builder(dims.widthPt, dims.heightPt, index + 1).create()
                val pdfPage = pdfDoc.startPage(pageInfo)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)

                val w = dims.widthPt.toFloat()
                val h = dims.heightPt.toFloat()

                when (val src = pageSpec.source) {
                    is PageSource.OriginalPage -> {
                        val hiResWidth = (dims.widthPt * 2.2f).roundToInt().coerceIn(800, 2000)
                        val rendered = renderOriginalPdfPage(src, pageSpec.normalizedRotation, hiResWidth)
                        if (rendered != null) {
                            canvas.drawBitmap(rendered, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
                            rendered.recycle()
                        }
                    }
                    is PageSource.BlankPage -> {
                        val raw = renderBlankPageBitmap(src, pageSpec.normalizedRotation, (dims.widthPt * 2f).roundToInt())
                        canvas.drawBitmap(raw, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
                        raw.recycle()
                    }
                    is PageSource.ImagePage -> {
                        val raw = renderImagePageBitmap(src, pageSpec.normalizedRotation, (dims.widthPt * 2f).roundToInt())
                        canvas.drawBitmap(raw, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
                        raw.recycle()
                    }
                }

                val annotations = annotationsByPage[pageSpec.pageId].orEmpty()
                drawAnnotationsOnCanvas(canvas, w, h, annotations)
                pdfDoc.finishPage(pdfPage)
            }

            FileOutputStream(destFile).use { out ->
                pdfDoc.writeTo(out)
            }
        } finally {
            pdfDoc.close()
        }
        destFile
    }

    suspend fun copyFileToUri(sourceFile: File, targetUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: error("Failed to write to destination file.")
    }

    fun buildSharePdfIntent(pdfFile: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$title.pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun drawBlankStationery(
        canvas: Canvas,
        width: Float,
        height: Float,
        style: BlankPageStyle,
    ) {
        canvas.drawColor(Color.WHITE)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(48, 35, 87, 137)
            strokeWidth = max(1f, width * 0.0014f)
        }
        when (style) {
            BlankPageStyle.PLAIN -> Unit
            BlankPageStyle.RULED -> {
                val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(72, 217, 56, 30)
                    strokeWidth = max(1.2f, width * 0.0018f)
                }
                val marginX = width * 0.11f
                canvas.drawLine(marginX, 0f, marginX, height, marginPaint)
                val step = height / 30f
                var y = step * 2.5f
                while (y < height - step) {
                    canvas.drawLine(width * 0.04f, y, width * 0.96f, y, linePaint)
                    y += step
                }
            }
            BlankPageStyle.GRID -> {
                val step = width / 22f
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height, linePaint)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, linePaint)
                    y += step
                }
            }
            BlankPageStyle.DOTTED -> {
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(90, 90, 94, 102)
                }
                val step = width / 22f
                val radius = max(1.2f, width * 0.0022f)
                var y = step
                while (y < height - step * 0.5f) {
                    var x = step
                    while (x < width - step * 0.5f) {
                        canvas.drawCircle(x, y, radius, dotPaint)
                        x += step
                    }
                    y += step
                }
            }
        }
    }

    private fun drawAnnotationsOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        annotations: List<AnnotationItem>,
    ) {
        for (item in annotations) {
            when (item) {
                is AnnotationItem.InkStroke -> drawInkStroke(canvas, width, height, item)
                is AnnotationItem.ShapeAnnotation -> drawShape(canvas, width, height, item)
                is AnnotationItem.TextNote -> drawTextNote(canvas, width, height, item)
                is AnnotationItem.SignatureAnnotation -> drawSignature(canvas, width, height, item)
                is AnnotationItem.StampAnnotation -> drawStamp(canvas, width, height, item)
                is AnnotationItem.ImageOverlayAnnotation -> drawImageOverlay(canvas, width, height, item)
            }
        }
    }

    private fun drawInkStroke(canvas: Canvas, width: Float, height: Float, stroke: AnnotationItem.InkStroke) {
        if (stroke.points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val baseColor = stroke.colorArgb.toInt()
            color = if (stroke.isHighlighter) {
                Color.argb(95, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            } else {
                baseColor
            }
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (stroke.strokeWidthNorm * width).coerceAtLeast(1.5f)
        }
        if (stroke.points.size == 1) {
            val p = stroke.points.first()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(p.x * width, p.y * height, paint.strokeWidth / 2f, paint)
            return
        }
        val path = Path()
        val first = stroke.points.first()
        path.moveTo(first.x * width, first.y * height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * width
            val midY = ((prev.y + curr.y) * 0.5f) * height
            path.quadTo(prev.x * width, prev.y * height, midX, midY)
        }
        val last = stroke.points.last()
        path.lineTo(last.x * width, last.y * height)
        canvas.drawPath(path, paint)
    }

    private fun drawShape(canvas: Canvas, width: Float, height: Float, shape: AnnotationItem.ShapeAnnotation) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shape.colorArgb.toInt()
            strokeWidth = (shape.strokeWidthNorm * width).coerceAtLeast(1.5f)
            style = if (shape.filled && (shape.kind == ShapeKind.RECTANGLE || shape.kind == ShapeKind.OVAL)) {
                Paint.Style.FILL
            } else {
                Paint.Style.STROKE
            }
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (shape.filled) alpha = 75
        }
        val sx = shape.startX * width
        val sy = shape.startY * height
        val ex = shape.endX * width
        val ey = shape.endY * height
        val rect = RectF(min(sx, ex), min(sy, ey), max(sx, ex), max(sy, ey))

        when (shape.kind) {
            ShapeKind.RECTANGLE -> canvas.drawRect(rect, paint)
            ShapeKind.OVAL -> canvas.drawOval(rect, paint)
            ShapeKind.LINE -> canvas.drawLine(sx, sy, ex, ey, paint)
            ShapeKind.ARROW -> {
                canvas.drawLine(sx, sy, ex, ey, paint)
                val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                val headLen = max(12f, width * 0.025f)
                val angle1 = angle - Math.PI / 6.0
                val angle2 = angle + Math.PI / 6.0
                canvas.drawLine(
                    ex,
                    ey,
                    (ex - headLen * cos(angle1)).toFloat(),
                    (ey - headLen * sin(angle1)).toFloat(),
                    paint,
                )
                canvas.drawLine(
                    ex,
                    ey,
                    (ex - headLen * cos(angle2)).toFloat(),
                    (ey - headLen * sin(angle2)).toFloat(),
                    paint,
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun drawTextNote(canvas: Canvas, width: Float, height: Float, note: AnnotationItem.TextNote) {
        val fontSizePx = (note.fontSizeNorm * width).coerceAtLeast(10f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = note.colorArgb.toInt()
            textSize = fontSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val maxTextWidth = (width * 0.58f).roundToInt().coerceAtLeast(80)
        val layout = StaticLayout.Builder
            .obtain(note.text, 0, note.text.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

        var actualMaxLine = 0f
        for (i in 0 until layout.lineCount) {
            actualMaxLine = max(actualMaxLine, layout.getLineWidth(i))
        }
        val boxW = max(actualMaxLine, 24f)
        val boxH = layout.height.toFloat()
        val xPx = note.x * width
        val yPx = note.y * height

        if (note.hasBackground) {
            val padH = fontSizePx * 0.45f
            val padV = fontSizePx * 0.30f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(232, 255, 251, 232)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 214, 208, 196)
                style = Paint.Style.STROKE
                strokeWidth = max(1f, width * 0.0015f)
            }
            val bgRect = RectF(xPx - padH, yPx - padV, xPx + boxW + padH, yPx + boxH + padV)
            canvas.drawRoundRect(bgRect, fontSizePx * 0.3f, fontSizePx * 0.3f, bgPaint)
            canvas.drawRoundRect(bgRect, fontSizePx * 0.3f, fontSizePx * 0.3f, borderPaint)
        }

        canvas.save()
        canvas.translate(xPx, yPx)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawSignature(canvas: Canvas, width: Float, height: Float, sig: AnnotationItem.SignatureAnnotation) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sig.colorArgb.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = max(1.8f, width * 0.0038f)
        }
        val boxLeft = sig.x * width
        val boxTop = sig.y * height
        val boxW = sig.width * width
        val boxH = sig.height * height

        for (stroke in sig.strokes) {
            if (stroke.size < 2) continue
            val path = Path()
            path.moveTo(boxLeft + stroke.first().x * boxW, boxTop + stroke.first().y * boxH)
            for (i in 1 until stroke.size) {
                val p = stroke[i]
                path.lineTo(boxLeft + p.x * boxW, boxTop + p.y * boxH)
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawStamp(canvas: Canvas, width: Float, height: Float, stamp: AnnotationItem.StampAnnotation) {
        val left = stamp.x * width
        val top = stamp.y * height
        val rect = RectF(left, top, left + stamp.width * width, top + stamp.height * height)
        val baseColor = stamp.colorArgb.toInt()

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(26, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = baseColor
            style = Paint.Style.STROKE
            strokeWidth = max(2f, width * 0.0035f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = baseColor
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = (rect.height() * 0.46f).coerceAtLeast(10f)
        }
        val radius = rect.height() * 0.18f
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val textBounds = Rect()
        textPaint.getTextBounds(stamp.label, 0, stamp.label.length, textBounds)
        canvas.drawText(
            stamp.label,
            rect.centerX(),
            rect.centerY() - textBounds.exactCenterY(),
            textPaint,
        )
    }

    private fun drawImageOverlay(canvas: Canvas, width: Float, height: Float, imgItem: AnnotationItem.ImageOverlayAnnotation) {
        val bmp = decodeSampledBitmap(imgItem.imagePath, 1024) ?: return
        val left = imgItem.x * width
        val top = imgItem.y * height
        val rect = RectF(left, top, left + imgItem.width * width, top + imgItem.height * height)
        canvas.drawBitmap(bmp, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
        bmp.recycle()
    }

    private fun drawBitmapFitCenter(canvas: Canvas, bitmap: Bitmap, pageW: Float, pageH: Float, marginPt: Float) {
        val availW = max(10f, pageW - marginPt * 2f)
        val availH = max(10f, pageH - marginPt * 2f)
        val scale = min(availW / bitmap.width, availH / bitmap.height)
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun decodeSampledBitmap(path: String, maxDimPx: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        val largest = max(opts.outWidth, opts.outHeight)
        var sample = 1
        while (largest / sample > maxDimPx) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(path, decodeOpts)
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
