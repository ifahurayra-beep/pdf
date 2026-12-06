package com.example.ui.universal

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.PresentationContent
import com.example.model.PresentationSlide
import com.example.model.SlideTheme
import com.example.pdf.OfficeAndFileCodec
import com.example.ui.components.CreateDocumentRequest
import com.example.ui.components.CreateDocumentWithMime
import com.example.ui.theme.PlayfairDisplayFamily
import com.example.ui.viewmodel.UniversalEditorEvent
import com.example.ui.viewmodel.UniversalEditorViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresentationEditorScreen(
    viewModel: UniversalEditorViewModel,
    onBack: () -> Unit,
    onOpenAsPdf: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val doc = state.document
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var currentSlideIndex by remember { mutableIntStateOf(0) }
    var isPresenting by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Pair<File, String>?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithMime(),
    ) { uri: Uri? ->
        val pending = pendingExport
        pendingExport = null
        if (uri != null && pending != null) {
            viewModel.writeExportToUri(pending.first, uri, pending.second)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UniversalEditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UniversalEditorEvent.ExportReady -> {
                    pendingExport = event.file to event.suggestedName
                    saveLauncher.launch(CreateDocumentRequest(event.suggestedName, event.mimeType))
                }
                is UniversalEditorEvent.ShareReady -> {
                    context.startActivity(android.content.Intent.createChooser(event.shareIntent, "Share Presentation"))
                }
                is UniversalEditorEvent.ConvertedToPdf -> onOpenAsPdf(event.pdfDocId)
            }
        }
    }

    val deck = remember(doc?.structuredContent) {
        OfficeAndFileCodec.decodePresentation(doc?.structuredContent.orEmpty())
    }
    val safeIndex = currentSlideIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
    val currentSlide = deck.slides.getOrNull(safeIndex)

    fun commitDeck(updated: PresentationContent) {
        viewModel.updateStructuredContent(OfficeAndFileCodec.encodePresentation(updated))
    }

    if (isPresenting && currentSlide != null) {
        BackHandler { isPresenting = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1014))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            SlidePreviewCanvas(
                slide = currentSlide,
                slideNumber = safeIndex + 1,
                totalSlides = deck.slides.size,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(24.dp), color = Color.White.copy(alpha = 0.16f)) {
                    IconButton(
                        onClick = { if (safeIndex > 0) currentSlideIndex-- },
                        enabled = safeIndex > 0,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous slide", tint = Color.White)
                    }
                }
                Surface(shape = RoundedCornerShape(24.dp), color = Color.White.copy(alpha = 0.16f)) {
                    IconButton(onClick = { isPresenting = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "Exit presentation", tint = Color.White)
                    }
                }
                Surface(shape = RoundedCornerShape(24.dp), color = Color.White.copy(alpha = 0.16f)) {
                    IconButton(
                        onClick = { if (safeIndex < deck.slides.lastIndex) currentSlideIndex++ },
                        enabled = safeIndex < deck.slides.lastIndex,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next slide", tint = Color.White)
                    }
                }
            }
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = doc?.title ?: "Presentation",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = ".PPTX",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        val saveLabel = if (state.isAutoSaving) "Saving…" else "✓ Auto-saved"
                        Text(
                            text = "Slide ${safeIndex + 1} of ${deck.slides.size} • $saveLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { isPresenting = true }, enabled = currentSlide != null) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Present", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = viewModel::redo, enabled = state.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Slide deck options")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save As .pptx…") },
                                leadingIcon = { Icon(Icons.Filled.SaveAlt, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.exportNative()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export as PDF…") },
                                leadingIcon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.exportAsPdf()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Open in PDF Annotator") },
                                leadingIcon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.convertAndOpenAsPdf()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Share .pptx") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.shareNative()
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (currentSlide != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        itemsIndexed(deck.slides, key = { _, s -> s.id }) { idx, slide ->
                            val selected = idx == safeIndex
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(slide.theme.bgColorArgb.toInt()),
                                border = BorderStroke(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                                modifier = Modifier
                                    .width(78.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { currentSlideIndex = idx },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(slide.theme.titleColorArgb.toInt()),
                                    )
                                }
                            }
                        }
                        item {
                            IconButton(
                                onClick = {
                                    val newSlide = PresentationSlide(
                                        title = "New Slide",
                                        body = "• Bullet point",
                                        theme = currentSlide.theme,
                                    )
                                    val nextSlides = deck.slides.toMutableList().apply {
                                        add(safeIndex + 1, newSlide)
                                    }
                                    commitDeck(PresentationContent(nextSlides))
                                    currentSlideIndex = safeIndex + 1
                                },
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add slide")
                            }
                        }
                        item {
                            IconButton(
                                onClick = {
                                    val copy = currentSlide.copy(id = java.util.UUID.randomUUID().toString())
                                    val nextSlides = deck.slides.toMutableList().apply { add(safeIndex + 1, copy) }
                                    commitDeck(PresentationContent(nextSlides))
                                    currentSlideIndex = safeIndex + 1
                                },
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate slide")
                            }
                        }
                        if (deck.slides.size > 1) {
                            item {
                                IconButton(
                                    onClick = {
                                        val nextSlides = deck.slides.filterNot { it.id == currentSlide.id }
                                        commitDeck(PresentationContent(nextSlides))
                                        currentSlideIndex = safeIndex.coerceAtMost(nextSlides.lastIndex)
                                    },
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete slide",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (doc == null || currentSlide == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SlidePreviewCanvas(
                slide = currentSlide,
                slideNumber = safeIndex + 1,
                totalSlides = deck.slides.size,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Slide Theme", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SlideTheme.entries) { theme ->
                    FilterChip(
                        selected = currentSlide.theme == theme,
                        onClick = {
                            val next = deck.slides.map { s ->
                                if (s.id == currentSlide.id) s.copy(theme = theme) else s
                            }
                            commitDeck(PresentationContent(next))
                        },
                        label = { Text(theme.label) },
                    )
                }
            }

            OutlinedTextField(
                value = currentSlide.title,
                onValueChange = { updatedTitle ->
                    val next = deck.slides.map { s ->
                        if (s.id == currentSlide.id) s.copy(title = updatedTitle) else s
                    }
                    commitDeck(PresentationContent(next))
                },
                label = { Text("Slide Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = currentSlide.body,
                onValueChange = { updatedBody ->
                    val next = deck.slides.map { s ->
                        if (s.id == currentSlide.id) s.copy(body = updatedBody) else s
                    }
                    commitDeck(PresentationContent(next))
                },
                label = { Text("Slide Content & Bullets") },
                minLines = 5,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SlidePreviewCanvas(
    slide: PresentationSlide,
    slideNumber: Int,
    totalSlides: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(slide.theme.bgColorArgb.toInt()),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.aspectRatio(16f / 9f),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(Color(slide.theme.accentArgb.toInt())),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
            ) {
                Text(
                    text = slide.title.ifBlank { "Untitled Slide" },
                    fontFamily = PlayfairDisplayFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(slide.theme.titleColorArgb.toInt()),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = slide.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(slide.theme.bodyColorArgb.toInt()),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "$slideNumber / $totalSlides",
                style = MaterialTheme.typography.labelSmall,
                color = Color(slide.theme.bodyColorArgb.toInt()).copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
            )
        }
    }
}
