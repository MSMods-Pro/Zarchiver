package com.example.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.*
import com.example.store.PreviewDialogState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings
import com.example.utils.FormatUtils
import java.io.File

@Composable
fun PreviewDialog(
    state: PreviewDialogState,
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (state.isImage) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(LocalPackRightColors.current.elevatedSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        val bytes = state.imageBytes
                        if (bytes != null) {
                            val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = state.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else if (state.imageFile != null) {
                            AsyncImage(
                                model = state.imageFile,
                                contentDescription = state.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 380.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(LocalPackRightColors.current.elevatedSurface)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = state.textContent.orEmpty(),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IntegrityReportDialog(
    report: IntegrityReport,
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (report.passed) Icons.Filled.Verified else Icons.Filled.Error,
                        contentDescription = null,
                        tint = if (report.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (report.passed) strings.integrityOkTitle else strings.integrityFailTitle,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Text(
                    text = "${report.archiveName} • ${report.checkedEntries} entries verified",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPackRightColors.current.mutedText
                )
                if (report.errors.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        report.errors.forEach { err ->
                            Text(
                                text = "• $err",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.ok)
                    }
                }
            }
        }
    }
}

@Composable
fun DestinationPickerDialog(
    strings: AppStrings,
    foldersDevice: List<Pair<String, File>>,
    foldersSdCard: List<Pair<String, File>>,
    onSelectPath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedVolume by remember { mutableStateOf(VolumeType.DEVICE) }
    val activeFolders = if (selectedVolume == VolumeType.DEVICE) foldersDevice else foldersSdCard

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.chooseDestination, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedVolume == VolumeType.DEVICE,
                        onClick = { selectedVolume = VolumeType.DEVICE },
                        label = { Text(strings.deviceMemory) }
                    )
                    FilterChip(
                        selected = selectedVolume == VolumeType.SDCARD,
                        onClick = { selectedVolume = VolumeType.SDCARD },
                        label = { Text(strings.sdCard) }
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(activeFolders) { (vPath, _) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPath(vPath) }
                                .defaultMinSize(minHeight = 48.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = LocalPackRightColors.current.amber)
                            Spacer(Modifier.width(10.dp))
                            Text(vPath, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                        Text(strings.cancel)
                    }
                }
            }
        }
    }
}

@Composable
fun AddFilesToZipDialog(
    availableItems: List<FileItem>,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (List<FileItem>) -> Unit
) {
    val nonArchiveFiles = remember(availableItems) {
        availableItems.filter { !it.isDirectory }
    }
    var selected by remember { mutableStateOf(setOf<String>()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.addFiles, style = MaterialTheme.typography.titleLarge)
                if (nonArchiveFiles.isEmpty()) {
                    Text(
                        "No files in current folder to add.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalPackRightColors.current.mutedText
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                    ) {
                        items(nonArchiveFiles, key = { it.absolutePath }) { file ->
                            val isChecked = file.absolutePath in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selected = if (isChecked) selected - file.absolutePath else selected + file.absolutePath
                                    }
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = {
                                        selected = if (isChecked) selected - file.absolutePath else selected + file.absolutePath
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        FormatUtils.formatBytes(file.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalPackRightColors.current.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                        Text(strings.cancel)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(nonArchiveFiles.filter { it.absolutePath in selected }) },
                        enabled = selected.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.ok)
                    }
                }
            }
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    strings: AppStrings,
    testTag: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text(strings.ok) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    count: Int,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(strings.deleteConfirmTitle, style = MaterialTheme.typography.titleLarge) },
        text = { Text(strings.deleteConfirmMessage(count), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("confirm_delete_button")
            ) { Text(strings.delete) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun SortDialog(
    currentField: SortField,
    currentOrder: SortOrder,
    foldersFirst: Boolean,
    strings: AppStrings,
    onApply: (SortField, SortOrder, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var field by remember { mutableStateOf(currentField) }
    var order by remember { mutableStateOf(currentOrder) }
    var folders by remember { mutableStateOf(foldersFirst) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(strings.sort, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SortField.entries.forEach { sf ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { field = sf }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = field == sf, onClick = { field = sf })
                        Text(strings.sortFieldLabel(sf), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = order == SortOrder.ASC,
                        onClick = { order = SortOrder.ASC },
                        label = { Text("Asc") },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = order == SortOrder.DESC,
                        onClick = { order = SortOrder.DESC },
                        label = { Text("Desc") },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { folders = !folders },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = folders, onCheckedChange = { folders = it })
                    Text(strings.foldersFirst, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(field, order, folders) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text(strings.ok) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun AboutDialog(strings: AppStrings, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Filled.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("PackRight", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                "PackRight v1.0\n\nAn original, offline-first archive manager for Android.\n\nCreate & edit ZIP (AES-256 + split volumes), create & extract 7z, TAR, and GZ, and browse/extract RAR4 archives.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp), modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(strings.ok)
            }
        }
    )
}

@Composable
fun ErrorMessageDialog(message: String, strings: AppStrings, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Notice", style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp), modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(strings.ok)
            }
        }
    )
}
