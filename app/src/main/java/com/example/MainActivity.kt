package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.FolioRepository
import com.example.data.local.FolioDatabase
import com.example.data.preferences.ReaderPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.model.DocKind
import com.example.pdf.OfficeFileEngine
import com.example.pdf.PdfEngine
import com.example.ui.editor.PageOrganizerScreen
import com.example.ui.editor.ReaderEditorScreen
import com.example.ui.library.LibraryScreen
import com.example.ui.theme.FolioPdfTheme
import com.example.ui.universal.PresentationEditorScreen
import com.example.ui.universal.SpreadsheetEditorScreen
import com.example.ui.universal.TextCodeEditorScreen
import com.example.ui.universal.WordDocumentEditorScreen
import com.example.ui.viewmodel.FolioViewModelFactory
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ReaderEditorViewModel
import com.example.ui.viewmodel.UniversalEditorViewModel

object FolioRoutes {
    const val LIBRARY = "library"
    const val READER = "reader/{docId}"
    const val ORGANIZER = "organizer/{docId}"
    const val WORD = "word/{docId}"
    const val SHEET = "sheet/{docId}"
    const val SLIDES = "slides/{docId}"
    const val TEXT = "text/{docId}"

    fun routeFor(docId: String, kind: DocKind): String {
        return when (kind) {
            DocKind.PDF -> "reader/$docId"
            DocKind.DOCX -> "word/$docId"
            DocKind.XLSX -> "sheet/$docId"
            DocKind.PPTX -> "slides/$docId"
            DocKind.TEXT -> "text/$docId"
        }
    }

    fun organizer(docId: String) = "organizer/$docId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialFileUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) {
            intent?.data
        } else null

        val db = FolioDatabase.getInstance(applicationContext)
        val pdfEngine = PdfEngine(applicationContext)
        val officeEngine = OfficeFileEngine(applicationContext, pdfEngine)
        val repository = FolioRepository(
            documentDao = db.documentDao(),
            signatureDao = db.signatureDao(),
            prefsRepo = UserPreferencesRepository(applicationContext),
            pdfEngine = pdfEngine,
            officeEngine = officeEngine,
        )

        setContent {
            val prefs by repository.readerPreferences.collectAsStateWithLifecycle(
                initialValue = ReaderPreferences(),
            )
            val darkTheme = prefs.darkModeOverride ?: isSystemInDarkTheme()

            FolioPdfTheme(darkTheme = darkTheme) {
                val navController = rememberNavController()
                val libraryFactory = remember(repository) { FolioViewModelFactory(repository) }
                val libraryViewModel: LibraryViewModel = viewModel(factory = libraryFactory)

                LaunchedEffect(initialFileUri) {
                    if (initialFileUri != null) {
                        libraryViewModel.importAnyFile(initialFileUri)
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = FolioRoutes.LIBRARY,
                ) {
                    composable(FolioRoutes.LIBRARY) {
                        LibraryScreen(
                            viewModel = libraryViewModel,
                            isDarkTheme = darkTheme,
                            onOpenDocument = { docId, docKind ->
                                navController.navigate(FolioRoutes.routeFor(docId, docKind))
                            },
                        )
                    }

                    composable(
                        route = FolioRoutes.READER,
                        arguments = listOf(navArgument("docId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                        val editorFactory = remember(repository, docId) {
                            FolioViewModelFactory(repository, docId)
                        }
                        val editorViewModel: ReaderEditorViewModel = viewModel(
                            key = "reader_$docId",
                            factory = editorFactory,
                        )
                        ReaderEditorScreen(
                            viewModel = editorViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenOrganizer = {
                                navController.navigate(FolioRoutes.organizer(docId))
                            },
                        )
                    }

                    composable(
                        route = FolioRoutes.ORGANIZER,
                        arguments = listOf(navArgument("docId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                        val editorFactory = remember(repository, docId) {
                            FolioViewModelFactory(repository, docId)
                        }
                        val editorViewModel: ReaderEditorViewModel = viewModel(
                            key = "organizer_$docId",
                            factory = editorFactory,
                        )
                        PageOrganizerScreen(
                            viewModel = editorViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenExtractedDocument = { newDocId ->
                                navController.navigate(FolioRoutes.routeFor(newDocId, DocKind.PDF)) {
                                    popUpTo(FolioRoutes.LIBRARY)
                                }
                            },
                        )
                    }

                    composable(
                        route = FolioRoutes.WORD,
                        arguments = listOf(navArgument("docId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                        val vm: UniversalEditorViewModel = viewModel(
                            key = "word_$docId",
                            factory = remember(repository, docId) { FolioViewModelFactory(repository, docId) },
                        )
                        WordDocumentEditorScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenAsPdf = { pdfId ->
                                navController.navigate(FolioRoutes.routeFor(pdfId, DocKind.PDF))
                            },
                        )
                    }

                    composable(
                        route = FolioRoutes.SHEET,
                        arguments = listOf(navArgument("docId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                        val vm: UniversalEditorViewModel = viewModel(
                            key = "sheet_$docId",
                            factory = remember(repository, docId) { FolioViewModelFactory(repository, docId) },
                        )
                        SpreadsheetEditorScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenAsPdf = { pdfId ->
                                navController.navigate(FolioRoutes.routeFor(pdfId, DocKind.PDF))
                            },
                        )
                    }

                    composable(
                        route = FolioRoutes.SLIDES,
                        arguments = listOf(navArgument("docId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                        val vm: UniversalEditorViewModel = viewModel(
                            key = "slides_$docId",
                            factory = remember(repository, docId) { FolioViewModelFactory(repository, docId) },
                        )
                        PresentationEditorScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenAsPdf = { pdfId ->
                                navController.navigate(FolioRoutes.routeFor(pdfId, DocKind.PDF))
                            },
                        )
                    }

                    composable(
                        route = FolioRoutes.TEXT,
                        arguments = listOf(navArgument("docId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                        val vm: UniversalEditorViewModel = viewModel(
                            key = "text_$docId",
                            factory = remember(repository, docId) { FolioViewModelFactory(repository, docId) },
                        )
                        TextCodeEditorScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenAsPdf = { pdfId ->
                                navController.navigate(FolioRoutes.routeFor(pdfId, DocKind.PDF))
                            },
                        )
                    }
                }
            }
        }
    }
}
