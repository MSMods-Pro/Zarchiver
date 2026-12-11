package com.example.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookmarkEntity
import com.example.data.FileItem
import com.example.data.VolumeStats
import com.example.data.VolumeType
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings
import com.example.utils.FormatUtils

@Composable
fun VolumeTreePane(
    currentVolume: VolumeType,
    currentVirtualPath: String,
    volumeStats: Map<VolumeType, VolumeStats>,
    bookmarks: List<BookmarkEntity>,
    strings: AppStrings,
    onSelectVolume: (VolumeType) -> Unit,
    onSelectBookmark: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalPackRightColors.current
    Column(
        modifier = modifier
            .width(232.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, extColors.borderSubtle)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "VOLUMES",
            style = MaterialTheme.typography.labelMedium,
            color = extColors.mutedText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
        VolumeNavItem(
            title = strings.deviceMemory,
            subtitle = volumeStats[VolumeType.DEVICE]?.let {
                "${FormatUtils.formatBytes(it.freeBytes)} free"
            } ?: VolumeType.DEVICE.virtualRoot,
            icon = Icons.Filled.Smartphone,
            selected = currentVolume == VolumeType.DEVICE && currentVirtualPath == VolumeType.DEVICE.virtualRoot,
            onClick = { onSelectVolume(VolumeType.DEVICE) }
        )
        VolumeNavItem(
            title = strings.sdCard,
            subtitle = volumeStats[VolumeType.SDCARD]?.let {
                "${FormatUtils.formatBytes(it.freeBytes)} free"
            } ?: VolumeType.SDCARD.virtualRoot,
            icon = Icons.Filled.SdStorage,
            selected = currentVolume == VolumeType.SDCARD && currentVirtualPath == VolumeType.SDCARD.virtualRoot,
            onClick = { onSelectVolume(VolumeType.SDCARD) }
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = strings.bookmarks.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = extColors.mutedText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
        bookmarks.forEach { bm ->
            VolumeNavItem(
                title = bm.title,
                subtitle = bm.virtualPath,
                icon = Icons.Filled.Bookmark,
                selected = currentVirtualPath == bm.virtualPath,
                onClick = { onSelectBookmark(bm.virtualPath) }
            )
        }
    }
}

@Composable
private fun VolumeNavItem(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else LocalPackRightColors.current.elevatedSurface.copy(alpha = 0.55f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (selected) MaterialTheme.colorScheme.primary else LocalPackRightColors.current.mutedText,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPackRightColors.current.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DetailsInspectorPane(
    focusedItem: FileItem?,
    strings: AppStrings,
    onOpenArchiveSheet: (FileItem) -> Unit,
    onOpenInfo: (FileItem) -> Unit,
    onPreview: (FileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalPackRightColors.current
    Column(
        modifier = modifier
            .width(268.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, extColors.borderSubtle)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = strings.fileInfo.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = extColors.mutedText
        )
        if (focusedItem == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.TouchApp,
                        contentDescription = null,
                        tint = extColors.mutedText,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Select an item to inspect details",
                        style = MaterialTheme.typography.bodySmall,
                        color = extColors.mutedText
                    )
                }
            }
        } else {
            FileLeadingBadge(
                item = focusedItem,
                thumbnailsEnabled = true,
                isSelected = false,
                size = 64.dp
            )
            Text(
                text = focusedItem.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = focusedItem.virtualPath,
                style = MaterialTheme.typography.labelSmall,
                color = extColors.mutedText
            )
            HorizontalDivider(color = extColors.borderSubtle)
            InspectorRow(strings.typeLabel, FormatUtils.detectMimeType(focusedItem.name, focusedItem.isDirectory))
            InspectorRow(
                strings.sizeLabel,
                if (focusedItem.isDirectory) "${focusedItem.childCount} items" else FormatUtils.formatSizeWithExactBytes(focusedItem.sizeBytes)
            )
            InspectorRow(strings.modifiedLabel, FormatUtils.formatDate(focusedItem.lastModified))

            Spacer(Modifier.height(4.dp))
            if (focusedItem.isArchive) {
                Button(
                    onClick = { onOpenArchiveSheet(focusedItem) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(strings.viewContents)
                }
            } else if (!focusedItem.isDirectory) {
                Button(
                    onClick = { onPreview(focusedItem) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Preview")
                }
            }
            OutlinedButton(
                onClick = { onOpenInfo(focusedItem) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
            ) {
                Text(strings.computeChecksums)
            }
        }
    }
}

@Composable
private fun InspectorRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalPackRightColors.current.mutedText)
        Text(value, style = MaterialTheme.typography.labelSmall)
    }
}
