package com.example.ui.universal

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.SpreadsheetContent
import com.example.model.SpreadsheetSheet
import com.example.pdf.OfficeAndFileCodec
import com.example.ui.components.CreateDocumentRequest
import com.example.ui.components.CreateDocumentWithMime
import com.example.ui.viewmodel.UniversalEditorEvent
import com.example.ui.viewmodel.UniversalEditorViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpreadsheetEditorScreen(
    viewModel: UniversalEditorViewModel,
    onBack: () -> Unit,
    onOpenAsPdf: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val doc = state.document
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSheetIndex by remember { mutableIntStateOf(0) }
    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedCol by remember { mutableIntStateOf(0) }
    var formulaText by remember { mutableStateOf("") }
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
                    context.startActivity(android.content.Intent.createChooser(event.shareIntent, "Share Spreadsheet"))
                }
                is UniversalEditorEvent.ConvertedToPdf -> onOpenAsPdf(event.pdfDocId)
            }
        }
    }

    val workbook = remember(doc?.structuredContent) {
        OfficeAndFileCodec.decodeSpreadsheet(doc?.structuredContent.orEmpty())
    }
    val safeSheetIdx = activeSheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0))
    val currentSheet = workbook.sheets.getOrNull(safeSheetIdx)

    LaunchedEffect(selectedRow, selectedCol, safeSheetIdx, currentSheet) {
        formulaText = currentSheet?.rows?.getOrNull(selectedRow)?.getOrNull(selectedCol) ?: ""
    }

    fun commitSheet(updatedSheet: SpreadsheetSheet) {
        val nextSheets = workbook.sheets.mapIndexed { idx, s -> if (idx == safeSheetIdx) updatedSheet else s }
        viewModel.updateStructuredContent(OfficeAndFileCodec.encodeSpreadsheet(SpreadsheetContent(nextSheets)))
    }

    val ext = doc?.fileExtension?.lowercase() ?: "xlsx"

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
                                text = doc?.title ?: "Spreadsheet",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = ".${ext.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (currentSheet != null) {
                            val saveLabel = if (state.isAutoSaving) "Saving…" else "✓ Auto-saved"
                            Text(
                                text = "${currentSheet.rows.size}×${currentSheet.rows.firstOrNull()?.size ?: 0} • $saveLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                            Icon(Icons.Filled.MoreVert, contentDescription = "Spreadsheet actions")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save As .$ext…") },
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
                                text = { Text("Share .$ext") },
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
            if (currentSheet != null) {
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        itemsIndexed(workbook.sheets) { idx, sheet ->
                            FilterChip(
                                selected = idx == safeSheetIdx,
                                onClick = { activeSheetIndex = idx },
                                label = { Text(sheet.name) },
                            )
                        }
                        item {
                            TextButton(
                                onClick = {
                                    val cols = currentSheet.rows.firstOrNull()?.size ?: 6
                                    val newSheet = SpreadsheetSheet(
                                        name = "Sheet${workbook.sheets.size + 1}",
                                        rows = List(14) { List(cols) { "" } },
                                    )
                                    viewModel.updateStructuredContent(
                                        OfficeAndFileCodec.encodeSpreadsheet(SpreadsheetContent(workbook.sheets + newSheet)),
                                    )
                                    activeSheetIndex = workbook.sheets.size
                                },
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sheet")
                            }
                        }
                        item {
                            TextButton(
                                onClick = {
                                    val cols = currentSheet.rows.firstOrNull()?.size ?: 6
                                    commitSheet(currentSheet.copy(rows = currentSheet.rows + listOf(List(cols) { "" })))
                                },
                            ) {
                                Text("+ Row")
                            }
                        }
                        item {
                            TextButton(
                                onClick = {
                                    commitSheet(currentSheet.copy(rows = currentSheet.rows.map { it + "" }))
                                },
                            ) {
                                Text("+ Col")
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (doc == null || currentSheet == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val hScroll = rememberScrollState()
        val cellRef = "${OfficeAndFileCodec.colIndexToName(selectedCol)}${selectedRow + 1}"

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Formula / Active Cell Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = cellRef,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        value = formulaText,
                        onValueChange = { updated ->
                            formulaText = updated
                            val newRows = currentSheet.rows.mapIndexed { r, row ->
                                if (r == selectedRow) {
                                    row.mapIndexed { c, v -> if (c == selectedCol) updated else v }
                                } else row
                            }
                            commitSheet(currentSheet.copy(rows = newRows))
                        },
                        placeholder = { Text("Value or =SUM(A1:A5)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val nextRow = (selectedRow + 1).coerceAtMost(currentSheet.rows.lastIndex)
                            selectedRow = nextRow
                        },
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = "Next row", tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }

            // Grid Table
            val colCount = currentSheet.rows.firstOrNull()?.size ?: 6
            val cellW = 108.dp
            val rowNumW = 46.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll),
            ) {
                // Column Headers (A, B, C...)
                Row(
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        modifier = Modifier
                            .width(rowNumW)
                            .height(34.dp)
                            .border(0.5.dp, MaterialTheme.colorScheme.outline),
                    )
                    for (c in 0 until colCount) {
                        val isColSel = c == selectedCol
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(cellW)
                                .height(34.dp)
                                .background(
                                    if (isColSel) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                                    else Color.Transparent,
                                )
                                .border(0.5.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Text(
                                text = OfficeAndFileCodec.colIndexToName(c),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(currentSheet.rows) { rIdx, row ->
                        Row {
                            val isRowSel = rIdx == selectedRow
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(rowNumW)
                                    .height(38.dp)
                                    .background(
                                        if (isRowSel) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    .border(0.5.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Text(
                                    text = "${rIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }

                            for (cIdx in 0 until colCount) {
                                val rawVal = row.getOrElse(cIdx) { "" }
                                val displayVal = remember(rawVal, currentSheet.rows) {
                                    evaluateCellDisplay(rawVal, currentSheet.rows)
                                }
                                val isSelected = rIdx == selectedRow && cIdx == selectedCol
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .width(cellW)
                                        .height(38.dp)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                                            else MaterialTheme.colorScheme.surface,
                                        )
                                        .border(
                                            width = if (isSelected) 1.5.dp else 0.5.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
                                        )
                                        .clickable {
                                            selectedRow = rIdx
                                            selectedCol = cIdx
                                        }
                                        .padding(horizontal = 8.dp),
                                ) {
                                    Text(
                                        text = displayVal,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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

private fun evaluateCellDisplay(raw: String, grid: List<List<String>>): String {
    if (!raw.startsWith("=")) return raw
    val expr = raw.drop(1).trim().uppercase()
    if (expr.startsWith("SUM(") && expr.endsWith(")")) {
        val range = expr.removePrefix("SUM(").removeSuffix(")")
        val nums = extractRangeNumbers(range, grid)
        return formatNum(nums.sum())
    }
    if ((expr.startsWith("AVG(") || expr.startsWith("AVERAGE(")) && expr.endsWith(")")) {
        val range = expr.substringAfter("(").removeSuffix(")")
        val nums = extractRangeNumbers(range, grid)
        return if (nums.isEmpty()) "0" else formatNum(nums.average())
    }
    return raw
}

private fun extractRangeNumbers(range: String, grid: List<List<String>>): List<Double> {
    val parts = range.split(":")
    if (parts.size != 2) return emptyList()
    val (r1, c1) = parseCellCoord(parts[0].trim()) ?: return emptyList()
    val (r2, c2) = parseCellCoord(parts[1].trim()) ?: return emptyList()
    val list = mutableListOf<Double>()
    for (r in minOf(r1, r2)..maxOf(r1, r2)) {
        for (c in minOf(c1, c2)..maxOf(c1, c2)) {
            grid.getOrNull(r)?.getOrNull(c)?.toDoubleOrNull()?.let { list.add(it) }
        }
    }
    return list
}

private fun parseCellCoord(ref: String): Pair<Int, Int>? {
    var col = 0
    var row = 0
    var seenLetter = false
    var seenDigit = false
    for (ch in ref) {
        when {
            ch in 'A'..'Z' -> {
                seenLetter = true
                col = col * 26 + (ch - 'A' + 1)
            }
            ch.isDigit() -> {
                seenDigit = true
                row = row * 10 + (ch - '0')
            }
        }
    }
    if (!seenLetter || !seenDigit) return null
    return (row - 1).coerceAtLeast(0) to (col - 1).coerceAtLeast(0)
}

private fun formatNum(v: Double): String {
    return if (v % 1.0 == 0.0) v.toLong().toString() else String.format("%.2f", v)
}
