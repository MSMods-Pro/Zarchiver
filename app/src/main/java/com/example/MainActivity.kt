package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.components.*
import com.example.data.VolumeType
import com.example.screens.*
import com.example.store.*
import com.example.ui.theme.PackRightTheme
import com.example.utils.stringsFor

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSize = calculateWindowSizeClass(this)
            val vm: PackRightViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            val strings = remember(prefs.language) { stringsFor(prefs.language) }

            val activeScreen by vm.activeScreen.collectAsStateWithLifecycle()
            val currentVolume by vm.currentVolume.collectAsStateWithLifecycle()
            val currentVirtualPath by vm.currentVirtualPath.collectAsStateWithLifecycle()
            val items by vm.items.collectAsStateWithLifecycle()
            val isLoading by vm.isLoading.collectAsStateWithLifecycle()
            val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
            val volumeStats by vm.volumeStats.collectAsStateWithLifecycle()
            val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
            val selectedPaths by vm.selectedPaths.collectAsStateWithLifecycle()
            val focusedItem by vm.focusedItem.collectAsStateWithLifecycle()
            val clipboard by vm.clipboard.collectAsStateWithLifecycle()
            val isSearchActive by vm.isSearchActive.collectAsStateWithLifecycle()
            val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
            val searchSubfolders by vm.searchSubfolders.collectAsStateWithLifecycle()

            val actionSheetArchive by vm.actionSheetArchive.collectAsStateWithLifecycle()
            val createArchiveSources by vm.createArchiveSources.collectAsStateWithLifecycle()
            val progressState by vm.progressState.collectAsStateWithLifecycle()
            val conflictDialog by vm.conflictDialog.collectAsStateWithLifecycle()
            val passwordPrompt by vm.passwordPrompt.collectAsStateWithLifecycle()
            val fileInfoDialog by vm.fileInfoDialog.collectAsStateWithLifecycle()
            val previewDialog by vm.previewDialog.collectAsStateWithLifecycle()
            val integrityReport by vm.integrityReport.collectAsStateWithLifecycle()
            val destinationPicker by vm.destinationPickerArchive.collectAsStateWithLifecycle()
            val addFilesTarget by vm.addFilesTargetArchive.collectAsStateWithLifecycle()
            val showNewFolder by vm.showNewFolderDialog.collectAsStateWithLifecycle()
            val renameTarget by vm.renameTarget.collectAsStateWithLifecycle()
            val showDeleteConfirm by vm.showDeleteConfirm.collectAsStateWithLifecycle()
            val showSortDialog by vm.showSortDialog.collectAsStateWithLifecycle()
            val showAboutDialog by vm.showAboutDialog.collectAsStateWithLifecycle()
            val errorDialog by vm.errorDialogMessage.collectAsStateWithLifecycle()
            val snackbarBanner by vm.snackbar.collectAsStateWithLifecycle()
            val archiveViewerState by vm.archiveViewerState.collectAsStateWithLifecycle()

            // Wake Lock / Keep Screen On during active operations
            val keepScreenOn = progressState?.keepScreenOn == true
            DisposableEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // SAF & Android Photo Picker launchers (zero storage permission)
            val importDocsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) vm.importExternalUris(uris)
            }
            val importPhotosLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia()
            ) { uris ->
                if (uris.isNotEmpty()) vm.importExternalUris(uris)
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(snackbarBanner) {
                val banner = snackbarBanner ?: return@LaunchedEffect
                val res = snackbarHostState.showSnackbar(
                    message = banner.message,
                    actionLabel = banner.actionLabel,
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    banner.onAction?.invoke()
                }
                vm.dismissSnackbar()
            }

            PackRightTheme(themeMode = prefs.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!prefs.onboardingCompleted) {
                        OnboardingScreen(
                            strings = strings,
                            onComplete = { vm.completeOnboarding() }
                        )
                    } else {
                        when (activeScreen) {
                            is AppScreen.Browser -> {
                                FileBrowserScreen(
                                    widthSizeClass = windowSize.widthSizeClass,
                                    currentVolume = currentVolume,
                                    currentVirtualPath = currentVirtualPath,
                                    items = items,
                                    isLoading = isLoading,
                                    isRefreshing = isRefreshing,
                                    volumeStats = volumeStats,
                                    bookmarks = bookmarks,
                                    selectedPaths = selectedPaths,
                                    focusedItem = focusedItem,
                                    clipboard = clipboard,
                                    preferences = prefs,
                                    isSearchActive = isSearchActive,
                                    searchQuery = searchQuery,
                                    searchSubfolders = searchSubfolders,
                                    strings = strings,
                                    onNavigateUp = { vm.navigateUp() },
                                    onSwitchVolume = { vm.switchVolume(it) },
                                    onNavigateToPath = { vm.navigateToVirtualPath(it) },
                                    onPullToRefresh = { vm.pullToRefresh() },
                                    onItemClick = { vm.onItemClick(it) },
                                    onItemLongPress = { vm.onItemLongPress(it) },
                                    onToggleSelect = { vm.toggleSelection(it) },
                                    onSelectAll = { vm.selectAll() },
                                    onClearSelection = { vm.clearSelection() },
                                    onToggleSearch = { vm.setSearchActive(it) },
                                    onSearchQueryChange = { vm.updateSearchQuery(it) },
                                    onToggleSearchSubfolders = { vm.toggleSearchSubfolders() },
                                    onToggleGridView = { vm.toggleGridView() },
                                    onOpenSortDialog = { vm.openSortDialog() },
                                    onToggleShowHidden = { vm.toggleShowHidden() },
                                    onToggleBookmark = { vm.toggleBookmarkCurrentFolder() },
                                    onOpenSettings = { vm.openSettings() },
                                    onOpenAbout = { vm.openAboutDialog() },
                                    onCompressSelection = { vm.openCreateArchiveForSelection() },
                                    onCopySelection = { vm.copySelectionToClipboard() },
                                    onMoveSelection = { vm.moveSelectionToClipboard() },
                                    onDeleteSelection = { vm.requestDeleteSelection() },
                                    onRenameSingle = { vm.openRenameDialog(it) },
                                    onInfoSelection = { vm.openFileInfo(it) },
                                    onPasteHere = { vm.pasteClipboardHere() },
                                    onCancelClipboard = { vm.cancelClipboard() },
                                    onNewFolder = { vm.openNewFolderDialog() },
                                    onNewEmptyArchive = { vm.openCreateEmptyArchive() },
                                    onImportFiles = { importDocsLauncher.launch(arrayOf("*/*")) },
                                    onImportPhotos = {
                                        importPhotosLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onOpenArchiveSheet = { vm.openActionSheetFor(it) },
                                    onPreviewItem = { vm.previewFile(it) }
                                )
                            }

                            is AppScreen.ArchiveViewer -> {
                                val av = archiveViewerState
                                if (av != null) {
                                    ArchiveViewerScreen(
                                        state = av,
                                        strings = strings,
                                        onNavigateBack = { vm.navigateUp() },
                                        onBreadcrumbClick = { vm.navigateArchiveBreadcrumb(it) },
                                        onEntryClick = { vm.openArchiveEntry(it) },
                                        onToggleSelect = { vm.toggleArchiveEntrySelection(it) },
                                        onExtractAll = { vm.extractToSubfolder(av.archiveItem) },
                                        onExtractSelected = { vm.extractSelectedArchiveEntries() },
                                        onRemoveSelectedFromZip = { vm.removeSelectedFromZip() },
                                        onAddFilesToZip = { vm.openAddFilesToArchive(av.archiveItem, av.password) }
                                    )
                                }
                            }

                            is AppScreen.Settings -> {
                                SettingsScreen(
                                    preferences = prefs,
                                    strings = strings,
                                    onBack = { vm.closeSettings() },
                                    onSetTheme = { vm.setThemeMode(it) },
                                    onSetExtractMode = { vm.setDefaultExtractMode(it) },
                                    onSetDefaultFormat = { vm.setDefaultFormat(it) },
                                    onSetDefaultLevel = { vm.setDefaultLevel(it) },
                                    onSetShowHidden = { vm.toggleShowHidden() },
                                    onSetFoldersFirst = { vm.setFoldersFirst(it) },
                                    onOpenSortDialog = { vm.openSortDialog() },
                                    onSetThumbnails = { vm.setThumbnailsEnabled(it) },
                                    onSetLanguage = { vm.setLanguage(it) },
                                    onClearTempData = { vm.clearTempData() },
                                    onRestoreSampleWorkspace = { vm.restoreSampleWorkspace() }
                                )
                            }
                        }
                    }

                    // Minimized background progress chip
                    val prog = progressState
                    if (prog != null && prog.isHidden) {
                        MinimizedProgressChip(
                            progress = prog,
                            onClick = { vm.showProgressDialog() },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 64.dp)
                        )
                    }

                    // Snackbar host
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                    )
                }

                // Bottom Sheet & Dialogs
                actionSheetArchive?.let { arc ->
                    ArchiveActionSheet(
                        archiveItem = arc,
                        strings = strings,
                        onDismiss = { vm.dismissActionSheet() },
                        onViewContents = { vm.requestViewArchive(arc) },
                        onExtractHere = { vm.extractHere(arc) },
                        onExtractToSubfolder = { vm.extractToSubfolder(arc) },
                        onExtractTo = { vm.openExtractDestinationPicker(arc) },
                        onTestIntegrity = { vm.requestTestIntegrity(arc) },
                        onAddFiles = { vm.openAddFilesToArchive(arc) },
                        onShare = { vm.dismissActionSheet(); vm.shareFile(arc) },
                        onInfo = { vm.openFileInfo(arc) }
                    )
                }

                createArchiveSources?.let { sources ->
                    CreateArchiveDialog(
                        sources = sources,
                        defaultFormat = prefs.defaultFormat,
                        defaultLevel = prefs.defaultCompressionLevel,
                        strings = strings,
                        onDismiss = { vm.dismissCreateArchive() },
                        onConfirm = { name, fmt, lvl, pwd, split, del, sep ->
                            vm.createArchive(name, fmt, lvl, pwd, split, del, sep)
                        }
                    )
                }

                progressState?.let { prog ->
                    if (!prog.isHidden) {
                        ProgressDialog(
                            state = prog,
                            strings = strings,
                            onToggleKeepScreenOn = { vm.toggleKeepScreenOn() },
                            onHide = { vm.hideProgressDialog() },
                            onCancel = { vm.cancelActiveOperation() }
                        )
                    }
                }

                conflictDialog?.let { conflict ->
                    ConflictDialog(
                        info = conflict.info,
                        strings = strings,
                        onResolve = { res, all -> vm.resolveConflict(res, all) }
                    )
                }

                passwordPrompt?.let { prompt ->
                    PasswordPromptDialog(
                        state = prompt,
                        strings = strings,
                        onDismiss = { vm.dismissPasswordPrompt() },
                        onSubmit = { vm.submitPasswordPrompt(it) }
                    )
                }

                fileInfoDialog?.let { infoState ->
                    FileInfoDialog(
                        state = infoState,
                        strings = strings,
                        onComputeChecksums = { vm.computeInfoChecksums() },
                        onDismiss = { vm.dismissFileInfo() },
                        onCopied = { vm.showBanner(strings.copiedToClipboard) }
                    )
                }

                previewDialog?.let { prev ->
                    PreviewDialog(
                        state = prev,
                        strings = strings,
                        onDismiss = { vm.dismissPreview() }
                    )
                }

                integrityReport?.let { rep ->
                    IntegrityReportDialog(
                        report = rep,
                        strings = strings,
                        onDismiss = { vm.dismissIntegrityReport() }
                    )
                }

                destinationPicker?.let {
                    DestinationPickerDialog(
                        strings = strings,
                        foldersDevice = vm.listAllFoldersForVolume(VolumeType.DEVICE),
                        foldersSdCard = vm.listAllFoldersForVolume(VolumeType.SDCARD),
                        onSelectPath = { vm.confirmExtractDestination(it) },
                        onDismiss = { vm.dismissDestinationPicker() }
                    )
                }

                addFilesTarget?.let {
                    AddFilesToZipDialog(
                        availableItems = items,
                        strings = strings,
                        onDismiss = { vm.dismissAddFilesToArchive() },
                        onConfirm = { vm.addVirtualFilesToZip(it) }
                    )
                }

                if (showNewFolder) {
                    TextInputDialog(
                        title = strings.newFolder,
                        label = strings.folderName,
                        initialValue = "New Folder",
                        strings = strings,
                        testTag = "new_folder_input",
                        onDismiss = { vm.dismissNewFolderDialog() },
                        onConfirm = { vm.createNewFolder(it) }
                    )
                }

                renameTarget?.let { target ->
                    TextInputDialog(
                        title = strings.rename,
                        label = strings.newName,
                        initialValue = target.name,
                        strings = strings,
                        testTag = "rename_input",
                        onDismiss = { vm.dismissRenameDialog() },
                        onConfirm = { vm.confirmRename(it) }
                    )
                }

                if (showDeleteConfirm) {
                    DeleteConfirmDialog(
                        count = selectedPaths.size,
                        strings = strings,
                        onDismiss = { vm.dismissDeleteConfirm() },
                        onConfirm = { vm.confirmDeleteSelection() }
                    )
                }

                if (showSortDialog) {
                    SortDialog(
                        currentField = prefs.sortField,
                        currentOrder = prefs.sortOrder,
                        foldersFirst = prefs.foldersFirst,
                        strings = strings,
                        onApply = { field, order, foldersFirst ->
                            vm.setSort(field, order)
                            vm.setFoldersFirst(foldersFirst)
                            vm.dismissSortDialog()
                        },
                        onDismiss = { vm.dismissSortDialog() }
                    )
                }

                if (showAboutDialog) {
                    AboutDialog(strings = strings, onDismiss = { vm.dismissAboutDialog() })
                }

                errorDialog?.let { msg ->
                    ErrorMessageDialog(message = msg, strings = strings, onDismiss = { vm.dismissErrorDialog() })
                }
            }
        }
    }
}
