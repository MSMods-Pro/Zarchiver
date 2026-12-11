package com.example.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ArchiveEntryItem
import com.example.data.ArchiveFormat
import com.example.store.ArchiveViewerState
import com.example.ui.theme.FolderTint
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings
import com.example.utils.FormatUtils

private data class ArchiveDisplayNode(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val compressedSizeBytes: Long,
    val lastModified: Long,
    val isEncrypted: Boolean,
    val rawEntry: ArchiveEntryItem?
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArchiveViewerScreen(
    state: ArchiveViewerState,
    strings: AppStrings,
    onNavigateBack: () -> Unit,
    onBreadcrumbClick: (String) -> Unit,
    onEntryClick: (ArchiveEntryItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onExtractAll: () -> Unit,
    onExtractSelected: () -> Unit,
    onRemoveSelectedFromZip: () -> Unit,
    onAddFilesToZip: () -> Unit
) {
    val extColors = LocalPackRightColors.current
    val isZip = state.archiveItem.archiveFormat == ArchiveFormat.ZIP

    BackHandler { onNavigateBack() }

    // Build virtual directory listing inside archive for state.currentSubPath
    val nodes = remember(state.allEntries, state.currentSubPath) {
        val prefix = state.currentSubPath.trimStart('/')
        val dirMap = linkedMapOf<String, ArchiveDisplayNode>()
        val fileNodes = mutableListOf<ArchiveDisplayNode>()

        for (e in state.allEntries) {
            val norm = e.fullPath.replace('\\', '/').trimStart('/')
            if (prefix.isNotEmpty() && !norm.startsWith(prefix)) continue
            val remainder = norm.removePrefix(prefix).trimEnd('/')
            if (remainder.isEmpty()) continue
            val slashIdx = remainder.indexOf('/')
            if (slashIdx >= 0) {
                val folderName = remainder.substring(0, slashIdx)
                val folderPath = "$prefix$folderName/"
                if (!dirMap.containsKey(folderPath)) {
                    dirMap[folderPath] = ArchiveDisplayNode(
                        name = folderName,
                        fullPath = folderPath,
                        isDirectory = true,
                        sizeBytes = 0L,
                        compressedSizeBytes = 0L,
                        lastModified = e.lastModified,
                        isEncrypted = e.isEncrypted,
                        rawEntry = ArchiveEntryItem(
                            name = folderName,
                            fullPath = folderPath,
                            isDirectory = true,
                            sizeBytes = 0L,
                            compressedSizeBytes = 0L,
                            lastModified = e.lastModified
                        )
                    )
                }
            } else if (e.isDirectory) {
                val folderPath = "$prefix$remainder/"
                dirMap[folderPath] = ArchiveDisplayNode(
                    name = remainder,
                    fullPath = folderPath,
                    isDirectory = true,
                    sizeBytes = 0L,
                    compressedSizeBytes = 0L,
                    lastModified = e.lastModified,
                    isEncrypted = e.isEncrypted,
                    rawEntry = e
                )
            } else {
                fileNodes.add(
                    ArchiveDisplayNode(
                        name = remainder,
                        fullPath = norm,
                        isDirectory = false,
                        sizeBytes = e.sizeBytes,
                        compressedSizeBytes = e.compressedSizeBytes,
                        lastModified = e.lastModified,
                        isEncrypted = e.isEncrypted,
                        rawEntry = e
                    )
                )
            }
        }
        dirMap.values.sortedBy { it.name.lowercase() } + fileNodes.sortedBy { it.name.lowercase() }
    }

    val breadcrumbs = remember(state.currentSubPath) {
        val parts = state.currentSubPath.trim('/').split('/').filter { it.isNotEmpty() }
        val result = mutableListOf("" to state.archiveItem.name)
        var acc = ""
        parts.forEach { part ->
            acc += "$part/"
            result.add(acc to part)
        }
        result
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("archive_viewer_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.archiveItem.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = state.metadata
                        Text(
                            text = if (meta != null) {
                                "${meta.format.label} • ${meta.fileCount} files • ${FormatUtils.formatBytes(meta.totalUncompressedSize)}"
                            } else strings.itemsCount(nodes.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    if (isZip) {
                        IconButton(
                            onClick = onAddFilesToZip,
                            modifier = Modifier.testTag("archive_viewer_add_files")
                        ) {
                            Icon(Icons.Filled.LibraryAdd, contentDescription = strings.addFiles)
                        }
                    }
                    IconButton(
                        onClick = onExtractAll,
                        modifier = Modifier.testTag("archive_viewer_extract_all")
                    ) {
                        Icon(Icons.Filled.Unarchive, contentDescription = strings.extractHere)
                    }
                }
            )
        },
        bottomBar = {
            if (state.selectedFullPaths.isNotEmpty()) {
                Surface(
                    color = extColors.elevatedSurface,
                    tonalElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.selectedFullPaths.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (isZip) {
                            OutlinedButton(
                                onClick = onRemoveSelectedFromZip,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.delete)
                            }
                        }
                        Button(
                            onClick = onExtractSelected,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("archive_extract_selected_button")
                        ) {
                            Icon(Icons.Filled.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.extractSelected)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Breadcrumb bar inside archive
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                breadcrumbs.forEachIndexed { idx, (subPath, label) ->
                    if (idx > 0) {
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = extColors.mutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Surface(
                        onClick = { onBreadcrumbClick(subPath) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (idx == breadcrumbs.lastIndex) MaterialTheme.colorScheme.primaryContainer else extColors.elevatedSurface
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (idx == breadcrumbs.lastIndex) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = extColors.borderSubtle)

            if (nodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = strings.emptyFolderTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = extColors.mutedText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(nodes, key = { it.fullPath }) { node ->
                        val isSelected = node.fullPath in state.selectedFullPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (state.selectedFullPaths.isNotEmpty()) {
                                            onToggleSelect(node.fullPath)
                                        } else {
                                            node.rawEntry?.let(onEntryClick)
                                        }
                                    },
                                    onLongClick = { onToggleSelect(node.fullPath) }
                                )
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                    else MaterialTheme.colorScheme.background
                                )
                                .defaultMinSize(minHeight = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            node.isDirectory -> FolderTint.copy(alpha = 0.16f)
                                            else -> extColors.elevatedSurface
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (node.isDirectory && !isSelected) FolderTint.copy(alpha = 0.3f) else extColors.borderSubtle,
                                        RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isSelected -> Icons.Filled.Check
                                        node.isDirectory -> Icons.Filled.Folder
                                        else -> Icons.AutoMirrored.Filled.InsertDriveFile
                                    },
                                    contentDescription = node.name,
                                    tint = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        node.isDirectory -> FolderTint
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (node.isDirectory) "DIR" else "${FormatUtils.formatBytes(node.sizeBytes)} • ${FormatUtils.formatShortDate(node.lastModified)}",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extColors.mutedText
                                )
                            }
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleSelect(node.fullPath) }
                            )
                        }
                    }
                }
            }
        }
    }
}
