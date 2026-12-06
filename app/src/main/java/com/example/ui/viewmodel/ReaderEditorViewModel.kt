package com.example.ui.viewmodel

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FolioRepository
import com.example.data.preferences.ReaderPreferences
import com.example.model.AnnotationItem
import com.example.model.AnnotationTool
import com.example.model.BlankPageStyle
import com.example.model.BookmarkItem
import com.example.model.NormPoint
import com.example.model.PageSource
import com.example.model.PageSpec
import com.example.model.PaperFilter
import com.example.model.PaperSize
import com.example.model.PdfDocumentRecord
import com.example.model.SavedSignature
import com.example.model.ScrollDirection
import com.example.model.ShapeKind
import com.example.pdf.PageDimensions
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class EditorSnapshot(
    val pages: List<PageSpec>,
    val annotationsByPage: Map<String, List<AnnotationItem>>,
)

data class ReaderEditorUiState(
    val document: PdfDocumentRecord? = null,
    val currentPageIndex: Int = 0,
    val activeTool: AnnotationTool = AnnotationTool.VIEW,
    val selectedShapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val selectedColorArgb: Long = 0xFFD9381EL,
    val selectedHighlightColorArgb: Long = 0xFFFFEB3BL,
    val penStrokeWidthNorm: Float = 0.0055f,
    val highlighterStrokeWidthNorm: Float = 0.026f,
    val shapeFilled: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isExporting: Boolean = false,
    val isAutoSaving: Boolean = false,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val savedSignatures: List<SavedSignature> = emptyList(),
    val pendingSignature: SavedSignature? = null,
    val pendingStampLabel: String? = null,
    val pendingImagePath: String? = null,
)

sealed class ReaderEditorEvent {
    data class ShowMessage(val message: String) : ReaderEditorEvent()
    data class ExportReadyForSave(
        val file: File,
        val suggestedFileName: String,
        val mimeType: String = "application/pdf",
    ) : ReaderEditorEvent()
    data class ShareReady(val shareIntent: Intent) : ReaderEditorEvent()
    data class ExtractedNewDocument(val newDocId: String, val title: String) : ReaderEditorEvent()
}

class ReaderEditorViewModel(
    private val docId: String,
    private val repository: FolioRepository,
) : ViewModel() {

    private val _currentPageIndex = MutableStateFlow(0)
    private val _activeTool = MutableStateFlow(AnnotationTool.VIEW)
    private val _selectedShapeKind = MutableStateFlow(ShapeKind.RECTANGLE)
    private val _selectedColorArgb = MutableStateFlow(0xFFD9381EL)
    private val _selectedHighlightColorArgb = MutableStateFlow(0xFFFFEB3BL)
    private val _penStrokeWidthNorm = MutableStateFlow(0.0055f)
    private val _highlighterStrokeWidthNorm = MutableStateFlow(0.026f)
    private val _shapeFilled = MutableStateFlow(false)
    private val _isExporting = MutableStateFlow(false)
    private val _isAutoSaving = MutableStateFlow(false)
    private val _pendingSignature = MutableStateFlow<SavedSignature?>(null)
    private val _pendingStampLabel = MutableStateFlow<String?>(null)
    private val _pendingImagePath = MutableStateFlow<String?>(null)

    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()
    private val _undoRedoTick = MutableStateFlow(0)

    private val _events = MutableSharedFlow<ReaderEditorEvent>()
    val events = _events.asSharedFlow()

    private var initializedInitialPage = false

    val uiState: StateFlow<ReaderEditorUiState> = combine(
        repository.observeDocument(docId),
        _currentPageIndex,
        _activeTool,
        _selectedShapeKind,
        _selectedColorArgb,
        _selectedHighlightColorArgb,
        _penStrokeWidthNorm,
        _highlighterStrokeWidthNorm,
        _shapeFilled,
        _isExporting,
        _isAutoSaving,
        repository.readerPreferences,
        repository.allSignatures,
        _pendingSignature,
        _pendingStampLabel,
        _pendingImagePath,
        _undoRedoTick,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val doc = values[0] as PdfDocumentRecord?
        val pageIdx = values[1] as Int
        val tool = values[2] as AnnotationTool
        val shapeKind = values[3] as ShapeKind
        val colorArgb = values[4] as Long
        val highlightArgb = values[5] as Long
        val penWidth = values[6] as Float
        val hlWidth = values[7] as Float
        val filled = values[8] as Boolean
        val exporting = values[9] as Boolean
        val autoSaving = values[10] as Boolean
        val prefs = values[11] as ReaderPreferences
        val signatures = values[12] as List<SavedSignature>
        val pendingSig = values[13] as SavedSignature?
        val pendingStamp = values[14] as String?
        val pendingImg = values[15] as String?

        if (doc != null && !initializedInitialPage) {
            initializedInitialPage = true
            val safeStart = doc.lastOpenedPage.coerceIn(0, (doc.pages.size - 1).coerceAtLeast(0))
            if (safeStart != pageIdx) {
                _currentPageIndex.value = safeStart
            }
        }

        val clampedIdx = if (doc != null && doc.pages.isNotEmpty()) {
            pageIdx.coerceIn(0, doc.pages.lastIndex)
        } else 0

        ReaderEditorUiState(
            document = doc,
            currentPageIndex = clampedIdx,
            activeTool = tool,
            selectedShapeKind = shapeKind,
            selectedColorArgb = colorArgb,
            selectedHighlightColorArgb = highlightArgb,
            penStrokeWidthNorm = penWidth,
            highlighterStrokeWidthNorm = hlWidth,
            shapeFilled = filled,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            isExporting = exporting,
            isAutoSaving = autoSaving,
            preferences = prefs,
            savedSignatures = signatures,
            pendingSignature = pendingSig,
            pendingStampLabel = pendingStamp,
            pendingImagePath = pendingImg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReaderEditorUiState(),
    )

    fun setCurrentPageIndex(index: Int) {
        val doc = uiState.value.document ?: return
        if (doc.pages.isEmpty()) return
        val clamped = index.coerceIn(0, doc.pages.lastIndex)
        _currentPageIndex.value = clamped
        viewModelScope.launch {
            repository.updateLastOpenedPage(doc.id, clamped)
        }
    }

    fun selectTool(tool: AnnotationTool) {
        _activeTool.value = tool
        if (tool != AnnotationTool.SIGNATURE) _pendingSignature.value = null
        if (tool != AnnotationTool.STAMP) {
            _pendingStampLabel.value = null
            _pendingImagePath.value = null
        }
    }

    fun selectShapeKind(kind: ShapeKind) {
        _selectedShapeKind.value = kind
    }

    fun setShapeFilled(filled: Boolean) {
        _shapeFilled.value = filled
    }

    fun selectColor(argb: Long) {
        if (_activeTool.value == AnnotationTool.HIGHLIGHTER) {
            _selectedHighlightColorArgb.value = argb
        } else {
            _selectedColorArgb.value = argb
        }
    }

    fun setStrokeWidth(norm: Float) {
        if (_activeTool.value == AnnotationTool.HIGHLIGHTER) {
            _highlighterStrokeWidthNorm.value = norm
        } else {
            _penStrokeWidthNorm.value = norm
        }
    }

    fun setPaperFilter(filter: PaperFilter) {
        viewModelScope.launch { repository.setPaperFilter(filter) }
    }

    fun setScrollDirection(direction: ScrollDirection) {
        viewModelScope.launch { repository.setScrollDirection(direction) }
    }

    fun setPendingSignature(signature: SavedSignature) {
        _pendingSignature.value = signature
        _activeTool.value = AnnotationTool.SIGNATURE
    }

    fun setPendingStamp(label: String) {
        _pendingStampLabel.value = label
        _pendingImagePath.value = null
        _activeTool.value = AnnotationTool.STAMP
    }

    fun setPendingImageOverlayFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val path = repository.importImageAsset(uri)
                _pendingImagePath.value = path
                _pendingStampLabel.value = null
                _activeTool.value = AnnotationTool.STAMP
                _events.emit(ReaderEditorEvent.ShowMessage("Tap anywhere on the page to place image"))
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Failed to load image"))
            }
        }
    }

    fun addAnnotation(pageId: String, item: AnnotationItem) {
        val doc = uiState.value.document ?: return
        pushUndoSnapshot(doc)
        val currentList = doc.annotationsByPage[pageId].orEmpty()
        val updatedMap = doc.annotationsByPage.toMutableMap().apply {
            put(pageId, currentList + item)
        }
        persistDoc(doc.copy(annotationsByPage = updatedMap))
    }

    fun updateAnnotation(pageId: String, updatedItem: AnnotationItem) {
        val doc = uiState.value.document ?: return
        pushUndoSnapshot(doc)
        val currentList = doc.annotationsByPage[pageId].orEmpty()
        val updatedList = currentList.map { if (it.id == updatedItem.id) updatedItem else it }
        val updatedMap = doc.annotationsByPage.toMutableMap().apply {
            put(pageId, updatedList)
        }
        persistDoc(doc.copy(annotationsByPage = updatedMap))
    }

    fun moveAnnotationWithoutHistory(pageId: String, updatedItem: AnnotationItem) {
        val doc = uiState.value.document ?: return
        val currentList = doc.annotationsByPage[pageId].orEmpty()
        val updatedList = currentList.map { if (it.id == updatedItem.id) updatedItem else it }
        val updatedMap = doc.annotationsByPage.toMutableMap().apply {
            put(pageId, updatedList)
        }
        persistDoc(doc.copy(annotationsByPage = updatedMap))
    }

    fun removeAnnotation(pageId: String, annotationId: String) {
        val doc = uiState.value.document ?: return
        val currentList = doc.annotationsByPage[pageId].orEmpty()
        if (currentList.none { it.id == annotationId }) return
        pushUndoSnapshot(doc)
        val updatedMap = doc.annotationsByPage.toMutableMap()
        val filtered = currentList.filterNot { it.id == annotationId }
        if (filtered.isEmpty()) updatedMap.remove(pageId) else updatedMap[pageId] = filtered
        persistDoc(doc.copy(annotationsByPage = updatedMap))
    }

    fun clearPageAnnotations(pageId: String) {
        val doc = uiState.value.document ?: return
        if (doc.annotationsByPage[pageId].isNullOrEmpty()) return
        pushUndoSnapshot(doc)
        val updatedMap = doc.annotationsByPage.toMutableMap().apply { remove(pageId) }
        persistDoc(doc.copy(annotationsByPage = updatedMap))
    }

    fun undo() {
        val doc = uiState.value.document ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(EditorSnapshot(doc.pages, doc.annotationsByPage))
        _undoRedoTick.value++
        persistDoc(doc.copy(pages = prev.pages, annotationsByPage = prev.annotationsByPage))
    }

    fun redo() {
        val doc = uiState.value.document ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(EditorSnapshot(doc.pages, doc.annotationsByPage))
        _undoRedoTick.value++
        persistDoc(doc.copy(pages = next.pages, annotationsByPage = next.annotationsByPage))
    }

    fun toggleBookmarkForCurrentPage(customLabel: String? = null) {
        val doc = uiState.value.document ?: return
        val page = doc.pages.getOrNull(uiState.value.currentPageIndex) ?: return
        val existing = doc.bookmarks.find { it.pageId == page.pageId }
        val updatedBookmarks = if (existing != null) {
            doc.bookmarks.filterNot { it.pageId == page.pageId }
        } else {
            val num = uiState.value.currentPageIndex + 1
            doc.bookmarks + BookmarkItem(
                pageId = page.pageId,
                pageNumberOneBased = num,
                label = customLabel?.ifBlank { null } ?: "Page $num",
            )
        }
        persistDoc(doc.copy(bookmarks = updatedBookmarks))
        viewModelScope.launch {
            val msg = if (existing != null) "Bookmark removed" else "Page bookmarked"
            _events.emit(ReaderEditorEvent.ShowMessage(msg))
        }
    }

    // Page Organization Actions
    fun rotatePage(pageId: String, deltaDegrees: Int = 90) {
        val doc = uiState.value.document ?: return
        pushUndoSnapshot(doc)
        val newPages = doc.pages.map { page ->
            if (page.pageId == pageId) {
                page.copy(rotationDegrees = ((page.rotationDegrees + deltaDegrees) % 360 + 360) % 360)
            } else page
        }
        persistDoc(doc.copy(pages = newPages))
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val doc = uiState.value.document ?: return
        if (fromIndex !in doc.pages.indices || toIndex !in doc.pages.indices || fromIndex == toIndex) return
        pushUndoSnapshot(doc)
        val mutable = doc.pages.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        persistDoc(doc.copy(pages = mutable))
    }

    fun duplicatePage(pageIndex: Int) {
        val doc = uiState.value.document ?: return
        val target = doc.pages.getOrNull(pageIndex) ?: return
        pushUndoSnapshot(doc)
        val newPageId = UUID.randomUUID().toString()
        val clonedPage = target.copy(pageId = newPageId)
        val newPages = doc.pages.toMutableList().apply { add(pageIndex + 1, clonedPage) }
        val clonedAnnotations = doc.annotationsByPage[target.pageId].orEmpty()
        val newMap = doc.annotationsByPage.toMutableMap().apply {
            if (clonedAnnotations.isNotEmpty()) put(newPageId, clonedAnnotations)
        }
        persistDoc(doc.copy(pages = newPages, annotationsByPage = newMap))
    }

    fun deletePages(pageIds: Set<String>) {
        val doc = uiState.value.document ?: return
        if (pageIds.isEmpty()) return
        if (doc.pages.size - pageIds.size < 1) {
            viewModelScope.launch {
                _events.emit(ReaderEditorEvent.ShowMessage("A PDF must keep at least 1 page"))
            }
            return
        }
        pushUndoSnapshot(doc)
        val remaining = doc.pages.filterNot { it.pageId in pageIds }
        val remainingMap = doc.annotationsByPage.filterKeys { it !in pageIds }
        val remainingBookmarks = doc.bookmarks.filterNot { it.pageId in pageIds }
        persistDoc(
            doc.copy(
                pages = remaining,
                annotationsByPage = remainingMap,
                bookmarks = remainingBookmarks,
            ),
        )
    }

    fun insertBlankPage(afterIndex: Int, style: BlankPageStyle, paperSize: PaperSize = PaperSize.A4) {
        val doc = uiState.value.document ?: return
        pushUndoSnapshot(doc)
        val newPage = PageSpec(
            source = PageSource.BlankPage(
                style = style,
                widthPt = paperSize.widthPt,
                heightPt = paperSize.heightPt,
            ),
        )
        val insertAt = (afterIndex + 1).coerceIn(0, doc.pages.size)
        val newPages = doc.pages.toMutableList().apply { add(insertAt, newPage) }
        persistDoc(doc.copy(pages = newPages))
    }

    fun insertImagePage(afterIndex: Int, uri: Uri) {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            try {
                val path = repository.importImageAsset(uri)
                pushUndoSnapshot(doc)
                val newPage = PageSpec(source = PageSource.ImagePage(imagePath = path))
                val insertAt = (afterIndex + 1).coerceIn(0, doc.pages.size)
                val newPages = doc.pages.toMutableList().apply { add(insertAt, newPage) }
                persistDoc(doc.copy(pages = newPages))
                _events.emit(ReaderEditorEvent.ShowMessage("Inserted photo page"))
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Failed to insert image"))
            }
        }
    }

    fun mergeExternalPdf(afterIndex: Int, uri: Uri) {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            try {
                val extraPages = repository.importMergePages(uri)
                pushUndoSnapshot(doc)
                val insertAt = (afterIndex + 1).coerceIn(0, doc.pages.size)
                val newPages = doc.pages.toMutableList().apply { addAll(insertAt, extraPages) }
                persistDoc(doc.copy(pages = newPages))
                _events.emit(ReaderEditorEvent.ShowMessage("Merged ${extraPages.size} page(s)"))
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Failed to merge PDF"))
            }
        }
    }

    fun extractSelectedPages(selectedPageIds: Set<String>, newTitle: String) {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            try {
                val newDoc = repository.extractPagesAsNewDocument(doc, selectedPageIds, newTitle)
                _events.emit(ReaderEditorEvent.ExtractedNewDocument(newDoc.id, newDoc.title))
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Extract failed"))
            }
        }
    }

    // Signatures
    fun saveNewSignature(name: String, strokes: List<List<NormPoint>>, colorArgb: Long) {
        viewModelScope.launch {
            val saved = repository.saveSignature(name, strokes, colorArgb)
            _pendingSignature.value = saved
            _activeTool.value = AnnotationTool.SIGNATURE
            _events.emit(ReaderEditorEvent.ShowMessage("Signature saved — tap page to place"))
        }
    }

    fun deleteSavedSignature(sigId: String) {
        viewModelScope.launch {
            repository.deleteSignature(sigId)
            if (_pendingSignature.value?.id == sigId) {
                _pendingSignature.value = null
            }
        }
    }

    // Rendering & Exporting
    suspend fun renderPageBitmap(pageSpec: PageSpec, targetWidthPx: Int): Bitmap? {
        return repository.renderPageBitmap(pageSpec, targetWidthPx)
    }

    suspend fun getPageDimensions(pageSpec: PageSpec): PageDimensions {
        return repository.getPageDimensions(pageSpec)
    }

    fun exportForSaveAs(targetExtension: String? = null) {
        val doc = uiState.value.document ?: return
        val ext = (targetExtension ?: doc.fileExtension).lowercase().trimStart('.').ifBlank { "pdf" }
        val mime = if (ext == "pdf") "application/pdf" else "application/octet-stream"
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = repository.exportToTempPdf(doc)
                _events.emit(
                    ReaderEditorEvent.ExportReadyForSave(
                        file = file,
                        suggestedFileName = "${doc.title}_edited.$ext",
                        mimeType = mime,
                    ),
                )
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Export failed"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun writeExportToUri(tempFile: File, uri: Uri, displayName: String? = null) {
        viewModelScope.launch {
            _isExporting.value = true
            try {
                repository.copyFileToUri(tempFile, uri)
                val label = displayName?.ifBlank { null } ?: "File"
                _events.emit(ReaderEditorEvent.ShowMessage("Saved $label to device"))
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Save failed"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareAnnotatedPdf() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = repository.exportToTempPdf(doc)
                val intent = repository.buildSharePdfIntent(file, doc.title)
                _events.emit(ReaderEditorEvent.ShareReady(intent))
            } catch (t: Throwable) {
                _events.emit(ReaderEditorEvent.ShowMessage(t.message ?: "Share failed"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    private fun pushUndoSnapshot(doc: PdfDocumentRecord) {
        if (undoStack.size >= 30) undoStack.removeFirst()
        undoStack.addLast(EditorSnapshot(doc.pages, doc.annotationsByPage))
        redoStack.clear()
        _undoRedoTick.value++
    }

    private fun persistDoc(updated: PdfDocumentRecord) {
        viewModelScope.launch {
            _isAutoSaving.value = true
            try {
                repository.saveDocument(updated)
            } finally {
                _isAutoSaving.value = false
            }
        }
    }
}
