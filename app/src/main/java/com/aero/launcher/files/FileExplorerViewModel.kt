package com.aero.launcher.files

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

@Immutable
data class SafFileEntry(
    val documentId: String,
    val parentDocumentId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?,
    val flags: Int
) {
    val isDirectory: Boolean get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
    val supportsRename: Boolean
        get() = flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME != 0
    val supportsDelete: Boolean
        get() = flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE != 0
    val supportsCopy: Boolean
        get() = flags and DocumentsContract.Document.FLAG_SUPPORTS_COPY != 0
    val supportsMove: Boolean
        get() = flags and DocumentsContract.Document.FLAG_SUPPORTS_MOVE != 0
}

data class FileExplorerUiState(
    val treeUri: Uri? = null,
    val breadcrumbs: List<Pair<String, String>> = emptyList(),
    val entries: List<SafFileEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: FileExplorerError? = null
) {
    val currentDocumentId: String? get() = breadcrumbs.lastOrNull()?.first
    val currentFolderName: String? get() = breadcrumbs.lastOrNull()?.second
}

enum class FileExplorerError {
    AccessDenied,
    ReadFailed,
    OperationFailed,
    OpenFailed
}

class FileExplorerViewModel(application: Application) : AndroidViewModel(application) {
    private val resolver = application.contentResolver
    private val preferences = application.getSharedPreferences(PREFERENCES_NAME, 0)
    private val mutableState = MutableStateFlow(FileExplorerUiState())
    val state: StateFlow<FileExplorerUiState> = mutableState.asStateFlow()
    private var directoryJob: Job? = null
    private var treeJob: Job? = null
    private var restoreRequested = false

    fun restoreSavedTree() {
        if (restoreRequested) return
        restoreRequested = true
        val savedTree = preferences.getString(KEY_TREE_URI, null)
        if (!savedTree.isNullOrBlank()) {
            openTree(Uri.parse(savedTree), takePermission = false)
        }
    }

    fun chooseTree(uri: Uri) {
        openTree(uri, takePermission = true)
    }

    fun refresh() {
        val current = mutableState.value
        val tree = current.treeUri ?: return
        val folder = current.breadcrumbs.lastOrNull() ?: return
        loadDirectory(tree, current.breadcrumbs, folder.first)
    }

    fun navigateInto(entry: SafFileEntry) {
        if (!entry.isDirectory) return
        val current = mutableState.value
        val tree = current.treeUri ?: return
        val path = current.breadcrumbs + (entry.documentId to entry.name)
        loadDirectory(tree, path, entry.documentId)
    }

    fun navigateUp(): Boolean {
        val current = mutableState.value
        if (current.breadcrumbs.size <= 1) return false
        val path = current.breadcrumbs.dropLast(1)
        val tree = current.treeUri ?: return false
        loadDirectory(tree, path, path.last().first)
        return true
    }

    fun navigateToBreadcrumb(documentId: String) {
        val current = mutableState.value
        val index = current.breadcrumbs.indexOfFirst { it.first == documentId }
        val tree = current.treeUri ?: return
        if (index < 0 || index == current.breadcrumbs.lastIndex) return
        val path = current.breadcrumbs.take(index + 1)
        loadDirectory(tree, path, documentId)
    }

    fun createFolder(name: String) {
        val cleanName = name.trim()
        val current = mutableState.value
        val tree = current.treeUri ?: return
        val parentId = current.currentDocumentId ?: return
        if (cleanName.isEmpty()) return

        runOperation {
            val parentUri = documentUri(tree, parentId)
            val created = DocumentsContract.createDocument(
                resolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                cleanName
            ) ?: throw IOException("The storage provider did not create the folder")
            DocumentsContract.getDocumentId(created)
            refresh()
        }
    }

    fun rename(entry: SafFileEntry, newName: String) {
        val cleanName = newName.trim()
        val tree = mutableState.value.treeUri ?: return
        if (!entry.supportsRename || cleanName.isEmpty()) return

        runOperation {
            val renamed = DocumentsContract.renameDocument(
                resolver,
                documentUri(tree, entry.documentId),
                cleanName
            ) ?: throw IOException("The storage provider did not rename the item")
            DocumentsContract.getDocumentId(renamed)
            refresh()
        }
    }

    fun delete(entry: SafFileEntry) {
        val tree = mutableState.value.treeUri ?: return
        if (!entry.supportsDelete) return

        runOperation {
            if (!DocumentsContract.deleteDocument(resolver, documentUri(tree, entry.documentId))) {
                throw IOException("The storage provider did not delete the item")
            }
            refresh()
        }
    }

    fun copyTo(entry: SafFileEntry, destinationDocumentId: String) {
        val tree = mutableState.value.treeUri ?: return
        if (!entry.supportsCopy) return

        runOperation {
            DocumentsContract.copyDocument(
                resolver,
                documentUri(tree, entry.documentId),
                documentUri(tree, destinationDocumentId)
            ) ?: throw IOException("The storage provider did not copy the item")
            refresh()
        }
    }

    fun moveTo(entry: SafFileEntry, destinationDocumentId: String) {
        val tree = mutableState.value.treeUri ?: return
        if (!entry.supportsMove) return

        runOperation {
            DocumentsContract.moveDocument(
                resolver,
                documentUri(tree, entry.documentId),
                documentUri(tree, entry.parentDocumentId),
                documentUri(tree, destinationDocumentId)
            ) ?: throw IOException("The storage provider did not move the item")
            refresh()
        }
    }

    fun open(entry: SafFileEntry) {
        val tree = mutableState.value.treeUri ?: return
        if (entry.isDirectory) {
            navigateInto(entry)
            return
        }

        val uri = documentUri(tree, entry.documentId)
        try {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, entry.mimeType.ifBlank { "*/*" })
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(intent)
            mutableState.update { it.copy(error = null) }
        } catch (error: ActivityNotFoundException) {
            mutableState.update { it.copy(error = FileExplorerError.OpenFailed) }
        } catch (error: SecurityException) {
            mutableState.update { it.copy(error = FileExplorerError.AccessDenied) }
        }
    }

    fun clearError() {
        mutableState.update { it.copy(error = null) }
    }

    private fun openTree(uri: Uri, takePermission: Boolean) {
        directoryJob?.cancel()
        treeJob?.cancel()
        treeJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            try {
                val rootId = withContext(Dispatchers.IO) {
                    if (takePermission) {
                        resolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                    DocumentsContract.getTreeDocumentId(uri)
                }
                preferences.edit().putString(KEY_TREE_URI, uri.toString()).apply()
                mutableState.update {
                    it.copy(
                        treeUri = uri,
                        breadcrumbs = listOf(rootId to ""),
                        isLoading = true,
                        error = null
                    )
                }
                loadDirectory(uri, listOf(rootId to ""), rootId)
            } catch (error: SecurityException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.AccessDenied)
                }
            } catch (error: IllegalArgumentException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.ReadFailed)
                }
            } catch (error: UnsupportedOperationException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.ReadFailed)
                }
            }
        }
    }

    private fun loadDirectory(
        treeUri: Uri,
        breadcrumbs: List<Pair<String, String>>,
        documentId: String
    ) {
        directoryJob?.cancel()
        directoryJob = viewModelScope.launch {
            mutableState.update {
                it.copy(
                    treeUri = treeUri,
                    breadcrumbs = breadcrumbs,
                    isLoading = true,
                    error = null
                )
            }
            try {
                val entries = withContext(Dispatchers.IO) {
                    queryChildren(treeUri, documentId)
                }
                mutableState.update {
                    it.copy(entries = entries, isLoading = false, error = null)
                }
            } catch (error: SecurityException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.AccessDenied)
                }
            } catch (error: IOException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.ReadFailed)
                }
            } catch (error: IllegalArgumentException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.ReadFailed)
                }
            } catch (error: UnsupportedOperationException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.ReadFailed)
                }
            }
        }
    }

    private fun queryChildren(treeUri: Uri, parentId: String): List<SafFileEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )
        val cursor = resolver.query(childrenUri, columns, null, null, null)
            ?: throw IOException("The storage provider returned no listing")

        return cursor.use {
            val idColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val typeColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeColumn = it.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedColumn = it.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val flagsColumn = it.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
            buildList {
                while (it.moveToNext()) {
                    add(
                        SafFileEntry(
                            documentId = it.getString(idColumn),
                            parentDocumentId = parentId,
                            name = it.getString(nameColumn) ?: "",
                            mimeType = it.getString(typeColumn) ?: "",
                            sizeBytes = if (sizeColumn >= 0 && !it.isNull(sizeColumn)) {
                                it.getLong(sizeColumn)
                            } else null,
                            lastModifiedMillis = if (modifiedColumn >= 0 && !it.isNull(modifiedColumn)) {
                                it.getLong(modifiedColumn)
                            } else null,
                            flags = if (flagsColumn >= 0 && !it.isNull(flagsColumn)) {
                                it.getInt(flagsColumn)
                            } else 0
                        )
                    )
                }
            }.sortedWith(
                compareBy<SafFileEntry> { !it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
        }
    }

    private fun documentUri(treeUri: Uri, documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)

    private fun runOperation(operation: suspend () -> Unit) {
        viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            try {
                withContext(Dispatchers.IO) { operation() }
            } catch (error: SecurityException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.AccessDenied)
                }
            } catch (error: IOException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.OperationFailed)
                }
            } catch (error: UnsupportedOperationException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.OperationFailed)
                }
            } catch (error: IllegalArgumentException) {
                mutableState.update {
                    it.copy(isLoading = false, error = FileExplorerError.OperationFailed)
                }
            }
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "file-explorer"
        const val KEY_TREE_URI = "tree_uri"
    }
}
