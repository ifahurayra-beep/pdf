package com.example.ui.library

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.BlankPageStyle
import com.example.model.DocKind
import com.example.model.LibraryFilterCategory
import com.example.model.PageSpec
import com.example.model.PaperSize
import com.example.model.PdfDocumentRecord
import com.example.model.SupportedFormats
import com.example.ui.components.CreateDocumentRequest
import com.example.ui.components.CreateDocumentWithMime
import com.example.ui.viewmodel.LibraryEvent
import com.example.ui.viewmodel.LibraryViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    isDarkTheme: Boolean,
    onOpenDocument: (docId: String, docKind: DocKind) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateDialog by remember { mutableStateOf(false) }
    var preselectedExt by remember { mutableStateOf("pdf") }
    var fabExpanded by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PdfDocumentRecord?>(null) }
    var deleteTarget by remember { mutableStateOf<PdfDocumentRecord?>(null) }
    var pendingExport by remember { mutableStateOf<Pair<File, String>?>(null) }

    val openAnyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importAnyFile(uri)
        }
    }

    val mergePdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.mergePdfs("Merged Folio", uris)
        }
    }

    val pickPhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.createPdfFromImages("Photo Folio", uris)
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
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
                is LibraryEvent.OpenDocument -> onOpenDocument(event.docId, event.docKind)
                is LibraryEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is LibraryEvent.ExportReadyForUri -> {
                    pendingExport = event.file to event.suggestedName
                    saveAsLauncher.launch(CreateDocumentRequest(event.suggestedName, event.mimeType))
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "FolioPDF",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "PDF, OFFICE & CODE STUDIO",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleDarkMode(isDarkTheme) },
                        modifier = Modifier.testTag("toggle_theme_button"),
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (isDarkTheme) "Switch to light theme" else "Switch to dark theme",
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            val rotation by animateFloatAsState(
                targetValue = if (fabExpanded) 45f else 0f,
                label = "fab_rotation",
            )
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                openAnyFileLauncher.launch(arrayOf("*/*"))
                            },
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                            icon = { Icon(Icons.Filled.FileOpen, contentDescription = null) },
                            text = { Text("Open PDF / File") },
                            modifier = Modifier.testTag("open_pdf_fab"),
                        )
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                preselectedExt = "pdf"
                                showCreateDialog = true
                            },
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                            icon = { Icon(Icons.Filled.NoteAdd, contentDescription = null) },
                            text = { Text("Create PDF / File") },
                            modifier = Modifier.testTag("create_new_pdf_fab"),
                        )
                    }
                }

                FloatingActionButton(
                    onClick = { fabExpanded = !fabExpanded },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("library_plus_fab"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = if (fabExpanded) "Close menu" else "Add or create file",
                        modifier = Modifier.rotate(rotation),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        placeholder = { Text("Search PDF, DOCX, XLSX, JAVA, HTML…") },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input"),
                    )
                }

                item {
                    QuickStudioActionsRow(
                        onOpenAnyFile = { openAnyFileLauncher.launch(arrayOf("*/*")) },
                        onCreateFormat = { ext ->
                            preselectedExt = ext
                            showCreateDialog = true
                        },
                        onImagesToPdf = {
                            pickPhotosLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onMergePdfs = { mergePdfsLauncher.launch(arrayOf("application/pdf")) },
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LibraryFilterCategory.entries) { cat ->
                            FilterChip(
                                selected = state.selectedCategory == cat,
                                onClick = { viewModel.selectCategory(cat) },
                                label = { Text(cat.label) },
                            )
                        }
                    }
                }

                if (state.documents.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            isFiltered = state.searchQuery.isNotBlank() || state.selectedCategory != LibraryFilterCategory.ALL,
                            onOpenFile = { openAnyFileLauncher.launch(arrayOf("*/*")) },
                            onCreateFile = {
                                preselectedExt = "pdf"
                                showCreateDialog = true
                            },
                        )
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ALL FILES",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${state.documents.size} file${if (state.documents.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    items(state.documents, key = { it.id }) { doc ->
                        DocumentListCard(
                            doc = doc,
                            loadThumbnail = { firstPage -> viewModel.renderThumbnail(firstPage) },
                            formatSize = { bytes -> Formatter.formatShortFileSize(context, bytes) },
                            onOpen = { onOpenDocument(doc.id, doc.docKind) },
                            onRename = { renameTarget = doc },
                            onTogglePin = { viewModel.togglePin(doc.id) },
                            onDuplicate = { viewModel.duplicateDocument(doc.id) },
                            onExportNative = { viewModel.prepareExport(doc) },
                            onExportPdf = { viewModel.prepareExportAsPdf(doc) },
                            onDelete = { deleteTarget = doc },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = state.isBusy,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 8.dp,
                    shadowElevation = 10.dp,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = state.busyMessage.ifBlank { "Working…" },
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateUniversalFileDialog(
            initialExtension = preselectedExt,
            onDismiss = { showCreateDialog = false },
            onCreatePdf = { title, style, count, paperSize ->
                showCreateDialog = false
                viewModel.createBlankPdf(title, style, count, paperSize)
            },
            onCreateUniversal = { title, ext ->
                showCreateDialog = false
                viewModel.createUniversalFile(title, ext)
            },
        )
    }

    renameTarget?.let { target ->
        RenameDocumentDialog(
            currentTitle = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                renameTarget = null
                viewModel.renameDocument(target.id, newTitle)
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${target.title}.${target.fileExtension}\"?") },
            text = { Text("This removes the file and its saved edits from FolioPDF.") },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        viewModel.deleteDocument(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun QuickStudioActionsRow(
    onOpenAnyFile: () -> Unit,
    onCreateFormat: (String) -> Unit,
    onImagesToPdf: () -> Unit,
    onMergePdfs: () -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            StudioActionTile(
                title = "Open Any File",
                subtitle = "PDF, Office, Code",
                icon = Icons.Filled.FileOpen,
                accentColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                testTag = "action_open_pdf",
                onClick = onOpenAnyFile,
            )
        }
        item {
            StudioActionTile(
                title = "New PDF",
                subtitle = "Blank / Ruled",
                icon = Icons.Filled.PictureAsPdf,
                accentColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                testTag = "action_new_blank_pdf",
                onClick = { onCreateFormat("pdf") },
            )
        }
        item {
            StudioActionTile(
                title = "Word (.docx)",
                subtitle = "Docs & essays",
                icon = Icons.Filled.Description,
                accentColor = MaterialTheme.colorScheme.secondary,
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                testTag = "action_new_docx",
                onClick = { onCreateFormat("docx") },
            )
        }
        item {
            StudioActionTile(
                title = "Excel (.xlsx)",
                subtitle = "Sheets & CSV",
                icon = Icons.Filled.TableChart,
                accentColor = MaterialTheme.colorScheme.tertiary,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                testTag = "action_new_xlsx",
                onClick = { onCreateFormat("xlsx") },
            )
        }
        item {
            StudioActionTile(
                title = "Slides (.pptx)",
                subtitle = "Presentations",
                icon = Icons.Filled.Slideshow,
                accentColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                testTag = "action_new_pptx",
                onClick = { onCreateFormat("pptx") },
            )
        }
        item {
            StudioActionTile(
                title = "Code & Text",
                subtitle = "Java, JS, JSON, HTML",
                icon = Icons.Filled.Code,
                accentColor = MaterialTheme.colorScheme.secondary,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                testTag = "action_new_code",
                onClick = { onCreateFormat("txt") },
            )
        }
        item {
            StudioActionTile(
                title = "Photos to PDF",
                subtitle = "Scan & combine",
                icon = Icons.Filled.PhotoLibrary,
                accentColor = MaterialTheme.colorScheme.tertiary,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                testTag = "action_photos_to_pdf",
                onClick = onImagesToPdf,
            )
        }
        item {
            StudioActionTile(
                title = "Merge PDFs",
                subtitle = "Join 2+ files",
                icon = Icons.Filled.Layers,
                accentColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                testTag = "action_merge_pdfs",
                onClick = onMergePdfs,
            )
        }
    }
}

@Composable
private fun StudioActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DocumentListCard(
    doc: PdfDocumentRecord,
    loadThumbnail: suspend (PageSpec) -> Bitmap?,
    formatSize: (Long) -> String,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onExportNative: () -> Unit,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit,
) {
    val firstPage = doc.pages.firstOrNull()
    val thumbBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = firstPage?.pageId,
        key2 = firstPage?.normalizedRotation,
    ) {
        value = if (doc.docKind == DocKind.PDF && firstPage != null) loadThumbnail(firstPage) else null
    }
    var menuExpanded by remember { mutableStateOf(false) }

    val extUpper = doc.fileExtension.uppercase().take(5)
    val badgeColor = when (doc.docKind) {
        DocKind.PDF -> MaterialTheme.colorScheme.primary
        DocKind.DOCX -> MaterialTheme.colorScheme.secondary
        DocKind.XLSX -> MaterialTheme.colorScheme.tertiary
        DocKind.PPTX -> Color(0xFFD96B1E)
        DocKind.TEXT -> Color(0xFF5A5E66)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (doc.isPinned) 1.5.dp else 1.dp,
            color = if (doc.isPinned) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .testTag("document_card_${doc.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (doc.docKind == DocKind.PDF) Color.White else badgeColor.copy(alpha = 0.12f),
                shadowElevation = if (doc.docKind == DocKind.PDF) 2.dp else 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .width(64.dp)
                    .aspectRatio(0.76f),
            ) {
                if (doc.docKind == DocKind.PDF && thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap!!.asImageBitmap(),
                        contentDescription = "Preview of ${doc.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = when (doc.docKind) {
                                DocKind.PDF -> Icons.Filled.PictureAsPdf
                                DocKind.DOCX -> Icons.Filled.Description
                                DocKind.XLSX -> Icons.Filled.TableChart
                                DocKind.PPTX -> Icons.Filled.Slideshow
                                DocKind.TEXT -> Icons.Filled.Code
                            },
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = extUpper,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (doc.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(15.dp)
                                .padding(end = 4.dp),
                        )
                    }
                    Text(
                        text = "${doc.title}.${doc.fileExtension}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = doc.docKind.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (doc.docKind == DocKind.PDF) {
                        Text(
                            text = "${doc.pages.size} pg${if (doc.pages.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = formatSize(doc.fileSizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (doc.bookmarks.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = "${doc.bookmarks.size} bookmarks",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                if (doc.docKind == DocKind.PDF && doc.pages.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    val progress = ((doc.lastOpenedPage + 1).toFloat() / doc.pages.size.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }

                Spacer(Modifier.height(4.dp))

                val relativeTime = remember(doc.updatedAt) {
                    DateUtils.getRelativeTimeSpanString(
                        doc.updatedAt,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString()
                }
                val summary = if (doc.docKind == DocKind.PDF) {
                    "Page ${doc.lastOpenedPage + 1} of ${doc.pages.size} • $relativeTime"
                } else {
                    "Edited $relativeTime"
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("doc_menu_button_${doc.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Document options",
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (doc.isPinned) "Unpin" else "Pin to top") },
                        leadingIcon = {
                            Icon(
                                if (doc.isPinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Save As .${doc.fileExtension}") },
                        leadingIcon = { Icon(Icons.Filled.SaveAlt, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onExportNative()
                        },
                    )
                    if (doc.docKind != DocKind.PDF) {
                        DropdownMenuItem(
                            text = { Text("Export as PDF") },
                            leadingIcon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onExportPdf()
                            },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    isFiltered: Boolean,
    onOpenFile: () -> Unit,
    onCreateFile: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!isFiltered) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_library_1796529357268),
                    contentDescription = "FolioPDF workspace illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(185.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(18.dp))
            }
            Text(
                text = if (isFiltered) "No matching files" else "All your documents in one studio",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isFiltered) {
                    "Try a different filename, extension, or category filter."
                } else {
                    "Create or edit PDF, Word (.docx), Excel (.xlsx), PowerPoint (.pptx), Illustrator (.ai), HTML, JSON, XML, Java, JS, and text files natively."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isFiltered) {
                Spacer(Modifier.height(20.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onOpenFile,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_open_pdf_btn"),
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open File", maxLines = 1)
                    }
                    Button(
                        onClick = onCreateFile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_new_folio_btn"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create File", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateUniversalFileDialog(
    initialExtension: String,
    onDismiss: () -> Unit,
    onCreatePdf: (String, BlankPageStyle, Int, PaperSize) -> Unit,
    onCreateUniversal: (String, String) -> Unit,
) {
    var selectedExt by remember { mutableStateOf(initialExtension.lowercase().ifBlank { "pdf" }) }
    var customExt by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("Untitled") }
    var selectedStyle by remember { mutableStateOf(BlankPageStyle.RULED) }
    var selectedPaper by remember { mutableStateOf(PaperSize.A4) }
    var pageCount by remember { mutableIntStateOf(3) }

    val effectiveExt = customExt.trim().lowercase().trimStart('.').ifEmpty { selectedExt }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New File") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("File Name (without extension)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_file_name_input"),
                )

                Text("Choose Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SupportedFormats.presets.forEach { preset ->
                        FilterChip(
                            selected = customExt.isBlank() && selectedExt == preset.extension,
                            onClick = {
                                customExt = ""
                                selectedExt = preset.extension
                            },
                            label = { Text(".${preset.extension}") },
                        )
                    }
                }

                OutlinedTextField(
                    value = customExt,
                    onValueChange = { customExt = it.filter { ch -> ch.isLetterOrDigit() } },
                    label = { Text("Or type any extension (e.g. ts, php, c, log)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (effectiveExt == "pdf") {
                    Text("Paper Style", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(BlankPageStyle.entries) { style ->
                            FilterChip(
                                selected = selectedStyle == style,
                                onClick = { selectedStyle = style },
                                label = { Text(style.label) },
                            )
                        }
                    }
                    Text("Page Size", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PaperSize.entries) { size ->
                            FilterChip(
                                selected = selectedPaper == size,
                                onClick = { selectedPaper = size },
                                label = { Text(size.name) },
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Pages: $pageCount", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { if (pageCount > 1) pageCount-- }) { Text("-1") }
                            TextButton(onClick = { if (pageCount < 25) pageCount++ }) { Text("+1") }
                        }
                    }
                } else {
                    val presetInfo = SupportedFormats.presets.find { it.extension == effectiveExt }
                    Text(
                        text = presetInfo?.subtitle ?: "Editable .$effectiveExt file with PDF export",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim().ifBlank { "Untitled" }
                    if (effectiveExt == "pdf") {
                        onCreatePdf(cleanTitle, selectedStyle, pageCount, selectedPaper)
                    } else {
                        onCreateUniversal(cleanTitle, effectiveExt)
                    }
                },
                modifier = Modifier.testTag("confirm_create_file_btn"),
            ) {
                Text("Create .$effectiveExt")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun RenameDocumentDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename File") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
