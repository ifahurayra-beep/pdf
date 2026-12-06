package com.example.data

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.local.SignatureDao
import com.example.data.local.SignatureEntity
import com.example.data.preferences.ReaderPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.model.AnnotationItem
import com.example.model.BlankPageStyle
import com.example.model.BookmarkItem
import com.example.model.NormPoint
import com.example.model.PageSpec
import com.example.model.PaperFilter
import com.example.model.PaperSize
import com.example.model.PdfDocumentRecord
import com.example.model.SavedSignature
import com.example.model.ScrollDirection
import com.example.pdf.ImportedPdfInfo
import com.example.pdf.OfficeFileEngine
import com.example.pdf.PageDimensions
import com.example.pdf.PdfEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID

class FolioRepository(
    private val documentDao: DocumentDao,
    private val signatureDao: SignatureDao,
    private val prefsRepo: UserPreferencesRepository,
    private val pdfEngine: PdfEngine,
    private val officeEngine: OfficeFileEngine,
) {
    val allDocuments: Flow<List<PdfDocumentRecord>> =
        documentDao.observeAllDocuments().map { list -> list.map { it.toDomain() } }

    val allSignatures: Flow<List<SavedSignature>> =
        signatureDao.observeAllSignatures().map { list -> list.map { it.toDomain() } }

    val readerPreferences: Flow<ReaderPreferences> = prefsRepo.preferencesFlow

    fun observeDocument(docId: String): Flow<PdfDocumentRecord?> =
        documentDao.observeDocumentById(docId).map { it?.toDomain() }

    suspend fun getDocument(docId: String): PdfDocumentRecord? =
        documentDao.getDocumentById(docId)?.toDomain()

    suspend fun importPdf(uri: Uri): PdfDocumentRecord {
        return importAnyFile(uri)
    }

    suspend fun importAnyFile(uri: Uri): PdfDocumentRecord {
        val record = officeEngine.importAnyFile(uri)
        documentDao.upsertDocument(DocumentEntity.fromDomain(record))
        return record
    }

    suspend fun createUniversalFile(title: String, extension: String): PdfDocumentRecord {
        val record = officeEngine.createNewUniversalDocument(title, extension)
        documentDao.upsertDocument(DocumentEntity.fromDomain(record))
        return record
    }

    suspend fun createBlankPdf(
        title: String,
        style: BlankPageStyle,
        pageCount: Int,
        paperSize: PaperSize,
    ): PdfDocumentRecord {
        val info = pdfEngine.createBlankPdf(title, style, pageCount, paperSize)
        return saveImportedDocument(info)
    }

    suspend fun createPdfFromImages(title: String, imageUris: List<Uri>): PdfDocumentRecord {
        val info = pdfEngine.createPdfFromImages(title, imageUris)
        return saveImportedDocument(info)
    }

    suspend fun mergePdfsIntoNewDocument(title: String, uris: List<Uri>): PdfDocumentRecord {
        if (uris.isEmpty()) error("Select at least one PDF.")
        val first = pdfEngine.importPdfFromUri(uris.first())
        val combinedPages = first.pages.toMutableList()
        for (i in 1 until uris.size) {
            combinedPages.addAll(pdfEngine.importMergePages(uris[i]))
        }
        val mergedFile = pdfEngine.exportDocumentToPdf(combinedPages, emptyMap(), title)
        val now = System.currentTimeMillis()
        val record = PdfDocumentRecord(
            id = first.id,
            title = title.ifBlank { "Merged Document" },
            primaryPdfPath = first.localPdfPath,
            fileSizeBytes = mergedFile.length(),
            pages = combinedPages,
            annotationsByPage = emptyMap(),
            bookmarks = emptyList(),
            lastOpenedPage = 0,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
        )
        documentDao.upsertDocument(DocumentEntity.fromDomain(record))
        return record
    }

    private suspend fun saveImportedDocument(info: ImportedPdfInfo): PdfDocumentRecord {
        val now = System.currentTimeMillis()
        val record = PdfDocumentRecord(
            id = info.id,
            title = info.title,
            primaryPdfPath = info.localPdfPath,
            fileSizeBytes = info.fileSizeBytes,
            pages = info.pages,
            annotationsByPage = emptyMap(),
            bookmarks = emptyList(),
            lastOpenedPage = 0,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
        )
        documentDao.upsertDocument(DocumentEntity.fromDomain(record))
        return record
    }

    suspend fun saveDocument(record: PdfDocumentRecord) {
        val updatedSize = if (record.structuredContent.isNotEmpty()) {
            record.structuredContent.toByteArray(Charsets.UTF_8).size.toLong()
        } else {
            record.fileSizeBytes
        }
        documentDao.upsertDocument(
            DocumentEntity.fromDomain(
                record.copy(
                    fileSizeBytes = updatedSize,
                    updatedAt = System.currentTimeMillis(),
                ),
            ),
        )
    }

    suspend fun renameDocument(docId: String, newTitle: String) {
        val existing = getDocument(docId) ?: return
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            saveDocument(existing.copy(title = trimmed))
        }
    }

    suspend fun togglePin(docId: String) {
        val existing = getDocument(docId) ?: return
        saveDocument(existing.copy(isPinned = !existing.isPinned))
    }

    suspend fun duplicateDocument(docId: String): PdfDocumentRecord? {
        val existing = getDocument(docId) ?: return null
        val newId = UUID.randomUUID().toString()
        val pageIdMap = existing.pages.associate { it.pageId to UUID.randomUUID().toString() }
        val newPages = existing.pages.map { it.copy(pageId = pageIdMap[it.pageId] ?: UUID.randomUUID().toString()) }
        val newAnnotations = existing.annotationsByPage.mapKeys { (oldId, _) -> pageIdMap[oldId] ?: oldId }
        val newBookmarks = existing.bookmarks.map {
            it.copy(id = UUID.randomUUID().toString(), pageId = pageIdMap[it.pageId] ?: it.pageId)
        }
        val now = System.currentTimeMillis()
        val copyRecord = existing.copy(
            id = newId,
            title = "${existing.title} (Copy)",
            pages = newPages,
            annotationsByPage = newAnnotations,
            bookmarks = newBookmarks,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
        )
        documentDao.upsertDocument(DocumentEntity.fromDomain(copyRecord))
        return copyRecord
    }

    suspend fun extractPagesAsNewDocument(
        sourceDoc: PdfDocumentRecord,
        selectedPageIds: Set<String>,
        newTitle: String,
    ): PdfDocumentRecord {
        val selected = sourceDoc.pages.filter { it.pageId in selectedPageIds }
        if (selected.isEmpty()) error("No pages selected to extract.")
        val pageIdMap = selected.associate { it.pageId to UUID.randomUUID().toString() }
        val newPages = selected.map { it.copy(pageId = pageIdMap[it.pageId] ?: UUID.randomUUID().toString()) }
        val newAnnotations = sourceDoc.annotationsByPage
            .filterKeys { it in selectedPageIds }
            .mapKeys { (oldId, _) -> pageIdMap[oldId] ?: oldId }
        val now = System.currentTimeMillis()
        val newRecord = PdfDocumentRecord(
            id = UUID.randomUUID().toString(),
            title = newTitle.ifBlank { "${sourceDoc.title} (Extract)" },
            primaryPdfPath = sourceDoc.primaryPdfPath,
            fileSizeBytes = sourceDoc.fileSizeBytes,
            pages = newPages,
            annotationsByPage = newAnnotations,
            bookmarks = emptyList(),
            lastOpenedPage = 0,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
        )
        documentDao.upsertDocument(DocumentEntity.fromDomain(newRecord))
        return newRecord
    }

    suspend fun deleteDocument(docId: String) {
        val existing = getDocument(docId)
        if (existing != null && existing.pages.isNotEmpty()) {
            pdfEngine.clearCacheForDocument(existing.pages)
        }
        documentDao.deleteDocumentById(docId)
    }

    suspend fun updateLastOpenedPage(docId: String, pageIndex: Int) {
        val existing = getDocument(docId) ?: return
        if (existing.lastOpenedPage != pageIndex) {
            documentDao.upsertDocument(
                DocumentEntity.fromDomain(existing.copy(lastOpenedPage = pageIndex)),
            )
        }
    }

    suspend fun importMergePages(uri: Uri): List<PageSpec> = pdfEngine.importMergePages(uri)

    suspend fun importImageAsset(uri: Uri): String = pdfEngine.importImageAsset(uri)

    suspend fun renderPageBitmap(pageSpec: PageSpec, targetWidthPx: Int): Bitmap? =
        pdfEngine.renderPageBitmap(pageSpec, targetWidthPx)

    suspend fun getPageDimensions(pageSpec: PageSpec): PageDimensions =
        pdfEngine.getPageDimensions(pageSpec)

    suspend fun exportToTempPdf(record: PdfDocumentRecord): File =
        officeEngine.exportStructuredToPdf(record)

    suspend fun exportToNativeFile(record: PdfDocumentRecord): File =
        officeEngine.exportNativeFile(record)

    suspend fun convertRecordToPdfDocument(record: PdfDocumentRecord): PdfDocumentRecord {
        val pdfRecord = officeEngine.convertToEditablePdfRecord(record)
        documentDao.upsertDocument(DocumentEntity.fromDomain(pdfRecord))
        return pdfRecord
    }

    suspend fun copyFileToUri(sourceFile: File, targetUri: Uri) =
        pdfEngine.copyFileToUri(sourceFile, targetUri)

    fun buildSharePdfIntent(pdfFile: File, title: String): Intent =
        pdfEngine.buildSharePdfIntent(pdfFile, title)

    fun buildShareFileIntent(file: File, fileName: String, mimeType: String): Intent =
        officeEngine.buildShareFileIntent(file, fileName, mimeType)

    suspend fun saveSignature(name: String, strokes: List<List<NormPoint>>, colorArgb: Long): SavedSignature {
        val sig = SavedSignature(
            name = name.ifBlank { "My Signature" },
            strokes = strokes,
            colorArgb = colorArgb,
        )
        signatureDao.upsertSignature(SignatureEntity.fromDomain(sig))
        return sig
    }

    suspend fun deleteSignature(sigId: String) = signatureDao.deleteSignatureById(sigId)

    suspend fun setDarkMode(darkMode: Boolean?) = prefsRepo.setDarkMode(darkMode)
    suspend fun setPaperFilter(filter: PaperFilter) = prefsRepo.setPaperFilter(filter)
    suspend fun setScrollDirection(direction: ScrollDirection) = prefsRepo.setScrollDirection(direction)
}
