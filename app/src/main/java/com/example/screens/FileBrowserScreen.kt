package com.example.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.components.*
import com.example.data.*
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings
import com.example.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileBrowserScreen(
    widthSizeClass: WindowWidthSizeClass,
    currentVolume: VolumeType,
    currentVirtualPath: String,
    items: List<FileItem>,
    isLoading: Boolean,
    isRefreshing: Boolean,
    volumeStats: Map<VolumeType, VolumeStats>,
    bookmarks: List<BookmarkEntity>,
    selectedPaths: Set<String>,
    focusedItem: FileItem?,
    clipboard: ClipboardState?,
    preferences: AppPreferences,
    isSearchActive: Boolean,
    searchQuery: String,
    searchSubfolders: Boolean,
    strings: AppStrings,
    onNavigateUp: () -> Boolean,
    onSwitchVolume: (VolumeType) -> Unit,
    onNavigateToPath: (String) -> Unit,
    onPullToRefresh: () -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongPress: (FileItem) -> Unit,
    onToggleSelect: (FileItem) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSearchSubfolders: () -> Unit,
    onToggleGridView: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onToggleShowHidden: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onCompressSelection: () -> Unit,
    onCopySelection: () -> Unit,
    onMoveSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
    onRenameSingle: (FileItem) -> Unit,
    onInfoSelection: (FileItem) -> Unit,
    onPasteHere: () -> Unit,
    onCancelClipboard: () -> Unit,
    onNewFolder: () -> Unit,
    onNewEmptyArchive: () -> Unit,
    onImportFiles: () -> Unit,
    onImportPhotos: () -> Unit,
    onOpenArchiveSheet: (FileItem) -> Unit,
    onPreviewItem: (FileItem) -> Unit
) {
    val extColors = LocalPackRightColors.current
    val inSelectionMode = selectedPaths.isNotEmpty()
    val canGoUp = currentVirtualPath != currentVolume.virtualRoot || inSelectionMode || isSearchActive
    var showVolumeDropdown by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = canGoUp) {
        onNavigateUp()
    }

    val isBookmarked = remember(bookmarks, currentVirtualPath) {
        bookmarks.any { it.virtualPath == currentVirtualPath }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (inSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = extColors.elevatedSurface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag("selection_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    },
                    title = {
                        Text(
                            text = "${selectedPaths.size}",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFamily
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = onSelectAll,
                            modifier = Modifier.testTag("selection_select_all")
                        ) {
                            Icon(Icons.Filled.SelectAll, contentDescription = strings.selectAll)
                        }
                        IconButton(
                            onClick = onCompressSelection,
                            modifier = Modifier.testTag("selection_compress")
                        ) {
                            Icon(Icons.Filled.Archive, contentDescription = strings.compress, tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = onCopySelection,
                            modifier = Modifier.testTag("selection_copy")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = strings.copy)
                        }
                        IconButton(
                            onClick = onMoveSelection,
                            modifier = Modifier.testTag("selection_move")
                        ) {
                            Icon(Icons.Filled.ContentCut, contentDescription = strings.move)
                        }
                        IconButton(
                            onClick = onDeleteSelection,
                            modifier = Modifier.testTag("selection_delete")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                        }
                        val firstSelected = items.firstOrNull { it.absolutePath in selectedPaths }
                        if (firstSelected != null) {
                            var selMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { selMenu = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "More")
                                }
                                DropdownMenu(expanded = selMenu, onDismissRequest = { selMenu = false }) {
                                    if (selectedPaths.size == 1) {
                                        DropdownMenuItem(
                                            text = { Text(strings.rename) },
                                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                                            onClick = {
                                                selMenu = false
                                                onRenameSingle(firstSelected)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(strings.info) },
                                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                        onClick = {
                                            selMenu = false
                                            onInfoSelection(firstSelected)
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(
                            onClick = { onNavigateUp() },
                            enabled = currentVirtualPath != currentVolume.virtualRoot || isSearchActive,
                            modifier = Modifier.testTag("browser_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Up",
                                tint = if (currentVirtualPath != currentVolume.virtualRoot || isSearchActive) {
                                    MaterialTheme.colorScheme.onSurface
                                } else extColors.mutedText.copy(alpha = 0.4f)
                            )
                        }
                    },
                    title = {
                        Box {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showVolumeDropdown = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("breadcrumb_volume_dropdown")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val folderTitle = currentVirtualPath.substringAfterLast('/').ifEmpty { "0" }
                                    Text(
                                        text = if (currentVirtualPath == currentVolume.virtualRoot) {
                                            if (currentVolume == VolumeType.DEVICE) strings.deviceMemory else strings.sdCard
                                        } else folderTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Switch volume", modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    text = currentVirtualPath,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extColors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            DropdownMenu(
                                expanded = showVolumeDropdown,
                                onDismissRequest = { showVolumeDropdown = false },
                                modifier = Modifier.widthIn(min = 260.dp)
                            ) {
                                VolumeDropdownItem(
                                    title = strings.deviceMemory,
                                    path = VolumeType.DEVICE.virtualRoot,
                                    stats = volumeStats[VolumeType.DEVICE],
                                    icon = Icons.Filled.Smartphone,
                                    onClick = {
                                        showVolumeDropdown = false
                                        onSwitchVolume(VolumeType.DEVICE)
                                    }
                                )
                                VolumeDropdownItem(
                                    title = strings.sdCard,
                                    path = VolumeType.SDCARD.virtualRoot,
                                    stats = volumeStats[VolumeType.SDCARD],
                                    icon = Icons.Filled.SdStorage,
                                    onClick = {
                                        showVolumeDropdown = false
                                        onSwitchVolume(VolumeType.SDCARD)
                                    }
                                )
                                if (bookmarks.isNotEmpty()) {
                                    HorizontalDivider(color = extColors.borderSubtle)
                                    bookmarks.forEach { bm ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(bm.title, style = MaterialTheme.typography.bodyMedium)
                                                    Text(bm.virtualPath, style = MaterialTheme.typography.labelSmall, color = extColors.mutedText)
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = extColors.amber)
                                            },
                                            onClick = {
                                                showVolumeDropdown = false
                                                onNavigateToPath(bm.virtualPath)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onToggleSearch(!isSearchActive) },
                            modifier = Modifier.testTag("browser_search_button")
                        ) {
                            Icon(
                                imageVector = if (isSearchActive) Icons.Filled.SearchOff else Icons.Filled.Search,
                                contentDescription = "Search"
                            )
                        }
                        IconButton(
                            onClick = onToggleGridView,
                            modifier = Modifier.testTag("browser_grid_toggle")
                        ) {
                            Icon(
                                imageVector = if (preferences.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                                contentDescription = "Toggle View"
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("browser_overflow_button")
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Menu")
                            }
                            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(strings.sort) },
                                    leadingIcon = { Icon(Icons.Filled.Sort, contentDescription = null) },
                                    onClick = { showOverflowMenu = false; onOpenSortDialog() }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.showHidden) },
                                    leadingIcon = {
                                        Icon(
                                            if (preferences.showHidden) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = { showOverflowMenu = false; onToggleShowHidden() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBookmarked) strings.removeBookmark else strings.addBookmark) },
                                    leadingIcon = {
                                        Icon(
                                            if (isBookmarked) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = { showOverflowMenu = false; onToggleBookmark() }
                                )
                                HorizontalDivider(color = extColors.borderSubtle)
                                DropdownMenuItem(
                                    text = { Text(strings.settings) },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                    onClick = { showOverflowMenu = false; onOpenSettings() }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.about) },
                                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                    onClick = { showOverflowMenu = false; onOpenAbout() }
                                )
                            }
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimatedVisibility(visible = fabExpanded) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FabActionChip(
                            label = strings.newFolder,
                            icon = Icons.Filled.CreateNewFolder,
                            testTag = "fab_new_folder",
                            onClick = { fabExpanded = false; onNewFolder() }
                        )
                        FabActionChip(
                            label = strings.newEmptyArchive,
                            icon = Icons.Filled.Inventory2,
                            testTag = "fab_new_archive",
                            onClick = { fabExpanded = false; onNewEmptyArchive() }
                        )
                        FabActionChip(
                            label = strings.importFiles,
                            icon = Icons.Filled.UploadFile,
                            testTag = "fab_import_files",
                            onClick = { fabExpanded = false; onImportFiles() }
                        )
                        FabActionChip(
                            label = strings.importPhotos,
                            icon = Icons.Filled.AddPhotoAlternate,
                            testTag = "fab_import_photos",
                            onClick = { fabExpanded = false; onImportPhotos() }
                        )
                    }
                }
                FloatingActionButton(
                    onClick = { fabExpanded = !fabExpanded },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("browser_main_fab")
                ) {
                    Icon(
                        imageVector = if (fabExpanded) Icons.Filled.Close else Icons.Filled.Add,
                        contentDescription = "Add"
                    )
                }
            }
        }
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (widthSizeClass != WindowWidthSizeClass.Compact) {
                VolumeTreePane(
                    currentVolume = currentVolume,
                    currentVirtualPath = currentVirtualPath,
                    volumeStats = volumeStats,
                    bookmarks = bookmarks,
                    strings = strings,
                    onSelectVolume = onSwitchVolume,
                    onSelectBookmark = onNavigateToPath
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // Inline Search Bar
                AnimatedVisibility(visible = isSearchActive) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text(strings.searchHint) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("inline_search_input")
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = searchSubfolders,
                                onClick = onToggleSearchSubfolders,
                                label = { Text(strings.searchSubfolders) },
                                leadingIcon = {
                                    Icon(
                                        if (searchSubfolders) Icons.Filled.Check else Icons.Filled.AccountTree,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                StorageSummaryStrip(
                    stats = volumeStats[currentVolume],
                    itemCount = items.size,
                    strings = strings
                )
                HorizontalDivider(color = extColors.borderSubtle)

                // Clipboard Paste Banner
                if (clipboard != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (clipboard.isMove) Icons.Filled.ContentCut else Icons.Filled.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "${clipboard.items.size} item(s) ready",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelClipboard) {
                                Text(strings.cancel)
                            }
                            Button(
                                onClick = onPasteHere,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Text(strings.pasteHere)
                            }
                        }
                    }
                }

                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onPullToRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    when {
                        isLoading -> SkeletonFileList()
                        items.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = null,
                                        tint = extColors.mutedText,
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = strings.emptyFolderTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = strings.emptyFolderSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = extColors.mutedText,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        preferences.isGridView -> {
                            val columns = if (widthSizeClass == WindowWidthSizeClass.Compact) 3 else 5
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 96.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(items, key = { it.absolutePath }) { item ->
                                    val selected = item.absolutePath in selectedPaths
                                    GridFileCard(
                                        item = item,
                                        isSelected = selected,
                                        thumbnailsEnabled = preferences.thumbnailsEnabled,
                                        onClick = { onItemClick(item) },
                                        onLongClick = { onItemLongPress(item) },
                                        onBadgeClick = { onToggleSelect(item) }
                                    )
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 96.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(items, key = { it.absolutePath }) { item ->
                                    val selected = item.absolutePath in selectedPaths
                                    ListFileRow(
                                        item = item,
                                        isSelected = selected,
                                        thumbnailsEnabled = preferences.thumbnailsEnabled,
                                        onClick = { onItemClick(item) },
                                        onLongClick = { onItemLongPress(item) },
                                        onBadgeClick = { onToggleSelect(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (widthSizeClass == WindowWidthSizeClass.Expanded) {
                DetailsInspectorPane(
                    focusedItem = focusedItem,
                    strings = strings,
                    onOpenArchiveSheet = onOpenArchiveSheet,
                    onOpenInfo = onInfoSelection,
                    onPreview = onPreviewItem
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListFileRow(
    item: FileItem,
    isSelected: Boolean,
    thumbnailsEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onBadgeClick: () -> Unit
) {
    val extColors = LocalPackRightColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("file_row_${item.name}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                else MaterialTheme.colorScheme.background
            )
            .defaultMinSize(minHeight = 60.dp)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileLeadingBadge(
            item = item,
            thumbnailsEnabled = thumbnailsEnabled,
            isSelected = isSelected,
            size = 44.dp,
            onBadgeClick = onBadgeClick
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = FormatUtils.formatShortDate(item.lastModified),
                style = MaterialTheme.typography.bodySmall,
                color = extColors.mutedText
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (item.isDirectory) "DIR" else FormatUtils.formatBytes(item.sizeBytes),
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = if (item.isDirectory) extColors.amber else extColors.mutedText
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridFileCard(
    item: FileItem,
    isSelected: Boolean,
    thumbnailsEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onBadgeClick: () -> Unit
) {
    val extColors = LocalPackRightColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else extColors.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FileLeadingBadge(
                item = item,
                thumbnailsEnabled = thumbnailsEnabled,
                isSelected = isSelected,
                size = 52.dp,
                onBadgeClick = onBadgeClick
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (item.isDirectory) "DIR" else FormatUtils.formatBytes(item.sizeBytes),
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = extColors.mutedText
            )
        }
    }
}

@Composable
private fun VolumeDropdownItem(
    title: String,
    path: String,
    stats: VolumeStats?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (stats != null) {
                        "$path • ${FormatUtils.formatBytes(stats.freeBytes)}/${FormatUtils.formatBytes(stats.totalBytes)}"
                    } else path,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPackRightColors.current.mutedText
                )
            }
        },
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        onClick = onClick
    )
}

@Composable
private fun FabActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = LocalPackRightColors.current.elevatedSurface,
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalPackRightColors.current.borderSubtle),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
