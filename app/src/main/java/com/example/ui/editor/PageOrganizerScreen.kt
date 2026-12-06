package com.example.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.BlankPageStyle
import com.example.model.PageSpec
import com.example.ui.viewmodel.ReaderEditorEvent
import com.example.ui.viewmodel.ReaderEditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOrganizerScreen(
    viewModel: ReaderEditorViewModel,
    onBack: () -> Unit,
    onOpenExtractedDocument: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val doc = state.document
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showExtractDialog by remember { mutableStateOf(false) }

    val mergePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null && doc != null) {
            viewModel.mergeExternalPdf(doc.pages.lastIndex, uri)
        }
    }

    val insertPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null && doc != null) {
            val afterIdx = selectedIds.firstOrNull()?.let { id ->
                doc.pages.indexOfFirst { it.pageId == id }
            } ?: doc.pages.lastIndex
            viewModel.insertImagePage(afterIdx, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ReaderEditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ReaderEditorEvent.ExtractedNewDocument -> {
                    onOpenExtractedDocument(event.newDocId)
                }
                else -> Unit
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("organizer_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to reader")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Page Organizer",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = if (selectedIds.isEmpty()) {
                                "${doc?.pages?.size ?: 0} pages • Tap pages to select"
                            } else {
                                "${selectedIds.size} selected"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (selectedIds.isNotEmpty()) {
                        TextButton(onClick = { selectedIds = emptySet() }) {
                            Text("Clear")
                        }
                    } else if (doc != null && doc.pages.isNotEmpty()) {
                        TextButton(onClick = { selectedIds = doc.pages.map { it.pageId }.toSet() }) {
                            Text("Select All")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (doc != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val singleSelectedIndex = if (selectedIds.size == 1) {
                            doc.pages.indexOfFirst { it.pageId == selectedIds.first() }
                        } else -1

                        OrganizerDockButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            label = "Earlier",
                            enabled = singleSelectedIndex > 0,
                            onClick = { viewModel.movePage(singleSelectedIndex, singleSelectedIndex - 1) },
                        )
                        OrganizerDockButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            label = "Later",
                            enabled = singleSelectedIndex in 0 until doc.pages.lastIndex,
                            onClick = { viewModel.movePage(singleSelectedIndex, singleSelectedIndex + 1) },
                        )
                        OrganizerDockButton(
                            icon = Icons.AutoMirrored.Filled.RotateRight,
                            label = "Rotate",
                            enabled = selectedIds.isNotEmpty(),
                            onClick = { selectedIds.forEach { viewModel.rotatePage(it, 90) } },
                        )
                        OrganizerDockButton(
                            icon = Icons.Filled.ContentCopy,
                            label = "Duplicate",
                            enabled = singleSelectedIndex >= 0,
                            onClick = { viewModel.duplicatePage(singleSelectedIndex) },
                        )
                        Box {
                            OrganizerDockButton(
                                icon = Icons.Filled.Add,
                                label = "Insert",
                                enabled = true,
                                onClick = { showAddMenu = true },
                            )
                            DropdownMenu(
                                expanded = showAddMenu,
                                onDismissRequest = { showAddMenu = false },
                            ) {
                                val afterIdx = if (singleSelectedIndex >= 0) singleSelectedIndex else doc.pages.lastIndex
                                DropdownMenuItem(
                                    text = { Text("Insert Blank Page") },
                                    leadingIcon = { Icon(Icons.Filled.NoteAdd, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        viewModel.insertBlankPage(afterIdx, BlankPageStyle.PLAIN)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Insert Ruled Page") },
                                    leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        viewModel.insertBlankPage(afterIdx, BlankPageStyle.RULED)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Insert Grid Page") },
                                    leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        viewModel.insertBlankPage(afterIdx, BlankPageStyle.GRID)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Insert Photo Page") },
                                    leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        insertPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Merge PDF File…") },
                                    leadingIcon = { Icon(Icons.Filled.FileOpen, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        mergePdfLauncher.launch(arrayOf("application/pdf"))
                                    },
                                )
                                if (selectedIds.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Extract Selected to New PDF") },
                                        leadingIcon = { Icon(Icons.Filled.Layers, contentDescription = null) },
                                        onClick = {
                                            showAddMenu = false
                                            showExtractDialog = true
                                        },
                                    )
                                }
                            }
                        }
                        OrganizerDockButton(
                            icon = Icons.Filled.DeleteOutline,
                            label = "Delete",
                            enabled = selectedIds.isNotEmpty(),
                            tint = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = {
                                viewModel.deletePages(selectedIds)
                                selectedIds = emptySet()
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        if (doc == null) return@Scaffold

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 132.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            itemsIndexed(doc.pages, key = { _, page -> page.pageId }) { index, page ->
                val isSelected = page.pageId in selectedIds
                val annCount = doc.annotationsByPage[page.pageId]?.size ?: 0
                OrganizerPageCard(
                    pageSpec = page,
                    pageNumber = index + 1,
                    isSelected = isSelected,
                    annotationCount = annCount,
                    loadThumbnail = { spec -> viewModel.renderPageBitmap(spec, 300) },
                    onToggleSelect = {
                        selectedIds = if (isSelected) selectedIds - page.pageId else selectedIds + page.pageId
                    },
                )
            }
        }
    }

    if (showExtractDialog && doc != null) {
        var newTitle by remember { mutableStateOf("${doc.title} (Extract)") }
        AlertDialog(
            onDismissRequest = { showExtractDialog = false },
            title = { Text("Extract ${selectedIds.size} Page(s)") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("New Folio Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExtractDialog = false
                        viewModel.extractSelectedPages(selectedIds, newTitle)
                    },
                    enabled = newTitle.isNotBlank(),
                ) {
                    Text("Extract")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExtractDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun OrganizerPageCard(
    pageSpec: PageSpec,
    pageNumber: Int,
    isSelected: Boolean,
    annotationCount: Int,
    loadThumbnail: suspend (PageSpec) -> Bitmap?,
    onToggleSelect: () -> Unit,
) {
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = pageSpec.pageId,
        key2 = pageSpec.normalizedRotation,
    ) {
        value = loadThumbnail(pageSpec)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggleSelect)
            .testTag("organizer_page_$pageNumber"),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White),
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "Page $pageNumber",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .background(Color.White, CircleShape),
                    )
                }
                if (pageSpec.normalizedRotation != 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = "${pageSpec.normalizedRotation}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Page $pageNumber",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                if (annotationCount > 0) {
                    Text(
                        text = "• $annotationCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OrganizerDockButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    val effectiveTint = if (enabled) tint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = effectiveTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = effectiveTint)
    }
}
