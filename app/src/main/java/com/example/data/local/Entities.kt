package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.DocKind
import com.example.model.PdfDocumentRecord
import com.example.model.SavedSignature
import com.example.pdf.PdfJsonCodec

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val primaryPdfPath: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val lastOpenedPage: Int,
    val pagesJson: String,
    val annotationsJson: String,
    val bookmarksJson: String,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val docKind: String = DocKind.PDF.name,
    val fileExtension: String = "pdf",
    val structuredContent: String = "",
) {
    fun toDomain(): PdfDocumentRecord {
        val kind = runCatching { DocKind.valueOf(docKind) }.getOrDefault(DocKind.PDF)
        return PdfDocumentRecord(
            id = id,
            title = title,
            primaryPdfPath = primaryPdfPath,
            fileSizeBytes = fileSizeBytes,
            pages = PdfJsonCodec.decodePages(pagesJson),
            annotationsByPage = PdfJsonCodec.decodeAnnotations(annotationsJson),
            bookmarks = PdfJsonCodec.decodeBookmarks(bookmarksJson),
            lastOpenedPage = lastOpenedPage,
            isPinned = isPinned,
            createdAt = createdAt,
            updatedAt = updatedAt,
            docKind = kind,
            fileExtension = fileExtension.ifBlank { "pdf" },
            structuredContent = structuredContent,
        )
    }

    companion object {
        fun fromDomain(record: PdfDocumentRecord): DocumentEntity {
            return DocumentEntity(
                id = record.id,
                title = record.title,
                primaryPdfPath = record.primaryPdfPath,
                fileSizeBytes = record.fileSizeBytes,
                pageCount = record.pages.size,
                lastOpenedPage = record.lastOpenedPage,
                pagesJson = PdfJsonCodec.encodePages(record.pages),
                annotationsJson = PdfJsonCodec.encodeAnnotations(record.annotationsByPage),
                bookmarksJson = PdfJsonCodec.encodeBookmarks(record.bookmarks),
                isPinned = record.isPinned,
                createdAt = record.createdAt,
                updatedAt = record.updatedAt,
                docKind = record.docKind.name,
                fileExtension = record.fileExtension,
                structuredContent = record.structuredContent,
            )
        }
    }
}

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey val id: String,
    val name: String,
    val strokesJson: String,
    val colorArgb: Long,
    val createdAt: Long,
) {
    fun toDomain(): SavedSignature {
        return SavedSignature(
            id = id,
            name = name,
            strokes = PdfJsonCodec.decodeStrokeListString(strokesJson),
            colorArgb = colorArgb,
            createdAt = createdAt,
        )
    }

    companion object {
        fun fromDomain(sig: SavedSignature): SignatureEntity {
            return SignatureEntity(
                id = sig.id,
                name = sig.name,
                strokesJson = PdfJsonCodec.encodeStrokeListString(sig.strokes),
                colorArgb = sig.colorArgb,
                createdAt = sig.createdAt,
            )
        }
    }
}
