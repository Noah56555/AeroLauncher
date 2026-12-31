package com.aero.launcher.files

import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aero.launcher.R
import com.aero.launcher.ui.AeroDeep
import com.aero.launcher.ui.AeroTheme
import com.aero.launcher.ui.glassPanel
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FileExplorerWindow(
    viewModel: FileExplorerViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) {
        viewModel.restoreSavedTree()
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    var showCreateFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SafFileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<SafFileEntry?>(null) }
    var transfer by remember { mutableStateOf<Pair<SafFileEntry, Boolean>?>(null) }
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            transfer = null
            viewModel.chooseTree(uri)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val desktop = availableWidth >= 600.dp
        val initialWidth = if (desktop) minOf(availableWidth * 0.88f, 980.dp) else availableWidth
        val initialHeight = if (desktop) minOf(availableHeight * 0.84f, 760.dp) else availableHeight
        var windowSize by remember(availableWidth, availableHeight, desktop) {
            mutableStateOf(DpSize(initialWidth, initialHeight))
        }
        var windowOffset by remember { mutableStateOf(IntOffset.Zero) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset { if (desktop) windowOffset else IntOffset.Zero }
                .width(windowSize.width)
                .height(windowSize.height)
                .widthIn(min = if (desktop) minOf(420.dp, maxWidth) else 0.dp, max = 980.dp)
                .heightIn(min = if (desktop) minOf(360.dp, maxHeight) else 0.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .glassPanel(
                    shape = RoundedCornerShape(AeroTheme.shapes.window),
                    alpha = AeroTheme.materials.micaAlpha,
                    elevation = 22.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(desktop) {
                        if (desktop) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val horizontalLimit = with(density) {
                                    ((availableWidth - windowSize.width) / 2)
                                        .coerceAtLeast(0.dp)
                                        .roundToPx()
                                }
                                val verticalLimit = with(density) {
                                    ((availableHeight - windowSize.height) / 2)
                                        .coerceAtLeast(0.dp)
                                        .roundToPx()
                                }
                                windowOffset = IntOffset(
                                    (windowOffset.x + drag.x.roundToInt()).coerceIn(
                                        -horizontalLimit,
                                        horizontalLimit
                                    ),
                                    (windowOffset.y + drag.y.roundToInt()).coerceIn(
                                        -verticalLimit,
                                        verticalLimit
                                    )
                                )
                            }
                        }
                    }
                    .padding(start = 20.dp, top = 12.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.file_explorer_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                )
                if (state.treeUri != null) {
                    ExplorerHeaderButton(
                        label = stringResource(R.string.file_refresh),
                        onClick = viewModel::refresh
                    )
                    ExplorerHeaderButton(
                        label = stringResource(R.string.file_new_folder),
                        onClick = { showCreateFolder = true }
                    )
                }
                ExplorerHeaderButton(
                    label = stringResource(R.string.file_choose_folder),
                    onClick = { folderPicker.launch(null) }
                )
                ExplorerHeaderButton(
                    label = stringResource(R.string.close_settings),
                    onClick = onDismiss
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.breadcrumbs.forEachIndexed { index, crumb ->
                    if (index > 0) {
                        Text(
                            text = "›",
                            modifier = Modifier.padding(horizontal = 6.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(color = AeroDeep)
                        )
                    }
                    Text(
                        text = crumb.second.ifBlank {
                            stringResource(R.string.file_selected_folder)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { viewModel.navigateToBreadcrumb(crumb.first) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep)
                    )
                }
            }

            transfer?.let { (entry, move) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (move) R.string.file_move_destination else R.string.file_copy_destination,
                            entry.name
                        ),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep)
                    )
                    TextButton(
                        onClick = {
                            val destination = state.currentDocumentId
                            if (destination != null) {
                                if (move) viewModel.moveTo(entry, destination)
                                else viewModel.copyTo(entry, destination)
                                transfer = null
                            }
                        }
                    ) {
                        Text(stringResource(R.string.file_use_folder))
                    }
                    TextButton(onClick = { transfer = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }

            Text(
                text = stringResource(R.string.file_saf_explanation),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep)
            )

            state.error?.let { error ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            when (error) {
                                FileExplorerError.AccessDenied -> R.string.file_error_access
                                FileExplorerError.ReadFailed -> R.string.file_error_read
                                FileExplorerError.OperationFailed -> R.string.file_error_operation
                                FileExplorerError.OpenFailed -> R.string.file_error_open
                            }
                        ),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep)
                    )
                    TextButton(onClick = viewModel::clearError) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
            }

            if (state.treeUri == null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.file_choose_folder_prompt),
                        style = MaterialTheme.typography.bodyLarge.copy(color = AeroDeep)
                    )
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = { folderPicker.launch(null) }) {
                        Text(stringResource(R.string.file_choose_folder))
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    if (state.entries.isEmpty() && !state.isLoading) {
                        Text(
                            text = stringResource(R.string.file_folder_empty),
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium.copy(color = AeroDeep)
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(state.entries, key = { it.documentId }) { entry ->
                            FileEntryRow(
                                entry = entry,
                                onOpen = { viewModel.open(entry) },
                                onRename = { renameTarget = entry },
                                onDelete = { deleteTarget = entry },
                                onTransfer = { move -> transfer = entry to move }
                            )
                        }
                    }
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(40.dp),
                            color = AeroDeep
                        )
                    }
                }
            }

            if (desktop) {
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .size(32.dp)
                        .pointerInput(density, desktop) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val deltaWidth = with(density) { drag.x.toDp() }
                                val deltaHeight = with(density) { drag.y.toDp() }
                                windowSize = DpSize(
                                    (windowSize.width + deltaWidth).coerceIn(
                                        minOf(420.dp, availableWidth),
                                        availableWidth
                                    ),
                                    (windowSize.height + deltaHeight).coerceIn(
                                        minOf(360.dp, availableHeight),
                                        availableHeight
                                    )
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("◢", style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep))
                }
            }
        }
    }

    if (showCreateFolder) {
        FileNameDialog(
            title = stringResource(R.string.file_new_folder),
            initialValue = "",
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showCreateFolder = false },
            onConfirm = { name ->
                viewModel.createFolder(name)
                showCreateFolder = false
            }
        )
    }
    renameTarget?.let { entry ->
        FileNameDialog(
            title = stringResource(R.string.file_rename),
            initialValue = entry.name,
            confirmLabel = stringResource(R.string.save),
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.rename(entry, name)
                renameTarget = null
            }
        )
    }
    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.file_delete_title)) },
            text = {
                Text(
                    stringResource(R.string.file_delete_confirmation, entry.name)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(entry)
                        deleteTarget = null
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun FileEntryRow(
    entry: SafFileEntry,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onTransfer: (Boolean) -> Unit
) {
    var menuExpanded by remember(entry.documentId) { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.48f))
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (entry.isDirectory) "▰" else "▱",
            modifier = Modifier.width(32.dp),
            style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium.copy(color = AeroDeep)
            )
            Text(
                text = entryMeta(entry),
                style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep.copy(alpha = 0.76f))
            )
        }
        Box {
            Text(
                text = "⋯",
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { menuExpanded = true }
                    .padding(12.dp),
                style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                if (entry.supportsRename) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.file_rename)) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                }
                if (entry.supportsCopy) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.file_copy)) },
                        onClick = {
                            menuExpanded = false
                            onTransfer(false)
                        }
                    )
                }
                if (entry.supportsMove) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.file_move)) },
                        onClick = {
                            menuExpanded = false
                            onTransfer(true)
                        }
                    )
                }
                if (entry.supportsDelete) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerHeaderButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep))
    }
}

@Composable
private fun FileNameDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                enabled = value.isNotBlank(),
                onClick = { onConfirm(value) }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun entryMeta(entry: SafFileEntry): String {
    val context = LocalContext.current
    if (entry.isDirectory) return stringResource(R.string.file_folder)
    val size = when (val bytes = entry.sizeBytes) {
        null -> stringResource(R.string.file_unknown_size)
        else -> when {
            bytes >= 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
            bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
            bytes >= 1_000 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1_000.0)
            else -> stringResource(R.string.file_bytes, bytes)
        }
    }
    val modified = entry.lastModifiedMillis?.let { timestamp ->
        DateFormat.getMediumDateFormat(context).format(Date(timestamp))
    }
    return if (modified == null) size else "$size · $modified"
}
