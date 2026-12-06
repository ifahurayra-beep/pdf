package com.example.ui.universal

import android.net.Uri
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.CreateDocumentRequest
import com.example.ui.components.CreateDocumentWithMime
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.UniversalEditorEvent
import com.example.ui.viewmodel.UniversalEditorViewModel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextCodeEditorScreen(
    viewModel: UniversalEditorViewModel,
    onBack: () -> Unit,
    onOpenAsPdf: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val doc = state.document
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var showHtmlPreview by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var fontSizeSp by remember { mutableFloatStateOf(14f) }
    var wrapLines by remember { mutableStateOf(true) }

    var pendingExport by remember { mutableStateOf<Pair<File, String>?>(null) }

    // Keep local TextFieldValue synchronized only on initial doc load or Undo/Redo
    var loadedDocId by remember { mutableStateOf<String?>(null) }
    var lastSyncedRevision by remember { mutableStateOf(-1) }
    var textValue by remember { mutableStateOf(TextFieldValue("")) }

    LaunchedEffect(doc?.id, state.externalSyncVersion) {
        val currentDoc = doc ?: return@LaunchedEffect
        val incoming = currentDoc.structuredContent
        val isDocSwitch = currentDoc.id != loadedDocId
        if (isDocSwitch || state.externalSyncVersion != lastSyncedRevision) {
            loadedDocId = currentDoc.id
            lastSyncedRevision = state.externalSyncVersion
            val sel = TextRange(
                textValue.selection.start.coerceIn(0, incoming.length),
                textValue.selection.end.coerceIn(0, incoming.length),
            )
            textValue = TextFieldValue(incoming, if (isDocSwitch) TextRange.Zero else sel)
        }
    }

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
                    context.startActivity(android.content.Intent.createChooser(event.shareIntent, "Share File"))
                }
                is UniversalEditorEvent.ConvertedToPdf -> onOpenAsPdf(event.pdfDocId)
            }
        }
    }

    val ext = doc?.fileExtension?.lowercase() ?: "txt"
    val supportsPreview = ext in listOf("html", "htm", "svg")
    val isCodeFile = ext !in listOf("txt", "md", "log")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("text_editor_back")) {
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
                                text = doc?.title ?: "Loading…",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = ".${ext.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        val linesCount = textValue.text.count { it == '\n' } + 1
                        val saveLabel = if (state.isAutoSaving) "Saving…" else "✓ Auto-saved"
                        Text(
                            text = "$linesCount lines • ${textValue.text.length} chars • $saveLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (supportsPreview) {
                        IconButton(onClick = { showHtmlPreview = !showHtmlPreview }) {
                            Icon(
                                imageVector = if (showHtmlPreview) Icons.Filled.Code else Icons.Filled.Visibility,
                                contentDescription = if (showHtmlPreview) "Edit source" else "Preview HTML",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = viewModel::redo, enabled = state.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { showFindReplace = !showFindReplace }) {
                        Icon(Icons.Filled.FindReplace, contentDescription = "Find and replace")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            if (ext == "json") {
                                DropdownMenuItem(
                                    text = { Text("Format / Validate JSON") },
                                    leadingIcon = { Icon(Icons.Filled.AutoFixHigh, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        val formatted = tryFormatJson(textValue.text)
                                        if (formatted != null) {
                                            textValue = TextFieldValue(formatted)
                                            viewModel.updateStructuredContent(formatted)
                                            scope.launch { snackbarHostState.showSnackbar("JSON formatted") }
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("Invalid JSON syntax") }
                                        }
                                    },
                                )
                            }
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
            if (!showHtmlPreview && doc != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        val quickSnippets = if (isCodeFile) {
                            listOf("  " to "Tab", "{" to "{", "}" to "}", "(" to "(", ")" to ")", "<" to "<", ">" to ">", "\"" to "\"", ";" to ";", ":" to ":", "=" to "=", "/" to "/")
                        } else {
                            listOf("  " to "Tab", "# " to "# ", "- " to "• ", "\"" to "\"", "(" to "(", ")" to ")", ":" to ":", "—" to "—")
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(quickSnippets) { (insertStr, label) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable {
                                        val next = insertAtCursor(textValue, insertStr)
                                        textValue = next
                                        viewModel.updateStructuredContent(next.text)
                                    },
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(10f) }) {
                                    Text("A-")
                                }
                                TextButton(onClick = { fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(24f) }) {
                                    Text("A+")
                                }
                                TextButton(onClick = { wrapLines = !wrapLines }) {
                                    Text(if (wrapLines) "Wrap: ON" else "Wrap: OFF")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { viewModel.forceSaveInApp(textValue.text) }) {
                                    Text("Save")
                                }
                                TextButton(onClick = { viewModel.exportNative() }) {
                                    Text("Export .$ext")
                                }
                            }
                        }
                    }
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AnimatedVisibility(visible = showFindReplace) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = { findQuery = it },
                                placeholder = { Text("Find…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                placeholder = { Text("Replace…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val matchCount = remember(textValue.text, findQuery) {
                                if (findQuery.isEmpty()) 0
                                else Regex(Regex.escape(findQuery), RegexOption.IGNORE_CASE)
                                    .findAll(textValue.text)
                                    .count()
                            }
                            Text(
                                text = if (findQuery.isEmpty()) "Type text to search" else "$matchCount match(es)",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    enabled = findQuery.isNotEmpty() && matchCount > 0,
                                    onClick = {
                                        val updated = textValue.text.replaceFirst(findQuery, replaceQuery, ignoreCase = true)
                                        textValue = TextFieldValue(updated)
                                        viewModel.updateStructuredContent(updated)
                                    },
                                ) { Text("Replace") }
                                TextButton(
                                    enabled = findQuery.isNotEmpty() && matchCount > 0,
                                    onClick = {
                                        val updated = textValue.text.replace(findQuery, replaceQuery, ignoreCase = true)
                                        textValue = TextFieldValue(updated)
                                        viewModel.updateStructuredContent(updated)
                                    },
                                ) { Text("Replace All") }
                            }
                        }
                    }
                }
            }

            if (showHtmlPreview && supportsPreview) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(null, textValue.text, "text/html", "utf-8", null)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val verticalScroll = rememberScrollState()
                val horizontalScroll = rememberScrollState()
                val focusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                val syntaxVisual = remember(ext, MaterialTheme.colorScheme.onBackground) {
                    CodeSyntaxTransformation(ext)
                }

                val lineCount = remember(textValue.text) {
                    maxOf(1, textValue.text.count { it == '\n' } + 1)
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    focusRequester.requestFocus()
                                    keyboardController?.show()
                                },
                                onDoubleTap = {
                                    focusRequester.requestFocus()
                                    keyboardController?.show()
                                },
                            )
                        },
                ) {
                    val viewportHeight = maxHeight
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewportHeight)
                            .verticalScroll(verticalScroll)
                            .padding(vertical = 10.dp),
                    ) {
                        // Gutter with line numbers
                        Column(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            for (lineNum in 1..lineCount) {
                                Text(
                                    text = lineNum.toString(),
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = (fontSizeSp - 2f).sp,
                                        lineHeight = (fontSizeSp * 1.45f).sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    ),
                                )
                            }
                        }

                        val editorMod = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = (viewportHeight - 24.dp).coerceAtLeast(240.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .let { if (!wrapLines) it.horizontalScroll(horizontalScroll) else it }
                            .focusRequester(focusRequester)

                        BasicTextField(
                            value = textValue,
                            onValueChange = { updated ->
                                textValue = updated
                                viewModel.updateStructuredContent(updated.text)
                            },
                            textStyle = TextStyle(
                                fontFamily = if (isCodeFile) JetBrainsMonoFamily else FontFamily.SansSerif,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.45f).sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            visualTransformation = if (isCodeFile) syntaxVisual else VisualTransformation.None,
                            modifier = editorMod.testTag("code_text_editor_field"),
                        )
                    }
                }
            }
        }
    }
}

private fun insertAtCursor(current: TextFieldValue, snippet: String): TextFieldValue {
    val start = minOf(current.selection.start, current.selection.end).coerceIn(0, current.text.length)
    val end = maxOf(current.selection.start, current.selection.end).coerceIn(0, current.text.length)
    val newText = current.text.substring(0, start) + snippet + current.text.substring(end)
    val cursor = start + snippet.length
    return TextFieldValue(newText, TextRange(cursor, cursor))
}

private fun tryFormatJson(raw: String): String? {
    val trimmed = raw.trim()
    return runCatching {
        when {
            trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
            trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
            else -> null
        }
    }.getOrNull()
}

private class CodeSyntaxTransformation(private val ext: String) : VisualTransformation {
    private val keywordColor = Color(0xFFD9381E)
    private val stringColor = Color(0xFF2E7D5B)
    private val commentColor = Color(0xFF7B808A)
    private val numberColor = Color(0xFF235789)
    private val tagColor = Color(0xFF6B3FA0)

    private val keywordsRegex = Regex(
        "\\b(public|private|protected|class|interface|enum|fun|val|var|function|const|let|return|if|else|for|while|switch|case|break|import|package|new|try|catch|finally|void|int|double|boolean|String|true|false|null|def|from|SELECT|FROM|WHERE|ORDER|BY|INSERT|UPDATE|DELETE)\\b",
    )
    private val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'|`([^`\\\\]|\\\\.)*`")
    private val numberRegex = Regex("\\b\\d+(\\.\\d+)?\\b")
    private val commentRegex = Regex("//[^\\n]*|/\\*[\\s\\S]*?\\*/|#[^\\n]*|<!--([\\s\\S]*?)-->")
    private val xmlTagRegex = Regex("</?[a-zA-Z0-9:_-]+|/?>")

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)
            if (ext in listOf("xml", "html", "htm", "svg")) {
                xmlTagRegex.findAll(raw).forEach { m ->
                    addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
                }
            }
            keywordsRegex.findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
            }
            numberRegex.findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = numberColor), m.range.first, m.range.last + 1)
            }
            stringRegex.findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = stringColor), m.range.first, m.range.last + 1)
            }
            commentRegex.findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = commentColor), m.range.first, m.range.last + 1)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
