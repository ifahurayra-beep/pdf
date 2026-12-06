package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FolioRepository
import com.example.data.preferences.ReaderPreferences
import com.example.model.BlankPageStyle
import com.example.model.DocKind
import com.example.model.LibraryFilterCategory
import com.example.model.PageSpec
import com.example.model.PaperSize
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

data class LibraryUiState(
    val documents: List<PdfDocumentRecord> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: LibraryFilterCategory = LibraryFilterCategory.ALL,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val preferences: ReaderPreferences = ReaderPreferences(),
)

sealed class LibraryEvent {
    data class OpenDocument(val docId: String, val docKind: DocKind) : LibraryEvent()
    data class ShowMessage(val message: String) : LibraryEvent()
    data class ExportReadyForUri(val file: File, val suggestedName: String, val mimeType: String) : LibraryEvent()
}

class LibraryViewModel(
    private val repository: FolioRepository,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow(LibraryFilterCategory.ALL)
    private val _isBusy = MutableStateFlow(false)
    private val _busyMessage = MutableStateFlow("")

    private val _events = MutableSharedFlow<LibraryEvent>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allDocuments,
        _searchQuery,
        _selectedCategory,
        _isBusy,
        _busyMessage,
        repository.readerPreferences,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val docs = values[0] as List<PdfDocumentRecord>
        val query = values[1] as String
        val category = values[2] as LibraryFilterCategory
        val busy = values[3] as Boolean
        val msg = values[4] as String
        val prefs = values[5] as ReaderPreferences

        val categoryFiltered = when (category) {
            LibraryFilterCategory.ALL -> docs
            LibraryFilterCategory.PDF_AI -> docs.filter {
                it.docKind == DocKind.PDF || it.fileExtension.equals("ai", ignoreCase = true)
            }
            LibraryFilterCategory.OFFICE -> docs.filter {
                it.docKind == DocKind.DOCX || it.docKind == DocKind.XLSX || it.docKind == DocKind.PPTX
            }
            LibraryFilterCategory.CODE_TEXT -> docs.filter { it.docKind == DocKind.TEXT }
        }

        val filtered = if (query.isBlank()) {
            categoryFiltered
        } else {
            val q = query.trim().lowercase()
            categoryFiltered.filter {
                it.title.lowercase().contains(q) || it.fileExtension.lowercase().contains(q)
            }
        }

        LibraryUiState(
            documents = filtered,
            searchQuery = query,
            selectedCategory = category,
            isBusy = busy,
            busyMessage = msg,
            preferences = prefs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(),
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: LibraryFilterCategory) {
        _selectedCategory.value = category
    }

    fun toggleDarkMode(currentDark: Boolean) {
        viewModelScope.launch {
            repository.setDarkMode(!currentDark)
        }
    }

    fun importPdf(uri: Uri) {
        importAnyFile(uri)
    }

    fun importAnyFile(uri: Uri) {
        viewModelScope.launch {
            runBusy("Opening file…") {
                val doc = repository.importAnyFile(uri)
                _events.emit(LibraryEvent.OpenDocument(doc.id, doc.docKind))
            }
        }
    }

    fun createUniversalFile(title: String, extension: String) {
        viewModelScope.launch {
            runBusy("Creating .${extension.trimStart('.')} file…") {
                val doc = repository.createUniversalFile(title, extension)
                _events.emit(LibraryEvent.OpenDocument(doc.id, doc.docKind))
            }
        }
    }

    fun createBlankPdf(
        title: String,
        style: BlankPageStyle,
        pageCount: Int,
        paperSize: PaperSize,
    ) {
        viewModelScope.launch {
            runBusy("Creating PDF…") {
                val doc = repository.createBlankPdf(title, style, pageCount, paperSize)
                _events.emit(LibraryEvent.OpenDocument(doc.id, doc.docKind))
            }
        }
    }

    fun createPdfFromImages(title: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runBusy("Converting ${uris.size} photo(s) to PDF…") {
                val doc = repository.createPdfFromImages(title, uris)
                _events.emit(LibraryEvent.OpenDocument(doc.id, doc.docKind))
            }
        }
    }

    fun mergePdfs(title: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runBusy("Merging ${uris.size} PDF(s)…") {
                val doc = repository.mergePdfsIntoNewDocument(title, uris)
                _events.emit(LibraryEvent.OpenDocument(doc.id, doc.docKind))
            }
        }
    }

    fun renameDocument(docId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(docId, newTitle)
            _events.emit(LibraryEvent.ShowMessage("Renamed file"))
        }
    }

    fun togglePin(docId: String) {
        viewModelScope.launch {
            repository.togglePin(docId)
        }
    }

    fun duplicateDocument(docId: String) {
        viewModelScope.launch {
            repository.duplicateDocument(docId)
            _events.emit(LibraryEvent.ShowMessage("Created working copy"))
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            repository.deleteDocument(docId)
            _events.emit(LibraryEvent.ShowMessage("Removed from library"))
        }
    }

    fun prepareExport(doc: PdfDocumentRecord) {
        viewModelScope.launch {
            runBusy("Preparing file for export…") {
                val file = repository.exportToNativeFile(doc)
                val ext = doc.fileExtension.ifBlank { "pdf" }
                _events.emit(
                    LibraryEvent.ExportReadyForUri(
                        file = file,
                        suggestedName = "${doc.title}.$ext",
                        mimeType = SupportedFormats.mimeTypeForExtension(ext),
                    ),
                )
            }
        }
    }

    fun prepareExportAsPdf(doc: PdfDocumentRecord) {
        viewModelScope.launch {
            runBusy("Converting to PDF…") {
                val file = repository.exportToTempPdf(doc)
                _events.emit(
                    LibraryEvent.ExportReadyForUri(
                        file = file,
                        suggestedName = "${doc.title}.pdf",
                        mimeType = "application/pdf",
                    ),
                )
            }
        }
    }

    fun writeExportToUri(tempFile: File, targetUri: Uri, displayName: String? = null) {
        viewModelScope.launch {
            runBusy("Saving file to device…") {
                repository.copyFileToUri(tempFile, targetUri)
                val label = displayName?.ifBlank { null } ?: "file"
                _events.emit(LibraryEvent.ShowMessage("Saved $label to device"))
            }
        }
    }

    suspend fun renderThumbnail(pageSpec: PageSpec, widthPx: Int = 260): Bitmap? {
        return repository.renderPageBitmap(pageSpec, widthPx)
    }

    private suspend fun runBusy(message: String, block: suspend () -> Unit) {
        _busyMessage.value = message
        _isBusy.value = true
        try {
            block()
        } catch (t: Throwable) {
            _events.emit(LibraryEvent.ShowMessage(t.message ?: "Operation failed"))
        } finally {
            _isBusy.value = false
            _busyMessage.value = ""
        }
    }
}
