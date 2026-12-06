package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FolioRepository
import com.example.model.PdfDocumentRecord
import com.example.model.SupportedFormats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class UniversalEditorUiState(
    val document: PdfDocumentRecord? = null,
    val isBusy: Boolean = false,
    val isAutoSaving: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val externalSyncVersion: Int = 0,
)

sealed class UniversalEditorEvent {
    data class ShowMessage(val message: String) : UniversalEditorEvent()
    data class ExportReady(val file: File, val suggestedName: String, val mimeType: String) : UniversalEditorEvent()
    data class ShareReady(val shareIntent: Intent) : UniversalEditorEvent()
    data class ConvertedToPdf(val pdfDocId: String) : UniversalEditorEvent()
}

class UniversalEditorViewModel(
    private val docId: String,
    private val repository: FolioRepository,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    private val _isAutoSaving = MutableStateFlow(false)
    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private val _historyTick = MutableStateFlow(0)
    private val _externalSyncVersion = MutableStateFlow(0)

    private val _events = MutableSharedFlow<UniversalEditorEvent>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<UniversalEditorUiState> = combine(
        repository.observeDocument(docId),
        _isBusy,
        _isAutoSaving,
        _historyTick,
        _externalSyncVersion,
    ) { doc, busy, saving, _, syncVersion ->
        UniversalEditorUiState(
            document = doc,
            isBusy = busy,
            isAutoSaving = saving,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            externalSyncVersion = syncVersion,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UniversalEditorUiState(),
    )

    fun updateStructuredContent(newContent: String, recordHistory: Boolean = true) {
        val doc = uiState.value.document ?: return
        if (doc.structuredContent == newContent) return
        if (recordHistory) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(doc.structuredContent)
            redoStack.clear()
            _historyTick.value++
        }
        viewModelScope.launch {
            _isAutoSaving.value = true
            try {
                repository.saveDocument(doc.copy(structuredContent = newContent))
            } finally {
                _isAutoSaving.value = false
            }
        }
    }

    fun forceSaveInApp(currentContent: String) {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isAutoSaving.value = true
            try {
                repository.saveDocument(doc.copy(structuredContent = currentContent))
                _events.emit(UniversalEditorEvent.ShowMessage("Saved ${doc.title}.${doc.fileExtension} in library"))
            } finally {
                _isAutoSaving.value = false
            }
        }
    }

    fun rename(newTitle: String) {
        val doc = uiState.value.document ?: return
        if (newTitle.isNotBlank()) {
            viewModelScope.launch {
                repository.renameDocument(doc.id, newTitle)
            }
        }
    }

    fun undo() {
        val doc = uiState.value.document ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(doc.structuredContent)
        _historyTick.value++
        viewModelScope.launch {
            _isAutoSaving.value = true
            try {
                repository.saveDocument(doc.copy(structuredContent = prev))
                _externalSyncVersion.value++
            } finally {
                _isAutoSaving.value = false
            }
        }
    }

    fun redo() {
        val doc = uiState.value.document ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(doc.structuredContent)
        _historyTick.value++
        viewModelScope.launch {
            _isAutoSaving.value = true
            try {
                repository.saveDocument(doc.copy(structuredContent = next))
                _externalSyncVersion.value++
            } finally {
                _isAutoSaving.value = false
            }
        }
    }

    fun exportNative() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val file = repository.exportToNativeFile(doc)
                val ext = doc.fileExtension.ifBlank { "txt" }
                _events.emit(
                    UniversalEditorEvent.ExportReady(
                        file = file,
                        suggestedName = "${doc.title}.$ext",
                        mimeType = SupportedFormats.mimeTypeForExtension(ext),
                    ),
                )
            } catch (t: Throwable) {
                _events.emit(UniversalEditorEvent.ShowMessage(t.message ?: "Export failed"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportAsPdf() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val file = repository.exportToTempPdf(doc)
                _events.emit(
                    UniversalEditorEvent.ExportReady(
                        file = file,
                        suggestedName = "${doc.title}.pdf",
                        mimeType = "application/pdf",
                    ),
                )
            } catch (t: Throwable) {
                _events.emit(UniversalEditorEvent.ShowMessage(t.message ?: "PDF export failed"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun convertAndOpenAsPdf() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val pdfRecord = repository.convertRecordToPdfDocument(doc)
                _events.emit(UniversalEditorEvent.ConvertedToPdf(pdfRecord.id))
            } catch (t: Throwable) {
                _events.emit(UniversalEditorEvent.ShowMessage(t.message ?: "Conversion failed"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun shareNative() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val file = repository.exportToNativeFile(doc)
                val ext = doc.fileExtension.ifBlank { "txt" }
                val intent = repository.buildShareFileIntent(
                    file = file,
                    fileName = "${doc.title}.$ext",
                    mimeType = SupportedFormats.mimeTypeForExtension(ext),
                )
                _events.emit(UniversalEditorEvent.ShareReady(intent))
            } catch (t: Throwable) {
                _events.emit(UniversalEditorEvent.ShowMessage(t.message ?: "Share failed"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun writeExportToUri(file: File, targetUri: Uri, displayName: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.copyFileToUri(file, targetUri)
                val label = displayName?.ifBlank { null } ?: "file"
                _events.emit(UniversalEditorEvent.ShowMessage("Saved $label to device"))
            } catch (t: Throwable) {
                _events.emit(UniversalEditorEvent.ShowMessage(t.message ?: "Save failed"))
            } finally {
                _isBusy.value = false
            }
        }
    }
}
