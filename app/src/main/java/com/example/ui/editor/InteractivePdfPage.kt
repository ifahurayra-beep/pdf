package com.example.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AnnotationItem
import com.example.model.AnnotationTool
import com.example.model.NormPoint
import com.example.model.PageSpec
import com.example.model.PaperFilter
import com.example.model.ShapeKind
import com.example.pdf.PageDimensions
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class InlineTextDraft(
    val draftKey: String,
    val pageId: String,
    val existingNoteId: String?,
    val x: Float,
    val y: Float,
    val text: String,
    val colorArgb: Long,
    val fontSizeNorm: Float,
    val hasBackground: Boolean,
)

@Composable
fun InteractivePdfPage(
    pageSpec: PageSpec,
    pageIndex: Int,
    annotations: List<AnnotationItem>,
    activeTool: AnnotationTool,
    selectedShapeKind: ShapeKind,
    selectedColorArgb: Long,
    selectedHighlightColorArgb: Long,
    penStrokeWidthNorm: Float,
    highlighterStrokeWidthNorm: Float,
    shapeFilled: Boolean,
    paperFilter: PaperFilter,
    zoomScale: Float,
    renderWidthPx: Int,
    activeInlineDraft: InlineTextDraft?,
    onInlineDraftChange: (InlineTextDraft) -> Unit,
    onCommitInlineDraft: () -> Unit,
    loadBitmap: suspend (PageSpec, Int) -> Bitmap?,
    loadDimensions: suspend (PageSpec) -> PageDimensions,
    onAddAnnotation: (AnnotationItem) -> Unit,
    onMoveAnnotation: (AnnotationItem) -> Unit,
    onTapPlaceText: (NormPoint) -> Unit,
    onTapEditTextNote: (AnnotationItem.TextNote) -> Unit,
    onTapPlaceSignature: (NormPoint) -> Unit,
    onTapPlaceStampOrImage: (NormPoint) -> Unit,
    onEraseAnnotation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensions by produceState(
        initialValue = PageDimensions(595, 842),
        key1 = pageSpec.pageId,
        key2 = pageSpec.normalizedRotation,
    ) {
        value = loadDimensions(pageSpec)
    }

    val effectiveWidth = (renderWidthPx * zoomScale.coerceIn(1f, 2.2f)).roundToInt().coerceIn(400, 2000)
    val pageBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = pageSpec.pageId,
        key2 = pageSpec.normalizedRotation,
        key3 = effectiveWidth,
    ) {
        value = loadBitmap(pageSpec, effectiveWidth)
    }

    val aspectRatio = (dimensions.widthPt.toFloat() / max(1, dimensions.heightPt)).coerceIn(0.35f, 2.5f)
    val colorFilter = remember(paperFilter) { buildPaperColorFilter(paperFilter) }
    val textMeasurer = rememberTextMeasurer()

    // Live drawing states
    val liveStrokePoints = remember { mutableStateListOf<NormPoint>() }
    var liveShapeStart by remember { mutableStateOf<NormPoint?>(null) }
    var liveShapeEnd by remember { mutableStateOf<NormPoint?>(null) }
    var draggingMovableId by remember { mutableStateOf<String?>(null) }
    var lastDragNorm by remember { mutableStateOf<NormPoint?>(null) }

    // Cache decoded overlay images
    val overlayImages = remember(annotations) {
        annotations.filterIsInstance<AnnotationItem.ImageOverlayAnnotation>()
            .mapNotNull { overlay ->
                val bmp = BitmapFactory.decodeFile(overlay.imagePath)?.asImageBitmap()
                if (bmp != null) overlay.imagePath to bmp else null
            }
            .toMap()
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        shadowElevation = 4.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        color = Color.White,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val boxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val boxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

            if (pageBitmap != null) {
                Image(
                    bitmap = pageBitmap!!.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.FillBounds,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            }

            val gestureModifier = when (activeTool) {
                AnnotationTool.PEN, AnnotationTool.HIGHLIGHTER -> {
                    Modifier.pointerInput(activeTool, selectedColorArgb, selectedHighlightColorArgb, penStrokeWidthNorm, highlighterStrokeWidthNorm, boxWidthPx, boxHeightPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (currentEvent.changes.size > 1) return@awaitEachGesture
                            down.consume()
                            liveStrokePoints.clear()
                            liveStrokePoints.add(toNorm(down.position, boxWidthPx, boxHeightPx))

                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.size > 1) {
                                    liveStrokePoints.clear()
                                    break
                                }
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    if (liveStrokePoints.isNotEmpty()) {
                                        val isHl = activeTool == AnnotationTool.HIGHLIGHTER
                                        onAddAnnotation(
                                            AnnotationItem.InkStroke(
                                                points = liveStrokePoints.toList(),
                                                colorArgb = if (isHl) selectedHighlightColorArgb else selectedColorArgb,
                                                strokeWidthNorm = if (isHl) highlighterStrokeWidthNorm else penStrokeWidthNorm,
                                                isHighlighter = isHl,
                                            ),
                                        )
                                        liveStrokePoints.clear()
                                    }
                                    break
                                } else {
                                    change.consume()
                                    val pt = toNorm(change.position, boxWidthPx, boxHeightPx)
                                    val prev = liveStrokePoints.lastOrNull()
                                    if (prev == null || hypot(pt.x - prev.x, pt.y - prev.y) > 0.0025f) {
                                        liveStrokePoints.add(pt)
                                    }
                                }
                            }
                        }
                    }
                }

                AnnotationTool.SHAPE -> {
                    Modifier.pointerInput(selectedShapeKind, selectedColorArgb, penStrokeWidthNorm, shapeFilled, boxWidthPx, boxHeightPx) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val pt = toNorm(offset, boxWidthPx, boxHeightPx)
                                liveShapeStart = pt
                                liveShapeEnd = pt
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                liveShapeEnd = toNorm(change.position, boxWidthPx, boxHeightPx)
                            },
                            onDragEnd = {
                                val s = liveShapeStart
                                val e = liveShapeEnd
                                liveShapeStart = null
                                liveShapeEnd = null
                                if (s != null && e != null && hypot(e.x - s.x, e.y - s.y) > 0.01f) {
                                    onAddAnnotation(
                                        AnnotationItem.ShapeAnnotation(
                                            kind = selectedShapeKind,
                                            startX = s.x,
                                            startY = s.y,
                                            endX = e.x,
                                            endY = e.y,
                                            colorArgb = selectedColorArgb,
                                            strokeWidthNorm = penStrokeWidthNorm,
                                            filled = shapeFilled,
                                        ),
                                    )
                                }
                            },
                            onDragCancel = {
                                liveShapeStart = null
                                liveShapeEnd = null
                            },
                        )
                    }
                }

                AnnotationTool.TEXT, AnnotationTool.SIGNATURE, AnnotationTool.STAMP -> {
                    Modifier
                        .pointerInput(activeTool, annotations, activeInlineDraft?.draftKey, boxWidthPx, boxHeightPx) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (activeInlineDraft != null) {
                                        onCommitInlineDraft()
                                        return@detectTapGestures
                                    }
                                    val pt = toNorm(offset, boxWidthPx, boxHeightPx)
                                    val hitText = annotations.filterIsInstance<AnnotationItem.TextNote>()
                                        .lastOrNull { isPointNearTextNote(pt, it) }
                                    if (activeTool == AnnotationTool.TEXT && hitText != null) {
                                        onTapEditTextNote(hitText)
                                    } else {
                                        when (activeTool) {
                                            AnnotationTool.TEXT -> onTapPlaceText(pt)
                                            AnnotationTool.SIGNATURE -> onTapPlaceSignature(pt)
                                            AnnotationTool.STAMP -> onTapPlaceStampOrImage(pt)
                                            else -> Unit
                                        }
                                    }
                                },
                                onDoubleTap = { offset ->
                                    val pt = toNorm(offset, boxWidthPx, boxHeightPx)
                                    val hitText = annotations.filterIsInstance<AnnotationItem.TextNote>()
                                        .lastOrNull { isPointNearTextNote(pt, it) }
                                    if (hitText != null) {
                                        onTapEditTextNote(hitText)
                                    } else if (activeTool == AnnotationTool.TEXT) {
                                        onTapPlaceText(pt)
                                    }
                                },
                            )
                        }
                        .pointerInput(annotations, boxWidthPx, boxHeightPx) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val pt = toNorm(offset, boxWidthPx, boxHeightPx)
                                    val hit = findMovableAnnotationAt(pt, annotations)
                                    draggingMovableId = hit?.id
                                    lastDragNorm = pt
                                },
                                onDrag = { change, _ ->
                                    val id = draggingMovableId ?: return@detectDragGestures
                                    val prev = lastDragNorm ?: return@detectDragGestures
                                    change.consume()
                                    val curr = toNorm(change.position, boxWidthPx, boxHeightPx)
                                    val dx = curr.x - prev.x
                                    val dy = curr.y - prev.y
                                    lastDragNorm = curr
                                    val target = annotations.find { it.id == id } ?: return@detectDragGestures
                                    val moved = shiftAnnotation(target, dx, dy)
                                    if (moved != null) onMoveAnnotation(moved)
                                },
                                onDragEnd = {
                                    draggingMovableId = null
                                    lastDragNorm = null
                                },
                                onDragCancel = {
                                    draggingMovableId = null
                                    lastDragNorm = null
                                },
                            )
                        }
                }

                AnnotationTool.ERASER -> {
                    Modifier
                        .pointerInput(annotations, boxWidthPx, boxHeightPx) {
                            detectTapGestures { offset ->
                                val pt = toNorm(offset, boxWidthPx, boxHeightPx)
                                findAnyAnnotationAt(pt, annotations)?.let { onEraseAnnotation(it.id) }
                            }
                        }
                        .pointerInput(annotations, boxWidthPx, boxHeightPx) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val pt = toNorm(change.position, boxWidthPx, boxHeightPx)
                                findAnyAnnotationAt(pt, annotations)?.let { onEraseAnnotation(it.id) }
                            }
                        }
                }

                AnnotationTool.VIEW -> {
                    Modifier.pointerInput(annotations, activeInlineDraft?.draftKey, boxWidthPx, boxHeightPx) {
                        detectTapGestures(
                            onTap = {
                                if (activeInlineDraft != null) {
                                    onCommitInlineDraft()
                                }
                            },
                            onDoubleTap = { offset ->
                                val pt = toNorm(offset, boxWidthPx, boxHeightPx)
                                val hitText = annotations.filterIsInstance<AnnotationItem.TextNote>()
                                    .lastOrNull { isPointNearTextNote(pt, it) }
                                if (hitText != null) {
                                    onTapEditTextNote(hitText)
                                } else {
                                    onTapPlaceText(pt)
                                }
                            },
                        )
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(gestureModifier),
            ) {
                // Saved annotations (hide the one currently being edited inline)
                val editingId = activeInlineDraft?.takeIf { it.pageId == pageSpec.pageId }?.existingNoteId
                for (item in annotations) {
                    if (item is AnnotationItem.TextNote && item.id == editingId) continue
                    drawAnnotationInCompose(item, textMeasurer, overlayImages)
                }

                // Live stroke preview
                if (liveStrokePoints.isNotEmpty()) {
                    val isHl = activeTool == AnnotationTool.HIGHLIGHTER
                    drawInkStrokeCompose(
                        AnnotationItem.InkStroke(
                            points = liveStrokePoints.toList(),
                            colorArgb = if (isHl) selectedHighlightColorArgb else selectedColorArgb,
                            strokeWidthNorm = if (isHl) highlighterStrokeWidthNorm else penStrokeWidthNorm,
                            isHighlighter = isHl,
                        ),
                    )
                }

                // Live shape preview
                val ls = liveShapeStart
                val le = liveShapeEnd
                if (ls != null && le != null) {
                    drawShapeCompose(
                        AnnotationItem.ShapeAnnotation(
                            kind = selectedShapeKind,
                            startX = ls.x,
                            startY = ls.y,
                            endX = le.x,
                            endY = le.y,
                            colorArgb = selectedColorArgb,
                            strokeWidthNorm = penStrokeWidthNorm,
                            filled = shapeFilled,
                        ),
                    )
                }
            }

            // Subtle page number chip in bottom-right corner
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = "${pageIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            val pageDraft = activeInlineDraft?.takeIf { it.pageId == pageSpec.pageId }
            if (pageDraft != null) {
                val focusRequester = remember(pageDraft.draftKey) { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                var tfv by remember(pageDraft.draftKey) {
                    mutableStateOf(
                        TextFieldValue(
                            text = pageDraft.text,
                            selection = TextRange(pageDraft.text.length),
                        ),
                    )
                }
                LaunchedEffect(pageDraft.draftKey) {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
                LaunchedEffect(pageDraft.text) {
                    if (pageDraft.text != tfv.text) {
                        tfv = TextFieldValue(pageDraft.text, TextRange(pageDraft.text.length))
                    }
                }

                val xPx = (pageDraft.x * boxWidthPx).roundToInt().coerceIn(0, (boxWidthPx * 0.72f).roundToInt())
                val yPx = (pageDraft.y * boxHeightPx).roundToInt().coerceIn(0, (boxHeightPx * 0.88f).roundToInt())
                val fontSizePx = (pageDraft.fontSizeNorm * boxWidthPx).coerceAtLeast(13f)
                val fontSizeSp = with(density) { fontSizePx.toSp() }
                val maxWidthDp = with(density) { (boxWidthPx * (0.94f - pageDraft.x).coerceAtLeast(0.32f)).toDp() }
                val padH = with(density) { (fontSizePx * 0.40f).toDp() }
                val padV = with(density) { (fontSizePx * 0.25f).toDp() }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (pageDraft.hasBackground) Color(0xF5FFFBE8) else Color.White.copy(alpha = 0.88f),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .widthIn(min = 100.dp, max = maxWidthDp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = padH, vertical = padV),
                    ) {
                        if (tfv.text.isEmpty()) {
                            Text(
                                text = "Type text…",
                                style = TextStyle(
                                    color = Color(0xFF8C9098),
                                    fontSize = fontSizeSp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                        BasicTextField(
                            value = tfv,
                            onValueChange = { updated ->
                                tfv = updated
                                onInlineDraftChange(pageDraft.copy(text = updated.text))
                            },
                            textStyle = TextStyle(
                                color = Color(pageDraft.colorArgb.toInt()),
                                fontSize = fontSizeSp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .focusRequester(focusRequester)
                                .testTag("inline_pdf_text_field"),
                        )
                    }
                }
            }
        }
    }
}

private fun toNorm(offset: Offset, width: Float, height: Float): NormPoint {
    return NormPoint(
        x = (offset.x / width).coerceIn(0f, 1f),
        y = (offset.y / height).coerceIn(0f, 1f),
    )
}

private fun buildPaperColorFilter(filter: PaperFilter): ColorFilter? {
    return when (filter) {
        PaperFilter.ORIGINAL -> null
        PaperFilter.SEPIA -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.96f, 0.08f, 0.02f, 0f, 0f,
                    0.04f, 0.90f, 0.02f, 0f, -6f,
                    0.02f, 0.04f, 0.78f, 0f, -16f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        PaperFilter.NIGHT -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -0.88f, 0f, 0f, 0f, 238f,
                    0f, -0.88f, 0f, 0f, 235f,
                    0f, 0f, -0.86f, 0f, 228f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        PaperFilter.HIGH_CONTRAST -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.45f, 0.85f, 0.15f, 0f, -45f,
                    0.45f, 0.85f, 0.15f, 0f, -45f,
                    0.45f, 0.85f, 0.15f, 0f, -45f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }
}

private fun DrawScope.drawAnnotationInCompose(
    item: AnnotationItem,
    textMeasurer: TextMeasurer,
    overlayImages: Map<String, ImageBitmap>,
) {
    when (item) {
        is AnnotationItem.InkStroke -> drawInkStrokeCompose(item)
        is AnnotationItem.ShapeAnnotation -> drawShapeCompose(item)
        is AnnotationItem.TextNote -> drawTextNoteCompose(item, textMeasurer)
        is AnnotationItem.SignatureAnnotation -> drawSignatureCompose(item)
        is AnnotationItem.StampAnnotation -> drawStampCompose(item, textMeasurer)
        is AnnotationItem.ImageOverlayAnnotation -> {
            val bmp = overlayImages[item.imagePath] ?: return
            drawImage(
                image = bmp,
                dstOffset = IntOffset((item.x * size.width).roundToInt(), (item.y * size.height).roundToInt()),
                dstSize = IntSize((item.width * size.width).roundToInt().coerceAtLeast(10), (item.height * size.height).roundToInt().coerceAtLeast(10)),
            )
        }
    }
}

private fun DrawScope.drawInkStrokeCompose(stroke: AnnotationItem.InkStroke) {
    if (stroke.points.isEmpty()) return
    val baseColor = Color(stroke.colorArgb.toInt())
    val drawColor = if (stroke.isHighlighter) baseColor.copy(alpha = 0.36f) else baseColor
    val widthPx = (stroke.strokeWidthNorm * size.width).coerceAtLeast(2f)

    if (stroke.points.size == 1) {
        val p = stroke.points.first()
        drawCircle(
            color = drawColor,
            radius = widthPx / 2f,
            center = Offset(p.x * size.width, p.y * size.height),
        )
        return
    }
    val path = Path().apply {
        val first = stroke.points.first()
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * size.width
            val midY = ((prev.y + curr.y) * 0.5f) * size.height
            quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
        }
        val last = stroke.points.last()
        lineTo(last.x * size.width, last.y * size.height)
    }
    drawPath(
        path = path,
        color = drawColor,
        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawShapeCompose(shape: AnnotationItem.ShapeAnnotation) {
    val color = Color(shape.colorArgb.toInt())
    val strokePx = (shape.strokeWidthNorm * size.width).coerceAtLeast(2f)
    val sx = shape.startX * size.width
    val sy = shape.startY * size.height
    val ex = shape.endX * size.width
    val ey = shape.endY * size.height
    val left = min(sx, ex)
    val top = min(sy, ey)
    val w = max(2f, kotlin.math.abs(ex - sx))
    val h = max(2f, kotlin.math.abs(ey - sy))

    when (shape.kind) {
        ShapeKind.RECTANGLE -> {
            if (shape.filled) {
                drawRect(color = color.copy(alpha = 0.28f), topLeft = Offset(left, top), size = Size(w, h))
            } else {
                drawRect(color = color, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(strokePx))
            }
        }
        ShapeKind.OVAL -> {
            if (shape.filled) {
                drawOval(color = color.copy(alpha = 0.28f), topLeft = Offset(left, top), size = Size(w, h))
            } else {
                drawOval(color = color, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(strokePx))
            }
        }
        ShapeKind.LINE -> {
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = strokePx, cap = StrokeCap.Round)
        }
        ShapeKind.ARROW -> {
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = strokePx, cap = StrokeCap.Round)
            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            val headLen = max(14f, size.width * 0.025f)
            val angle1 = angle - Math.PI / 6.0
            val angle2 = angle + Math.PI / 6.0
            drawLine(
                color = color,
                start = Offset(ex, ey),
                end = Offset((ex - headLen * cos(angle1)).toFloat(), (ey - headLen * sin(angle1)).toFloat()),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(ex, ey),
                end = Offset((ex - headLen * cos(angle2)).toFloat(), (ey - headLen * sin(angle2)).toFloat()),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawTextNoteCompose(note: AnnotationItem.TextNote, textMeasurer: TextMeasurer) {
    val fontSizePx = (note.fontSizeNorm * size.width).coerceAtLeast(12f)
    val fontSizeSp = (fontSizePx / density).sp
    val maxWidthPx = (size.width * 0.60f).roundToInt().coerceAtLeast(60)
    val measured = textMeasurer.measure(
        text = note.text,
        style = TextStyle(
            color = Color(note.colorArgb.toInt()),
            fontSize = fontSizeSp,
            fontWeight = FontWeight.SemiBold,
        ),
        constraints = Constraints(maxWidth = maxWidthPx),
    )
    val xPx = note.x * size.width
    val yPx = note.y * size.height
    if (note.hasBackground) {
        val padH = fontSizePx * 0.45f
        val padV = fontSizePx * 0.30f
        val rectTopLeft = Offset(xPx - padH, yPx - padV)
        val rectSize = Size(measured.size.width + padH * 2f, measured.size.height + padV * 2f)
        val radius = CornerRadius(fontSizePx * 0.3f, fontSizePx * 0.3f)
        drawRoundRect(
            color = Color(0xEBFFFBE8),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
        )
        drawRoundRect(
            color = Color(0x78D6D0C4),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
            style = Stroke(width = max(1f, size.width * 0.0018f)),
        )
    }
    drawText(textLayoutResult = measured, topLeft = Offset(xPx, yPx))
}

private fun DrawScope.drawSignatureCompose(sig: AnnotationItem.SignatureAnnotation) {
    val color = Color(sig.colorArgb.toInt())
    val boxLeft = sig.x * size.width
    val boxTop = sig.y * size.height
    val boxW = sig.width * size.width
    val boxH = sig.height * size.height
    val strokePx = max(2f, size.width * 0.0038f)

    for (stroke in sig.strokes) {
        if (stroke.size < 2) continue
        val path = Path().apply {
            moveTo(boxLeft + stroke.first().x * boxW, boxTop + stroke.first().y * boxH)
            for (i in 1 until stroke.size) {
                val p = stroke[i]
                lineTo(boxLeft + p.x * boxW, boxTop + p.y * boxH)
            }
        }
        drawPath(path = path, color = color, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawStampCompose(stamp: AnnotationItem.StampAnnotation, textMeasurer: TextMeasurer) {
    val color = Color(stamp.colorArgb.toInt())
    val left = stamp.x * size.width
    val top = stamp.y * size.height
    val w = stamp.width * size.width
    val h = stamp.height * size.height
    val radius = CornerRadius(h * 0.18f, h * 0.18f)

    drawRoundRect(color = color.copy(alpha = 0.10f), topLeft = Offset(left, top), size = Size(w, h), cornerRadius = radius)
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = radius,
        style = Stroke(width = max(2f, size.width * 0.0035f)),
    )

    val fontSizeSp = ((h * 0.42f) / density).coerceAtLeast(8f).sp
    val measured = textMeasurer.measure(
        text = stamp.label,
        style = TextStyle(
            color = color,
            fontSize = fontSizeSp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        ),
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            left + (w - measured.size.width) / 2f,
            top + (h - measured.size.height) / 2f,
        ),
    )
}

private fun isPointNearTextNote(pt: NormPoint, note: AnnotationItem.TextNote): Boolean {
    val lineCount = (note.text.count { it == '\n' } + 1).coerceAtLeast(1)
    val estHeight = (0.06f + lineCount * (note.fontSizeNorm * 1.4f)).coerceIn(0.08f, 0.45f)
    return pt.x in (note.x - 0.03f)..(note.x + 0.45f) &&
        pt.y in (note.y - 0.03f)..(note.y + estHeight)
}

private fun findMovableAnnotationAt(pt: NormPoint, annotations: List<AnnotationItem>): AnnotationItem? {
    return annotations.lastOrNull { item ->
        when (item) {
            is AnnotationItem.TextNote -> isPointNearTextNote(pt, item)
            is AnnotationItem.SignatureAnnotation ->
                pt.x in item.x..(item.x + item.width) && pt.y in item.y..(item.y + item.height)
            is AnnotationItem.StampAnnotation ->
                pt.x in item.x..(item.x + item.width) && pt.y in item.y..(item.y + item.height)
            is AnnotationItem.ImageOverlayAnnotation ->
                pt.x in item.x..(item.x + item.width) && pt.y in item.y..(item.y + item.height)
            else -> false
        }
    }
}

private fun shiftAnnotation(item: AnnotationItem, dx: Float, dy: Float): AnnotationItem? {
    return when (item) {
        is AnnotationItem.TextNote -> item.copy(
            x = (item.x + dx).coerceIn(0.02f, 0.90f),
            y = (item.y + dy).coerceIn(0.02f, 0.92f),
        )
        is AnnotationItem.SignatureAnnotation -> item.copy(
            x = (item.x + dx).coerceIn(0f, 1f - item.width),
            y = (item.y + dy).coerceIn(0f, 1f - item.height),
        )
        is AnnotationItem.StampAnnotation -> item.copy(
            x = (item.x + dx).coerceIn(0f, 1f - item.width),
            y = (item.y + dy).coerceIn(0f, 1f - item.height),
        )
        is AnnotationItem.ImageOverlayAnnotation -> item.copy(
            x = (item.x + dx).coerceIn(0f, 1f - item.width),
            y = (item.y + dy).coerceIn(0f, 1f - item.height),
        )
        else -> null
    }
}

private fun findAnyAnnotationAt(pt: NormPoint, annotations: List<AnnotationItem>): AnnotationItem? {
    return annotations.lastOrNull { item ->
        when (item) {
            is AnnotationItem.InkStroke -> {
                val threshold = max(0.032f, item.strokeWidthNorm * 1.4f)
                item.points.any { p -> hypot(p.x - pt.x, p.y - pt.y) <= threshold }
            }
            is AnnotationItem.ShapeAnnotation -> {
                val minX = min(item.startX, item.endX) - 0.03f
                val maxX = max(item.startX, item.endX) + 0.03f
                val minY = min(item.startY, item.endY) - 0.03f
                val maxY = max(item.startY, item.endY) + 0.03f
                pt.x in minX..maxX && pt.y in minY..maxY
            }
            is AnnotationItem.TextNote -> isPointNearTextNote(pt, item)
            is AnnotationItem.SignatureAnnotation ->
                pt.x in item.x..(item.x + item.width) && pt.y in item.y..(item.y + item.height)
            is AnnotationItem.StampAnnotation ->
                pt.x in item.x..(item.x + item.width) && pt.y in item.y..(item.y + item.height)
            is AnnotationItem.ImageOverlayAnnotation ->
                pt.x in item.x..(item.x + item.width) && pt.y in item.y..(item.y + item.height)
        }
    }
}
