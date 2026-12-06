package com.example.ui.universal

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.WordBlock
import com.example.model.WordBlockType
import com.example.model.WordDocumentContent
import com.example.pdf.OfficeAndFileCodec
import com.example.ui.components.CreateDocumentRequest
import com.example.ui.components.CreateDocumentWithMime
import com.example.ui.theme.PlayfairDisplayFamily
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.viewmodel.UniversalEditorEvent
import com.example.ui.viewmodel.UniversalEditorViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDocumentEditorScreen(
    viewModel: UniversalEditorViewModel,
    onBack: () -> Unit,
    onOpenAsPdf: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val doc = state.document
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showMoreMenu by remember { mutableStateOf(false) }
    var focusedBlockId by remember { mutableStateOf<String?>(null) }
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
                    context.startActivity(android.content.Intent.createChooser(event.shareIntent, "Share Word Document"))
                }
                is UniversalEditorEvent.ConvertedToPdf -> onOpenAsPdf(event.pdfDocId)
            }
        }
    }

    val wordContent = remember(doc?.structuredContent) {
        OfficeAndFileCodec.decodeWord(doc?.structuredContent.orEmpty())
    }

    val totalWords = remember(wordContent) {
        wordContent.blocks.sumOf { block ->
            block.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        }
    }

    fun commitWord(updated: WordDocumentContent) {
        viewModel.updateStructuredContent(OfficeAndFileCodec.encodeWord(updated))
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
                                text = doc?.title ?: "Word Document",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = ".DOCX",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        val saveLabel = if (state.isAutoSaving) "Saving…" else "✓ Auto-saved"
                        Text(
                            text = "${wordContent.blocks.size} blocks • $totalWords words • $saveLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = viewModel::redo, enabled = state.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Document actions")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save As .docx…") },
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
                                text = { Text("Share .docx") },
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
            if (doc != null) {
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
                        items(WordBlockType.entries) { type ->
                            FilterChip(
                                selected = wordContent.blocks.find { it.id == focusedBlockId }?.type == type,
                                onClick = {
                                    val targetId = focusedBlockId ?: wordContent.blocks.lastOrNull()?.id
                                    if (targetId != null) {
                                        val updated = wordContent.blocks.map { b ->
                                            if (b.id == targetId) b.copy(type = type) else b
                                        }
                                        commitWord(WordDocumentContent(updated))
                                    }
                                },
                                label = { Text(type.label) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val newBlock = WordBlock(type = WordBlockType.PARAGRAPH, text = "")
                                    focusedBlockId = newBlock.id
                                    commitWord(WordDocumentContent(wordContent.blocks + newBlock))
                                },
                                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Add Block") },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (doc == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                shadowElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .padding(14.dp),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(wordContent.blocks, key = { _, b -> b.id }) { idx, block ->
                        val textStyle = when (block.type) {
                            WordBlockType.HEADING_1 -> TextStyle(
                                fontFamily = PlayfairDisplayFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                lineHeight = 30.sp,
                                color = Color(0xFF1A1C1E),
                            )
                            WordBlockType.HEADING_2 -> TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                                color = Color(0xFF235789),
                            )
                            WordBlockType.QUOTE -> TextStyle(
                                fontFamily = PlayfairDisplayFamily,
                                fontStyle = FontStyle.Italic,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                color = Color(0xFF4A4E57),
                            )
                            else -> TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                color = Color(0xFF1A1C1E),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (block.type == WordBlockType.BULLET) {
                                Text(
                                    text = "•",
                                    style = textStyle,
                                    modifier = Modifier.padding(end = 10.dp, top = 2.dp),
                                )
                            } else if (block.type == WordBlockType.QUOTE) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .background(Color(0xFFD9381E))
                                        .padding(end = 10.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                if (block.text.isEmpty()) {
                                    Text(
                                        text = when (block.type) {
                                            WordBlockType.HEADING_1 -> "Heading 1…"
                                            WordBlockType.HEADING_2 -> "Subheading…"
                                            WordBlockType.BULLET -> "List item…"
                                            WordBlockType.QUOTE -> "Quote…"
                                            WordBlockType.PARAGRAPH -> "Write paragraph…"
                                        },
                                        style = textStyle.copy(color = Color(0xFF9EA2AB)),
                                    )
                                }
                                BasicTextField(
                                    value = block.text,
                                    onValueChange = { updatedText ->
                                        focusedBlockId = block.id
                                        val nextBlocks = wordContent.blocks.map { item ->
                                            if (item.id == block.id) item.copy(text = updatedText) else item
                                        }
                                        commitWord(WordDocumentContent(nextBlocks))
                                    },
                                    textStyle = textStyle,
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (wordContent.blocks.size > 1) {
                                IconButton(
                                    onClick = {
                                        val nextBlocks = wordContent.blocks.filterNot { it.id == block.id }
                                        commitWord(WordDocumentContent(nextBlocks))
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete block",
                                        tint = Color(0xFF8A8E96),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        if (idx == 0 && block.type == WordBlockType.HEADING_1) {
                            HorizontalDivider(color = Color(0xFFE8E4DB))
                        }
                    }
                }
            }
        }
    }
}
