package com.example.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.*
import com.example.store.FileInfoDialogState
import com.example.store.PasswordPromptState
import com.example.store.ProgressUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings
import com.example.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateArchiveDialog(
    sources: List<FileItem>,
    defaultFormat: ArchiveFormat,
    defaultLevel: CompressionLevel,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (
        archiveName: String,
        format: ArchiveFormat,
        level: CompressionLevel,
        password: String?,
        splitSizeBytes: Long,
        deleteSourceFiles: Boolean,
        separateArchives: Boolean
    ) -> Unit
) {
    val creatableFormats = remember {
        listOf(ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.GZ)
    }
    var selectedFormat by remember {
        mutableStateOf(if (defaultFormat.supportsCreate) defaultFormat else ArchiveFormat.ZIP)
    }
    val initialBase = remember(sources) {
        when {
            sources.isEmpty() -> "new_archive"
            sources.size == 1 -> sources.first().name.substringBeforeLast('.').ifEmpty { sources.first().name }
            else -> "packright_bundle"
        }
    }
    var archiveName by remember { mutableStateOf("$initialBase.${selectedFormat.extension}") }
    var selectedLevel by remember { mutableStateOf(defaultLevel) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val splitOptions = listOf(
        strings.noSplit to 0L,
        "10 MB" to 10L * 1024 * 1024,
        "50 MB" to 50L * 1024 * 1024,
        "100 MB" to 100L * 1024 * 1024,
        strings.customMb to -1L
    )
    var splitIndex by remember { mutableIntStateOf(0) }
    var customMbText by remember { mutableStateOf("25") }
    var deleteSource by remember { mutableStateOf(false) }
    var separateArchives by remember { mutableStateOf(false) }

    var formatExpanded by remember { mutableStateOf(false) }
    var levelExpanded by remember { mutableStateOf(false) }
    var splitExpanded by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (sources.isEmpty()) strings.newEmptyArchive else strings.createArchive,
                    style = MaterialTheme.typography.titleLarge
                )

                OutlinedTextField(
                    value = archiveName,
                    onValueChange = { archiveName = it },
                    label = { Text(strings.archiveName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_archive_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = formatExpanded,
                        onExpandedChange = { formatExpanded = !formatExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = selectedFormat.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.format) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = formatExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = formatExpanded,
                            onDismissRequest = { formatExpanded = false }
                        ) {
                            creatableFormats.forEach { fmt ->
                                DropdownMenuItem(
                                    text = { Text(fmt.label) },
                                    onClick = {
                                        selectedFormat = fmt
                                        val cleanBase = archiveName
                                            .removeSuffix(".tar.gz")
                                            .substringBeforeLast('.')
                                            .ifEmpty { initialBase }
                                        archiveName = "$cleanBase.${fmt.extension}"
                                        formatExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = levelExpanded,
                        onExpandedChange = { levelExpanded = !levelExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = strings.levelLabel(selectedLevel),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.compressionLevel) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = levelExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = levelExpanded,
                            onDismissRequest = { levelExpanded = false }
                        ) {
                            CompressionLevel.entries.forEach { lvl ->
                                DropdownMenuItem(
                                    text = { Text(strings.levelLabel(lvl)) },
                                    onClick = {
                                        selectedLevel = lvl
                                        levelExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Password field (AES-256 for ZIP)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    enabled = selectedFormat.supportsPasswordCreate,
                    label = { Text(strings.passwordOptional) },
                    supportingText = if (!selectedFormat.supportsPasswordCreate) {
                        { Text("AES-256 encryption available for ZIP format", style = MaterialTheme.typography.bodySmall) }
                    } else null,
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_archive_password_input")
                )

                // Split into volumes
                ExposedDropdownMenuBox(
                    expanded = splitExpanded,
                    onExpandedChange = { if (selectedFormat.supportsSplit) splitExpanded = !splitExpanded }
                ) {
                    OutlinedTextField(
                        value = splitOptions[splitIndex].first,
                        onValueChange = {},
                        readOnly = true,
                        enabled = selectedFormat.supportsSplit,
                        label = { Text(strings.splitVolumes) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = splitExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = splitExpanded,
                        onDismissRequest = { splitExpanded = false }
                    ) {
                        splitOptions.forEachIndexed { idx, opt ->
                            DropdownMenuItem(
                                text = { Text(opt.first) },
                                onClick = {
                                    splitIndex = idx
                                    splitExpanded = false
                                }
                            )
                        }
                    }
                }

                if (selectedFormat.supportsSplit && splitOptions[splitIndex].second == -1L) {
                    OutlinedTextField(
                        value = customMbText,
                        onValueChange = { customMbText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(strings.customMb) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (sources.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { deleteSource = !deleteSource }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = deleteSource, onCheckedChange = { deleteSource = it })
                        Text(strings.deleteSourceFiles, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (sources.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { separateArchives = !separateArchives }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = separateArchives, onCheckedChange = { separateArchives = it })
                            Text(strings.separateArchives, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.cancel)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val chosenSplit = if (!selectedFormat.supportsSplit) 0L else {
                                val raw = splitOptions[splitIndex].second
                                if (raw == -1L) (customMbText.toLongOrNull() ?: 10L).coerceAtLeast(1L) * 1024L * 1024L else raw
                            }
                            onConfirm(
                                archiveName,
                                selectedFormat,
                                selectedLevel,
                                password.takeIf { it.isNotEmpty() && selectedFormat.supportsPasswordCreate },
                                chosenSplit,
                                deleteSource,
                                separateArchives
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("create_archive_ok_button")
                    ) {
                        Text(strings.ok)
                    }
                }
            }
        }
    }
}

@Composable
fun ProgressDialog(
    state: ProgressUiState,
    strings: AppStrings,
    onToggleKeepScreenOn: () -> Unit,
    onHide: () -> Unit,
    onCancel: () -> Unit
) {
    Dialog(onDismissRequest = onHide) {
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
                Text(text = state.title, style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.currentFile.ifEmpty { "..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalPackRightColors.current.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "${state.percent}%",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { state.percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleKeepScreenOn)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = state.keepScreenOn,
                        onCheckedChange = { onToggleKeepScreenOn() }
                    )
                    Text(strings.keepScreenOn, style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("progress_cancel_button")
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onHide,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("progress_hide_button")
                    ) {
                        Text(strings.hide)
                    }
                }
            }
        }
    }
}

@Composable
fun ConflictDialog(
    info: ConflictInfo,
    strings: AppStrings,
    onResolve: (ConflictResolution, Boolean) -> Unit
) {
    var applyToAll by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { onResolve(ConflictResolution.CANCEL, false) }) {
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = LocalPackRightColors.current.amber
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(strings.overwriteTitle, style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    text = info.targetVirtualPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPackRightColors.current.mutedText
                )

                ConflictCardBlock(
                    label = strings.sourceFile,
                    size = FormatUtils.formatBytes(info.sourceSize),
                    modified = FormatUtils.formatDate(info.sourceModified)
                )
                ConflictCardBlock(
                    label = strings.existingFile,
                    size = FormatUtils.formatBytes(info.existingSize),
                    modified = FormatUtils.formatDate(info.existingModified)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { applyToAll = !applyToAll }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = applyToAll, onCheckedChange = { applyToAll = it })
                    Text(strings.applyToAll, style = MaterialTheme.typography.bodyMedium)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { onResolve(ConflictResolution.CANCEL, false) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.cancel)
                    }
                    Row {
                        OutlinedButton(
                            onClick = { onResolve(ConflictResolution.SKIP, applyToAll) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(strings.skip)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onResolve(ConflictResolution.REPLACE, applyToAll) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(strings.replace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictCardBlock(label: String, size: String, modified: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LocalPackRightColors.current.elevatedSurface)
            .padding(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text("Size: $size", style = MaterialTheme.typography.labelSmall)
        Text("Modified: $modified", style = MaterialTheme.typography.labelSmall, color = LocalPackRightColors.current.mutedText)
    }
}

@Composable
fun FileInfoDialog(
    state: FileInfoDialogState,
    strings: AppStrings,
    onComputeChecksums: () -> Unit,
    onDismiss: () -> Unit,
    onCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val item = state.item

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.fileInfo, style = MaterialTheme.typography.titleLarge)
                Text(item.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                Text(strings.generalInfo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                InfoRow(strings.typeLabel, FormatUtils.detectMimeType(item.name, item.isDirectory), mono = true)
                InfoRow(
                    strings.sizeLabel,
                    if (item.isDirectory) "${item.childCount} items" else FormatUtils.formatSizeWithExactBytes(item.sizeBytes),
                    mono = true
                )
                InfoRow(strings.modifiedLabel, FormatUtils.formatDate(item.lastModified))
                InfoRow(strings.pathLabel, item.virtualPath, mono = true)

                if (!item.isDirectory) {
                    if (state.md5 == null && !state.isComputingHash) {
                        OutlinedButton(
                            onClick = onComputeChecksums,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("compute_checksums_button")
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.computeChecksums)
                        }
                    } else if (state.isComputingHash) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Computing hashes...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        InfoRow("MD5", state.md5.orEmpty(), mono = true)
                        InfoRow("SHA-256", state.sha256.orEmpty(), mono = true)
                    }
                }

                if (item.isArchive) {
                    HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                    Text(strings.archiveInfo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val meta = state.archiveMetadata
                    if (meta != null) {
                        InfoRow(strings.archiveFormatLabel, meta.format.label)
                        InfoRow(strings.compressionMethodLabel, meta.compressionMethod, mono = true)
                        InfoRow(strings.solidLabel, if (meta.isSolid) strings.yes else strings.no)
                        InfoRow(strings.fileCountLabel, "${meta.fileCount} files, ${meta.folderCount} folders", mono = true)
                        InfoRow(strings.contentSizeLabel, FormatUtils.formatSizeWithExactBytes(meta.totalUncompressedSize), mono = true)
                        InfoRow(strings.compressionRatioLabel, "${meta.compressionRatioPercent}%", mono = true)
                    } else if (state.archiveError != null) {
                        Text(state.archiveError, style = MaterialTheme.typography.bodySmall, color = LocalPackRightColors.current.amber)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            val summary = buildString {
                                appendLine(item.name)
                                appendLine("Path: ${item.virtualPath}")
                                appendLine("Size: ${FormatUtils.formatSizeWithExactBytes(item.sizeBytes)}")
                                state.md5?.let { appendLine("MD5: $it") }
                                state.sha256?.let { appendLine("SHA-256: $it") }
                            }
                            clipboard.setText(AnnotatedString(summary))
                            onCopied()
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.copy)
                    }
                    Spacer(Modifier.width(8.dp))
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
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalPackRightColors.current.mutedText)
        Text(
            text = value,
            style = if (mono) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun PasswordPromptDialog(
    state: PasswordPromptState,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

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
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = LocalPackRightColors.current.amber)
                    Spacer(Modifier.width(10.dp))
                    Text(strings.passwordPromptTitle, style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    text = state.archiveItem.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalPackRightColors.current.mutedText
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(strings.enterPassword) },
                    isError = state.errorMessage != null,
                    supportingText = state.errorMessage?.let { err -> { Text(err) } },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (visible) "Hide password" else "Show password"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_prompt_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.cancel)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSubmit(password) },
                        enabled = password.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("password_prompt_unlock_button")
                    ) {
                        Text(strings.unlock)
                    }
                }
            }
        }
    }
}
