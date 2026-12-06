package com.example.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AnnotationItem
import com.example.model.AnnotationTool
import com.example.model.NormPoint
import com.example.model.PageSpec
import com.example.model.PaperFilter
import com.example.model.ScrollDirection
import com.example.model.ShapeKind
import com.example.ui.components.CreateDocumentRequest
import com.example.ui.components.CreateDocumentWithMime
import com.example.ui.theme.HighlighterSwatches
import com.example.ui.theme.InkSwatches
import com.example.ui.viewmodel.ReaderEditorEvent
import com.example.ui.viewmodel.ReaderEditorViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderEditorScreen(
    viewModel: ReaderEditorViewModel,
    onBack: () -> Unit,
    onOpenOrganizer: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val doc = state.document
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showPagesSheet by remember { mutableStateOf(false) }
    var showComfortSheet by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }

    // Live inline text editing state (activated by double-tap or Text tool)
    var activeInlineDraft by remember { mutableStateOf<InlineTextDraft?>(null) }

    fun commitInlineDraft() {
        val draft = activeInlineDraft ?: return
        activeInlineDraft = null
        val trimmed = draft.text.trim()
        val existingId = draft.existingNoteId
        if (existingId != null) {
            if (trimmed.isEmpty()) {
                viewModel.removeAnnotation(draft.pageId, existingId)
            } else {
                val existingNote = doc?.annotationsByPage?.get(draft.pageId)
                    ?.filterIsInstance<AnnotationItem.TextNote>()
                    ?.find { it.id == existingId }
                if (existingNote != null) {
                    viewModel.updateAnnotation(
                        draft.pageId,
                        existingNote.copy(
                            text = trimmed,
                            colorArgb = draft.colorArgb,
                            hasBackground = draft.hasBackground,
                            fontSizeNorm = draft.fontSizeNorm,
                        ),
                    )
                }
            }
        } else if (trimmed.isNotEmpty()) {
            viewModel.addAnnotation(
                draft.pageId,
                AnnotationItem.TextNote(
                    x = draft.x,
                    y = draft.y,
                    text = trimmed,
                    colorArgb = draft.colorArgb,
                    fontSizeNorm = draft.fontSizeNorm,
                    hasBackground = draft.hasBackground,
                ),
            )
        }
    }

    fun startNewInlineText(pageId: String, point: NormPoint) {
        commitInlineDraft()
        activeInlineDraft = InlineTextDraft(
            draftKey = java.util.UUID.randomUUID().toString(),
            pageId = pageId,
            existingNoteId = null,
            x = point.x.coerceIn(0.03f, 0.78f),
            y = point.y.coerceIn(0.03f, 0.90f),
            text = "",
            colorArgb = state.selectedColorArgb,
            fontSizeNorm = 0.026f,
            hasBackground = false,
        )
    }

    fun startEditInlineText(pageId: String, note: AnnotationItem.TextNote) {
        commitInlineDraft()
        activeInlineDraft = InlineTextDraft(
            draftKey = note.id + "_" + java.util.UUID.randomUUID().toString(),
            pageId = pageId,
            existingNoteId = note.id,
            x = note.x,
            y = note.y,
            text = note.text,
            colorArgb = note.colorArgb,
            fontSizeNorm = note.fontSizeNorm,
            hasBackground = note.hasBackground,
        )
    }

    BackHandler(enabled = activeInlineDraft != null) {
        commitInlineDraft()
    }

    var pendingExport by remember { mutableStateOf<Pair<File, String>?>(null) }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithMime(),
    ) { uri: Uri? ->
        val pending = pendingExport
        pendingExport = null
        if (uri != null && pending != null) {
            viewModel.writeExportToUri(pending.first, uri, pending.second)
        }
    }

    val stampImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setPendingImageOverlayFromUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ReaderEditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ReaderEditorEvent.ExportReadyForSave -> {
                    pendingExport = event.file to event.suggestedFileName
                    saveAsLauncher.launch(CreateDocumentRequest(event.suggestedFileName, event.mimeType))
                }
                is ReaderEditorEvent.ShareReady -> {
                    context.startActivity(android.content.Intent.createChooser(event.shareIntent, "Share PDF"))
                }
                else -> Unit
            }
        }
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPageIndex)
    val pagerState = rememberPagerState(
        initialPage = state.currentPageIndex,
        pageCount = { doc?.pages?.size ?: 0 },
    )

    // Keep current page index synced with scroll/pager
    val visibleVerticalIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }
    LaunchedEffect(visibleVerticalIndex, state.preferences.scrollDirection) {
        if (state.preferences.scrollDirection == ScrollDirection.VERTICAL && doc != null && doc.pages.isNotEmpty()) {
            if (visibleVerticalIndex != state.currentPageIndex) {
                viewModel.setCurrentPageIndex(visibleVerticalIndex)
            }
        }
    }
    LaunchedEffect(pagerState.currentPage, state.preferences.scrollDirection) {
        if (state.preferences.scrollDirection == ScrollDirection.SINGLE_PAGE && doc != null && doc.pages.isNotEmpty()) {
            if (pagerState.currentPage != state.currentPageIndex) {
                viewModel.setCurrentPageIndex(pagerState.currentPage)
            }
        }
    }

    val jumpToPage: (Int) -> Unit = { targetIndex ->
        viewModel.setCurrentPageIndex(targetIndex)
        scope.launch {
            if (state.preferences.scrollDirection == ScrollDirection.VERTICAL) {
                listState.scrollToItem(targetIndex)
            } else {
                pagerState.scrollToPage(targetIndex)
            }
        }
    }

    val currentPageSpec = doc?.pages?.getOrNull(state.currentPageIndex)
    val isCurrentPageBookmarked = doc?.bookmarks?.any { it.pageId == currentPageSpec?.pageId } == true

    Scaffold(
        containerColor = if (state.preferences.paperFilter == PaperFilter.NIGHT) {
            Color(0xFF101114)
        } else {
            MaterialTheme.colorScheme.background
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library")
                    }
                },
                title = {
                    Column(
                        modifier = Modifier.clickable(enabled = doc != null) { showGoToPageDialog = true },
                    ) {
                        Text(
                            text = if (doc != null) "${doc.title}.${doc.fileExtension}" else "Loading…",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (doc != null) {
                            val saveStatus = if (state.isAutoSaving) "Saving…" else "✓ Auto-saved"
                            Text(
                                text = "Page ${state.currentPageIndex + 1}/${doc.pages.size} • ${(zoomScale * 100).toInt()}% • $saveStatus",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleBookmarkForCurrentPage() },
                        enabled = doc != null,
                        modifier = Modifier.testTag("bookmark_page_btn"),
                    ) {
                        Icon(
                            imageVector = if (isCurrentPageBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (isCurrentPageBookmarked) "Remove bookmark" else "Bookmark page",
                            tint = if (isCurrentPageBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onOpenOrganizer,
                        enabled = doc != null,
                        modifier = Modifier.testTag("open_organizer_btn"),
                    ) {
                        Icon(Icons.Filled.GridView, contentDescription = "Page organizer")
                    }
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            enabled = doc != null,
                            modifier = Modifier.testTag("reader_more_btn"),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Document actions")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            val isAi = doc?.fileExtension.equals("ai", ignoreCase = true)
                            if (isAi) {
                                DropdownMenuItem(
                                    text = { Text("Save As .ai…") },
                                    leadingIcon = { Icon(Icons.Filled.SaveAlt, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.exportForSaveAs("ai")
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Save As .pdf…") },
                                leadingIcon = { Icon(Icons.Filled.SaveAlt, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.exportForSaveAs("pdf")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (isAi) "Share File" else "Share PDF") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.shareAnnotatedPdf()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Pages & Bookmarks") },
                                leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showPagesSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Paper Filter & Scroll") },
                                leadingIcon = { Icon(Icons.Filled.Contrast, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showComfortSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Rotate Current Page 90°") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    currentPageSpec?.let { viewModel.rotatePage(it.pageId, 90) }
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (doc != null) {
                val draft = activeInlineDraft
                if (draft != null) {
                    InlineTextEditorBar(
                        draft = draft,
                        onUpdate = { activeInlineDraft = it },
                        onDelete = if (draft.existingNoteId != null) {
                            {
                                val id = draft.existingNoteId
                                val pId = draft.pageId
                                activeInlineDraft = null
                                viewModel.removeAnnotation(pId, id)
                            }
                        } else {
                            { activeInlineDraft = null }
                        },
                        onDone = { commitInlineDraft() },
                    )
                } else {
                    EditorBottomDock(
                        state = state,
                        currentPageId = currentPageSpec?.pageId,
                        zoomScale = zoomScale,
                        onZoomIn = { zoomScale = (zoomScale + 0.4f).coerceAtMost(3.2f) },
                        onZoomOut = {
                            zoomScale = (zoomScale - 0.4f).coerceAtLeast(1f)
                            if (zoomScale <= 1.01f) {
                                panX = 0f
                                panY = 0f
                            }
                        },
                        onSelectTool = { tool ->
                            commitInlineDraft()
                            if (tool == AnnotationTool.SIGNATURE && state.pendingSignature == null) {
                                showSignatureDialog = true
                            }
                            viewModel.selectTool(tool)
                        },
                        onSelectColor = viewModel::selectColor,
                        onSelectStrokeWidth = viewModel::setStrokeWidth,
                        onSelectShapeKind = viewModel::selectShapeKind,
                        onToggleShapeFilled = viewModel::setShapeFilled,
                        onOpenSignatureStudio = { showSignatureDialog = true },
                        onSelectStampPreset = viewModel::setPendingStamp,
                        onPickImageStamp = {
                            stampImageLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onClearCurrentPage = {
                            currentPageSpec?.let { viewModel.clearPageAnnotations(it.pageId) }
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        if (doc == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(state.activeTool) {
                    if (state.activeTool == AnnotationTool.VIEW) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (zoomScale * zoom).coerceIn(1f, 3.5f)
                            zoomScale = newScale
                            if (newScale > 1.02f) {
                                panX = (panX + pan.x).coerceIn(-650f, 650f)
                                panY = (panY + pan.y).coerceIn(-650f, 650f)
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                },
        ) {
            val canvasModifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = zoomScale,
                    scaleY = zoomScale,
                    translationX = panX,
                    translationY = panY,
                )

            if (state.preferences.scrollDirection == ScrollDirection.VERTICAL) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = zoomScale <= 1.05f || state.activeTool == AnnotationTool.VIEW,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = canvasModifier,
                ) {
                    itemsIndexed(doc.pages, key = { _, page -> page.pageId }) { index, pageSpec ->
                        PdfPageItemContainer(
                            pageSpec = pageSpec,
                            pageIndex = index,
                            state = state,
                            zoomScale = zoomScale,
                            viewModel = viewModel,
                            activeInlineDraft = activeInlineDraft,
                            onInlineDraftChange = { activeInlineDraft = it },
                            onCommitInlineDraft = { commitInlineDraft() },
                            onTapPlaceText = { pt -> startNewInlineText(pageSpec.pageId, pt) },
                            onTapEditTextNote = { note -> startEditInlineText(pageSpec.pageId, note) },
                            onTapPlaceSignature = { pt ->
                                val sig = state.pendingSignature
                                if (sig == null) {
                                    showSignatureDialog = true
                                } else {
                                    viewModel.addAnnotation(
                                        pageSpec.pageId,
                                        AnnotationItem.SignatureAnnotation(
                                            signatureId = sig.id,
                                            strokes = sig.strokes,
                                            x = (pt.x - 0.14f).coerceIn(0f, 0.72f),
                                            y = (pt.y - 0.05f).coerceIn(0f, 0.90f),
                                            colorArgb = sig.colorArgb,
                                        ),
                                    )
                                }
                            },
                            onTapPlaceStampOrImage = { pt ->
                                val imgPath = state.pendingImagePath
                                val stampLabel = state.pendingStampLabel
                                if (imgPath != null) {
                                    viewModel.addAnnotation(
                                        pageSpec.pageId,
                                        AnnotationItem.ImageOverlayAnnotation(
                                            imagePath = imgPath,
                                            x = (pt.x - 0.14f).coerceIn(0f, 0.72f),
                                            y = (pt.y - 0.10f).coerceIn(0f, 0.80f),
                                        ),
                                    )
                                } else {
                                    val label = stampLabel ?: "APPROVED"
                                    viewModel.addAnnotation(
                                        pageSpec.pageId,
                                        AnnotationItem.StampAnnotation(
                                            label = label,
                                            colorArgb = state.selectedColorArgb,
                                            x = (pt.x - 0.12f).coerceIn(0f, 0.76f),
                                            y = (pt.y - 0.035f).coerceIn(0f, 0.92f),
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = state.activeTool == AnnotationTool.VIEW && zoomScale <= 1.05f,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    pageSpacing = 12.dp,
                    modifier = canvasModifier,
                ) { index ->
                    val pageSpec = doc.pages[index]
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        PdfPageItemContainer(
                            pageSpec = pageSpec,
                            pageIndex = index,
                            state = state,
                            zoomScale = zoomScale,
                            viewModel = viewModel,
                            activeInlineDraft = activeInlineDraft,
                            onInlineDraftChange = { activeInlineDraft = it },
                            onCommitInlineDraft = { commitInlineDraft() },
                            onTapPlaceText = { pt -> startNewInlineText(pageSpec.pageId, pt) },
                            onTapEditTextNote = { note -> startEditInlineText(pageSpec.pageId, note) },
                            onTapPlaceSignature = { pt ->
                                val sig = state.pendingSignature
                                if (sig == null) {
                                    showSignatureDialog = true
                                } else {
                                    viewModel.addAnnotation(
                                        pageSpec.pageId,
                                        AnnotationItem.SignatureAnnotation(
                                            signatureId = sig.id,
                                            strokes = sig.strokes,
                                            x = (pt.x - 0.14f).coerceIn(0f, 0.72f),
                                            y = (pt.y - 0.05f).coerceIn(0f, 0.90f),
                                            colorArgb = sig.colorArgb,
                                        ),
                                    )
                                }
                            },
                            onTapPlaceStampOrImage = { pt ->
                                val imgPath = state.pendingImagePath
                                val stampLabel = state.pendingStampLabel
                                if (imgPath != null) {
                                    viewModel.addAnnotation(
                                        pageSpec.pageId,
                                        AnnotationItem.ImageOverlayAnnotation(
                                            imagePath = imgPath,
                                            x = (pt.x - 0.14f).coerceIn(0f, 0.72f),
                                            y = (pt.y - 0.10f).coerceIn(0f, 0.80f),
                                        ),
                                    )
                                } else {
                                    val label = stampLabel ?: "APPROVED"
                                    viewModel.addAnnotation(
                                        pageSpec.pageId,
                                        AnnotationItem.StampAnnotation(
                                            label = label,
                                            colorArgb = state.selectedColorArgb,
                                            x = (pt.x - 0.12f).coerceIn(0f, 0.76f),
                                            y = (pt.y - 0.035f).coerceIn(0f, 0.92f),
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
            }

            if (zoomScale > 1.05f) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clickable {
                            zoomScale = 1f
                            panX = 0f
                            panY = 0f
                        },
                ) {
                    Text(
                        text = "Reset ${(zoomScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            if (state.isExporting) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Generating PDF…", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }

    if (showSignatureDialog) {
        SignatureStudioDialog(
            savedSignatures = state.savedSignatures,
            onDismiss = { showSignatureDialog = false },
            onSelectSaved = { sig ->
                showSignatureDialog = false
                viewModel.setPendingSignature(sig)
            },
            onDeleteSaved = viewModel::deleteSavedSignature,
            onCreateNew = { name, strokes, colorArgb ->
                showSignatureDialog = false
                viewModel.saveNewSignature(name, strokes, colorArgb)
            },
        )
    }

    if (showGoToPageDialog && doc != null) {
        GoToPageDialog(
            pageCount = doc.pages.size,
            currentPageOneBased = state.currentPageIndex + 1,
            onDismiss = { showGoToPageDialog = false },
            onJump = { pageNum ->
                showGoToPageDialog = false
                jumpToPage((pageNum - 1).coerceIn(0, doc.pages.lastIndex))
            },
        )
    }

    if (showComfortSheet) {
        ModalBottomSheet(onDismissRequest = { showComfortSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Reading Comfort", style = MaterialTheme.typography.titleLarge)
                Text("Paper Tone", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PaperFilter.entries) { filter ->
                        FilterChip(
                            selected = state.preferences.paperFilter == filter,
                            onClick = { viewModel.setPaperFilter(filter) },
                            label = { Text(filter.label) },
                        )
                    }
                }
                Text("Scroll Mode", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScrollDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = state.preferences.scrollDirection == dir,
                            onClick = { viewModel.setScrollDirection(dir) },
                            label = { Text(dir.label) },
                        )
                    }
                }
            }
        }
    }

    if (showPagesSheet && doc != null) {
        var tabIndex by remember { mutableIntStateOf(0) }
        ModalBottomSheet(onDismissRequest = { showPagesSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .padding(bottom = 16.dp),
            ) {
                TabRow(selectedTabIndex = tabIndex) {
                    Tab(
                        selected = tabIndex == 0,
                        onClick = { tabIndex = 0 },
                        text = { Text("Pages (${doc.pages.size})") },
                    )
                    Tab(
                        selected = tabIndex == 1,
                        onClick = { tabIndex = 1 },
                        text = { Text("Bookmarks (${doc.bookmarks.size})") },
                    )
                }
                if (tabIndex == 0) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(doc.pages, key = { _, p -> p.pageId }) { idx, page ->
                            val bmp by produceState<Bitmap?>(
                                initialValue = null,
                                key1 = page.pageId,
                                key2 = page.normalizedRotation,
                            ) {
                                value = viewModel.renderPageBitmap(page, 220)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (idx == state.currentPageIndex) 2.dp else 1.dp,
                                    color = if (idx == state.currentPageIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.75f)
                                    .clickable {
                                        showPagesSheet = false
                                        jumpToPage(idx)
                                    },
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp!!.asImageBitmap(),
                                            contentDescription = "Page ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(4.dp),
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (doc.bookmarks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "Tap the bookmark icon in the top bar to save pages here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(doc.bookmarks, key = { it.id }) { bm ->
                                val idx = doc.pages.indexOfFirst { it.pageId == bm.pageId }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = idx >= 0) {
                                            showPagesSheet = false
                                            jumpToPage(idx)
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Filled.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = bm.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "Pg ${if (idx >= 0) idx + 1 else bm.pageNumberOneBased}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageItemContainer(
    pageSpec: PageSpec,
    pageIndex: Int,
    state: com.example.ui.viewmodel.ReaderEditorUiState,
    zoomScale: Float,
    viewModel: ReaderEditorViewModel,
    activeInlineDraft: InlineTextDraft?,
    onInlineDraftChange: (InlineTextDraft) -> Unit,
    onCommitInlineDraft: () -> Unit,
    onTapPlaceText: (NormPoint) -> Unit,
    onTapEditTextNote: (AnnotationItem.TextNote) -> Unit,
    onTapPlaceSignature: (NormPoint) -> Unit,
    onTapPlaceStampOrImage: (NormPoint) -> Unit,
) {
    val annotations = state.document?.annotationsByPage?.get(pageSpec.pageId).orEmpty()
    InteractivePdfPage(
        pageSpec = pageSpec,
        pageIndex = pageIndex,
        annotations = annotations,
        activeTool = state.activeTool,
        selectedShapeKind = state.selectedShapeKind,
        selectedColorArgb = state.selectedColorArgb,
        selectedHighlightColorArgb = state.selectedHighlightColorArgb,
        penStrokeWidthNorm = state.penStrokeWidthNorm,
        highlighterStrokeWidthNorm = state.highlighterStrokeWidthNorm,
        shapeFilled = state.shapeFilled,
        paperFilter = state.preferences.paperFilter,
        zoomScale = zoomScale,
        renderWidthPx = 1080,
        activeInlineDraft = activeInlineDraft,
        onInlineDraftChange = onInlineDraftChange,
        onCommitInlineDraft = onCommitInlineDraft,
        loadBitmap = viewModel::renderPageBitmap,
        loadDimensions = viewModel::getPageDimensions,
        onAddAnnotation = { item -> viewModel.addAnnotation(pageSpec.pageId, item) },
        onMoveAnnotation = { item -> viewModel.moveAnnotationWithoutHistory(pageSpec.pageId, item) },
        onTapPlaceText = onTapPlaceText,
        onTapEditTextNote = onTapEditTextNote,
        onTapPlaceSignature = onTapPlaceSignature,
        onTapPlaceStampOrImage = onTapPlaceStampOrImage,
        onEraseAnnotation = { annId -> viewModel.removeAnnotation(pageSpec.pageId, annId) },
    )
}

@Composable
private fun InlineTextEditorBar(
    draft: InlineTextDraft,
    onUpdate: (InlineTextDraft) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InkSwatches.forEach { color ->
                        val argb = color.toArgb().toLong() and 0xFFFFFFFFL
                        val sel = (draft.colorArgb and 0xFFFFFFFFL) == argb
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (sel) 2.5.dp else 1.dp,
                                    color = if (sel) MaterialTheme.colorScheme.primary else Color.LightGray,
                                    shape = CircleShape,
                                )
                                .clickable { onUpdate(draft.copy(colorArgb = argb)) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = onDone,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text("Done")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0.020f to "Small", 0.026f to "Med", 0.036f to "Large").forEach { (sz, lbl) ->
                    FilterChip(
                        selected = kotlin.math.abs(draft.fontSizeNorm - sz) < 0.002f,
                        onClick = { onUpdate(draft.copy(fontSizeNorm = sz)) },
                        label = { Text(lbl) },
                    )
                }
                FilterChip(
                    selected = draft.hasBackground,
                    onClick = { onUpdate(draft.copy(hasBackground = !draft.hasBackground)) },
                    label = { Text("Card") },
                )
            }
        }
    }
}

@Composable
private fun EditorBottomDock(
    state: com.example.ui.viewmodel.ReaderEditorUiState,
    currentPageId: String?,
    zoomScale: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onSelectTool: (AnnotationTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onSelectStrokeWidth: (Float) -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: (Boolean) -> Unit,
    onOpenSignatureStudio: () -> Unit,
    onSelectStampPreset: (String) -> Unit,
    onPickImageStamp: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearCurrentPage: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            AnimatedVisibility(visible = state.activeTool != AnnotationTool.VIEW) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Top contextual row: Undo / Redo + Tool-specific options
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onUndo,
                                enabled = state.canUndo,
                                modifier = Modifier.size(36.dp).testTag("editor_undo_btn"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                            }
                            IconButton(
                                onClick = onRedo,
                                enabled = state.canRedo,
                                modifier = Modifier.size(36.dp).testTag("editor_redo_btn"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                            }
                            if (currentPageId != null) {
                                IconButton(
                                    onClick = onClearCurrentPage,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear page marks")
                                }
                            }
                        }

                        when (state.activeTool) {
                            AnnotationTool.PEN, AnnotationTool.HIGHLIGHTER -> {
                                val isHl = state.activeTool == AnnotationTool.HIGHLIGHTER
                                val widths = if (isHl) listOf(0.016f to "Slim", 0.026f to "Med", 0.040f to "Wide")
                                else listOf(0.003f to "Fine", 0.0055f to "Med", 0.010f to "Bold")
                                val currentW = if (isHl) state.highlighterStrokeWidthNorm else state.penStrokeWidthNorm
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    widths.forEach { (wVal, label) ->
                                        FilterChip(
                                            selected = kotlin.math.abs(currentW - wVal) < 0.001f,
                                            onClick = { onSelectStrokeWidth(wVal) },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                            }
                            AnnotationTool.SHAPE -> {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ShapeKind.entries.forEach { kind ->
                                        FilterChip(
                                            selected = state.selectedShapeKind == kind,
                                            onClick = { onSelectShapeKind(kind) },
                                            label = { Text(kind.label) },
                                        )
                                    }
                                    FilterChip(
                                        selected = state.shapeFilled,
                                        onClick = { onToggleShapeFilled(!state.shapeFilled) },
                                        label = { Text("Fill") },
                                    )
                                }
                            }
                            AnnotationTool.SIGNATURE -> {
                                OutlinedButton(onClick = onOpenSignatureStudio) {
                                    Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(state.pendingSignature?.name ?: "Choose / Draw Signature")
                                }
                            }
                            AnnotationTool.STAMP -> {
                                val today = remember {
                                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf("APPROVED", "REVIEWED", "CONFIDENTIAL", "DRAFT", today)) { label ->
                                        FilterChip(
                                            selected = state.pendingStampLabel == label && state.pendingImagePath == null,
                                            onClick = { onSelectStampPreset(label) },
                                            label = { Text(label) },
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = state.pendingImagePath != null,
                                            onClick = onPickImageStamp,
                                            leadingIcon = {
                                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            label = { Text("Photo Stamp") },
                                        )
                                    }
                                }
                            }
                            AnnotationTool.TEXT -> {
                                Text(
                                    text = "Tap or double-tap to type with cursor • Drag to move",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AnnotationTool.ERASER -> {
                                Text(
                                    text = "Tap or drag across any mark to erase",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            else -> Unit
                        }
                    }

                    // Color Swatch Strip for ink / highlight / text / shape / stamp
                    if (state.activeTool in listOf(
                            AnnotationTool.PEN,
                            AnnotationTool.HIGHLIGHTER,
                            AnnotationTool.TEXT,
                            AnnotationTool.SHAPE,
                            AnnotationTool.STAMP,
                        )
                    ) {
                        val swatches = if (state.activeTool == AnnotationTool.HIGHLIGHTER) {
                            HighlighterSwatches
                        } else {
                            InkSwatches
                        }
                        val activeArgb = if (state.activeTool == AnnotationTool.HIGHLIGHTER) {
                            state.selectedHighlightColorArgb
                        } else {
                            state.selectedColorArgb
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            swatches.forEach { color ->
                                val argb = color.toArgb().toLong() and 0xFFFFFFFFL
                                val isSelected = (activeArgb and 0xFFFFFFFFL) == argb
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape,
                                        )
                                        .clickable { onSelectColor(argb) },
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Main tool strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    ToolDockItem(
                        icon = Icons.Filled.PanTool,
                        label = "Read",
                        selected = state.activeTool == AnnotationTool.VIEW,
                        testTag = "tool_view",
                        onClick = { onSelectTool(AnnotationTool.VIEW) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.Edit,
                        label = "Pen",
                        selected = state.activeTool == AnnotationTool.PEN,
                        testTag = "tool_pen",
                        onClick = { onSelectTool(AnnotationTool.PEN) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.Brush,
                        label = "Highlight",
                        selected = state.activeTool == AnnotationTool.HIGHLIGHTER,
                        testTag = "tool_highlight",
                        onClick = { onSelectTool(AnnotationTool.HIGHLIGHTER) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.TextFields,
                        label = "Text",
                        selected = state.activeTool == AnnotationTool.TEXT,
                        testTag = "tool_text",
                        onClick = { onSelectTool(AnnotationTool.TEXT) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.Category,
                        label = "Shape",
                        selected = state.activeTool == AnnotationTool.SHAPE,
                        testTag = "tool_shape",
                        onClick = { onSelectTool(AnnotationTool.SHAPE) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.Draw,
                        label = "Sign",
                        selected = state.activeTool == AnnotationTool.SIGNATURE,
                        testTag = "tool_sign",
                        onClick = { onSelectTool(AnnotationTool.SIGNATURE) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.Verified,
                        label = "Stamp",
                        selected = state.activeTool == AnnotationTool.STAMP,
                        testTag = "tool_stamp",
                        onClick = { onSelectTool(AnnotationTool.STAMP) },
                    )
                }
                item {
                    ToolDockItem(
                        icon = Icons.Filled.CleaningServices,
                        label = "Erase",
                        selected = state.activeTool == AnnotationTool.ERASER,
                        testTag = "tool_erase",
                        onClick = { onSelectTool(AnnotationTool.ERASER) },
                    )
                }
                item {
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onZoomOut, enabled = zoomScale > 1.05f) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
                    }
                    IconButton(onClick = onZoomIn, enabled = zoomScale < 3.1f) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolDockItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(testTag),
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

@Composable
private fun GoToPageDialog(
    pageCount: Int,
    currentPageOneBased: Int,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit,
) {
    var input by remember { mutableStateOf(currentPageOneBased.toString()) }
    val parsed = input.toIntOrNull()
    val valid = parsed != null && parsed in 1..pageCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to Page (1–$pageCount)") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { ch -> ch.isDigit() } },
                label = { Text("Page Number") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (parsed != null) onJump(parsed) },
                enabled = valid,
            ) {
                Text("Jump")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
