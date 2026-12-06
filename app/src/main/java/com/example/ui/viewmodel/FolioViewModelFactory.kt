package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.FolioRepository

class FolioViewModelFactory(
    private val repository: FolioRepository,
    private val docId: String? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(LibraryViewModel::class.java) -> {
                LibraryViewModel(repository) as T
            }
            modelClass.isAssignableFrom(ReaderEditorViewModel::class.java) -> {
                val id = requireNotNull(docId) { "docId is required for ReaderEditorViewModel" }
                ReaderEditorViewModel(id, repository) as T
            }
            modelClass.isAssignableFrom(UniversalEditorViewModel::class.java) -> {
                val id = requireNotNull(docId) { "docId is required for UniversalEditorViewModel" }
                UniversalEditorViewModel(id, repository) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
