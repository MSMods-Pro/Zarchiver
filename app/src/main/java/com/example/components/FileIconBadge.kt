package com.example.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.store.ProgressUiState
import com.example.ui.theme.*
import com.example.utils.AppStrings
import com.example.utils.FormatUtils

@Composable
fun FileLeadingBadge(
    item: FileItem,
    thumbnailsEnabled: Boolean,
    isSelected: Boolean,
    size: Dp = 44.dp,
    onBadgeClick: (() -> Unit)? = null
) {
    val extColors = LocalPackRightColors.current
    val shape = RoundedCornerShape(12.dp)
    val badgeModifier = Modifier
        .size(size)
        .clip(shape)
        .then(
            if (onBadgeClick != null) {
                Modifier.clickable(onClick = onBadgeClick)
            } else Modifier
        )

    Box(modifier = badgeModifier, contentAlignment = Alignment.Center) {
        when {
            isSelected -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f), shape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            item.isDirectory -> {
                val folderColor = FolderTint
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(folderColor.copy(alpha = 0.16f))
                        .border(1.dp, folderColor.copy(alpha = 0.3f), shape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (item.name.lowercase()) {
                            "downloads", "download" -> Icons.Filled.FolderCopy
                            "pictures", "dcim" -> Icons.Filled.PhotoLibrary
                            "music" -> Icons.Filled.LibraryMusic
                            "movies" -> Icons.Filled.VideoLibrary
                            "documents" -> Icons.Filled.FolderSpecial
                            else -> Icons.Filled.Folder
                        },
                        contentDescription = "Folder",
                        tint = folderColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            item.isArchive -> {
                val tint = archiveTint(item.archiveFormat)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tint.copy(alpha = 0.16f))
                        .border(1.dp, tint.copy(alpha = 0.45f), shape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Inventory2,
                            contentDescription = "Archive",
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when (item.archiveFormat) {
                                ArchiveFormat.ZIP -> "ZIP"
                                ArchiveFormat.SEVEN_Z -> "7Z"
                                ArchiveFormat.TAR -> "TAR"
                                ArchiveFormat.GZ -> "GZ"
                                ArchiveFormat.RAR -> "RAR"
                                ArchiveFormat.UNKNOWN -> "ARC"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            lineHeight = 10.sp
                        )
                    }
                    if (item.isEncryptedArchive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(extColors.amber),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Encrypted",
                                tint = Color.Black,
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }
                }
            }
            thumbnailsEnabled && item.category == FileCategory.IMAGE -> {
                AsyncImage(
                    model = item.toFile(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, extColors.borderSubtle, shape)
                )
            }
            else -> {
                val (icon, tint) = when (item.category) {
                    FileCategory.IMAGE -> Icons.Filled.Image to ImageTint
                    FileCategory.AUDIO -> Icons.Filled.AudioFile to AudioTint
                    FileCategory.VIDEO -> Icons.Filled.Movie to VideoTint
                    FileCategory.CODE -> Icons.Filled.Code to Color(0xFF38BDF8)
                    FileCategory.DOCUMENT -> Icons.Filled.Description to DocTint
                    else -> Icons.AutoMirrored.Filled.InsertDriveFile to extColors.mutedText
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tint.copy(alpha = 0.14f))
                        .border(1.dp, tint.copy(alpha = 0.28f), shape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = item.category.name,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

fun archiveTint(format: ArchiveFormat): Color = when (format) {
    ArchiveFormat.ZIP -> ArchiveZipTint
    ArchiveFormat.SEVEN_Z -> Archive7zTint
    ArchiveFormat.TAR -> ArchiveTarTint
    ArchiveFormat.GZ -> AmberAccent
    ArchiveFormat.RAR -> ArchiveRarTint
    ArchiveFormat.UNKNOWN -> DocTint
}

@Composable
fun StorageSummaryStrip(
    stats: VolumeStats?,
    itemCount: Int,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val extColors = LocalPackRightColors.current
    val usedRatio = if (stats != null && stats.totalBytes > 0L) {
        (stats.usedBytes.toFloat() / stats.totalBytes.toFloat()).coerceIn(0.01f, 1f)
    } else 0.02f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (stats != null) {
                    strings.storageFreeOf(
                        FormatUtils.formatBytes(stats.freeBytes),
                        FormatUtils.formatBytes(stats.totalBytes)
                    )
                } else "...",
                style = MaterialTheme.typography.labelSmall,
                color = extColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = strings.itemsCount(itemCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { usedRatio },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = extColors.elevatedSurface
        )
    }
}

@Composable
fun SkeletonFileList(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(7) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(placeholderColor)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(placeholderColor)
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.32f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(placeholderColor)
                    )
                }
            }
        }
    }
}

@Composable
fun MinimizedProgressChip(
    progress: ProgressUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .testTag("minimized_progress_chip")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = LocalPackRightColors.current.elevatedSurface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .defaultMinSize(minHeight = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                progress = { progress.percent / 100f },
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${progress.title} • ${progress.percent}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
