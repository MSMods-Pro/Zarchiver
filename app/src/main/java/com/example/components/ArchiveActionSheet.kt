package com.example.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ArchiveFormat
import com.example.data.FileItem
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings
import com.example.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveActionSheet(
    archiveItem: FileItem,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onViewContents: () -> Unit,
    onExtractHere: () -> Unit,
    onExtractToSubfolder: () -> Unit,
    onExtractTo: () -> Unit,
    onTestIntegrity: () -> Unit,
    onAddFiles: () -> Unit,
    onShare: () -> Unit,
    onInfo: () -> Unit
) {
    val baseName = when {
        archiveItem.name.lowercase().endsWith(".tar.gz") -> archiveItem.name.dropLast(7)
        archiveItem.name.contains('.') -> archiveItem.name.substringBeforeLast('.')
        else -> archiveItem.name
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileLeadingBadge(
                    item = archiveItem,
                    thumbnailsEnabled = false,
                    isSelected = false,
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = archiveItem.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${archiveItem.archiveFormat.label} • ${FormatUtils.formatBytes(archiveItem.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPackRightColors.current.mutedText
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = LocalPackRightColors.current.borderSubtle
            )

            SheetActionRow(
                icon = Icons.Filled.Visibility,
                label = strings.viewContents,
                testTag = "sheet_view_contents",
                onClick = onViewContents
            )
            SheetActionRow(
                icon = Icons.Filled.Unarchive,
                label = strings.extractHere,
                testTag = "sheet_extract_here",
                onClick = onExtractHere
            )
            SheetActionRow(
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                label = strings.extractToSubfolder(baseName),
                testTag = "sheet_extract_subfolder",
                onClick = onExtractToSubfolder
            )
            SheetActionRow(
                icon = Icons.Filled.FolderOpen,
                label = strings.extractTo,
                testTag = "sheet_extract_to",
                onClick = onExtractTo
            )
            SheetActionRow(
                icon = Icons.Filled.VerifiedUser,
                label = strings.testIntegrity,
                testTag = "sheet_test_integrity",
                onClick = onTestIntegrity
            )
            if (archiveItem.archiveFormat == ArchiveFormat.ZIP) {
                SheetActionRow(
                    icon = Icons.Filled.LibraryAdd,
                    label = strings.addFiles,
                    testTag = "sheet_add_files",
                    onClick = onAddFiles
                )
            }
            SheetActionRow(
                icon = Icons.Filled.Share,
                label = strings.exportShare,
                testTag = "sheet_share",
                onClick = onShare
            )
            SheetActionRow(
                icon = Icons.Filled.Info,
                label = strings.info,
                testTag = "sheet_info",
                onClick = onInfo
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
