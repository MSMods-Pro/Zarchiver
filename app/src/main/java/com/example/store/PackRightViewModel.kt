package com.example.store

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.utils.FormatUtils
import com.example.utils.HapticHelper
import com.example.utils.stringsFor
import com.example.workers.ArchiveEngine
import com.example.workers.ArchivePasswordRequiredException
import com.example.workers.ArchiveUnsupportedException
import com.example.workers.ArchiveWrongPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AppScreen {
    data object Browser : AppScreen
    data class ArchiveViewer(
        val archiveItem: FileItem,
        val password: String?
    ) : AppScreen
    data object Settings : AppScreen
}

data class ProgressUiState(
    val title: String,
    val currentFile: String,
    val percent: Int,
    val isHidden: Boolean = false,
    val keepScreenOn: Boolean = false
)

data class ConflictDialogState(
    val info: ConflictInfo,
    val deferred: CompletableDeferred<Pair<ConflictResolution, Boolean>>
)

enum class PasswordActionType {
    VIEW, EXTRACT, TEST
}

data class PasswordPromptState(
    val archiveItem: FileItem,
    val actionType: PasswordActionType,
    val targetDir: File? = null,
    val selectedEntries: Set<String>? = null,
    val errorMessage: String? = null
)

data class FileInfoDialogState(
    val item: FileItem,
    val md5: String? = null,
    val sha256: String? = null,
    val isComputingHash: Boolean = false,
    val archiveMetadata: ArchiveMetadata? = null,
    val archiveError: String? = null
)

data class PreviewDialogState(
    val title: String,
    val isImage: Boolean,
    val textContent: String? = null,
    val imageFile: File? = null,
    val imageBytes: ByteArray? = null
)

data class SnackbarBanner(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

data class ArchiveViewerState(
    val archiveItem: FileItem,
    val password: String?,
    val metadata: ArchiveMetadata?,
    val allEntries: List<ArchiveEntryItem>,
    val currentSubPath: String = "",
    val selectedFullPaths: Set<String> = emptySet(),
    val isLoading: Boolean = false
)

class PackRightViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val database = PackRightDatabase.getInstance(appContext)
    private val prefsRepo = PreferencesRepository(appContext)
    private val vfsRepo = VfsRepository(appContext, database)

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val bookmarks: StateFlow<List<BookmarkEntity>> = database.bookmarkDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeScreen = MutableStateFlow<AppScreen>(AppScreen.Browser)
    val activeScreen: StateFlow<AppScreen> = _activeScreen.asStateFlow()

    private val _currentVolume = MutableStateFlow(VolumeType.DEVICE)
    val currentVolume: StateFlow<VolumeType> = _currentVolume.asStateFlow()

    private val _currentVirtualPath = MutableStateFlow(VolumeType.DEVICE.virtualRoot)
    val currentVirtualPath: StateFlow<String> = _currentVirtualPath.asStateFlow()

    private val _items = MutableStateFlow<List<FileItem>>(emptyList())
    val items: StateFlow<List<FileItem>> = _items.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _volumeStats = MutableStateFlow<Map<VolumeType, VolumeStats>>(emptyMap())
    val volumeStats: StateFlow<Map<VolumeType, VolumeStats>> = _volumeStats.asStateFlow()

    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private val _focusedItem = MutableStateFlow<FileItem?>(null)
    val focusedItem: StateFlow<FileItem?> = _focusedItem.asStateFlow()

    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchSubfolders = MutableStateFlow(false)
    val searchSubfolders: StateFlow<Boolean> = _searchSubfolders.asStateFlow()

    // Modals & Dialog States
    private val _actionSheetArchive = MutableStateFlow<FileItem?>(null)
    val actionSheetArchive: StateFlow<FileItem?> = _actionSheetArchive.asStateFlow()

    private val _createArchiveSources = MutableStateFlow<List<FileItem>?>(null)
    val createArchiveSources: StateFlow<List<FileItem>?> = _createArchiveSources.asStateFlow()

    private val _progressState = MutableStateFlow<ProgressUiState?>(null)
    val progressState: StateFlow<ProgressUiState?> = _progressState.asStateFlow()

    private val _conflictDialog = MutableStateFlow<ConflictDialogState?>(null)
    val conflictDialog: StateFlow<ConflictDialogState?> = _conflictDialog.asStateFlow()

    private val _passwordPrompt = MutableStateFlow<PasswordPromptState?>(null)
    val passwordPrompt: StateFlow<PasswordPromptState?> = _passwordPrompt.asStateFlow()

    private val _fileInfoDialog = MutableStateFlow<FileInfoDialogState?>(null)
    val fileInfoDialog: StateFlow<FileInfoDialogState?> = _fileInfoDialog.asStateFlow()

    private val _previewDialog = MutableStateFlow<PreviewDialogState?>(null)
    val previewDialog: StateFlow<PreviewDialogState?> = _previewDialog.asStateFlow()

    private val _integrityReport = MutableStateFlow<IntegrityReport?>(null)
    val integrityReport: StateFlow<IntegrityReport?> = _integrityReport.asStateFlow()

    private val _destinationPickerArchive = MutableStateFlow<Pair<FileItem, String?>?>(null)
    val destinationPickerArchive: StateFlow<Pair<FileItem, String?>?> = _destinationPickerArchive.asStateFlow()

    private val _addFilesTargetArchive = MutableStateFlow<Pair<FileItem, String?>?>(null)
    val addFilesTargetArchive: StateFlow<Pair<FileItem, String?>?> = _addFilesTargetArchive.asStateFlow()

    private val _showNewFolderDialog = MutableStateFlow(false)
    val showNewFolderDialog: StateFlow<Boolean> = _showNewFolderDialog.asStateFlow()

    private val _renameTarget = MutableStateFlow<FileItem?>(null)
    val renameTarget: StateFlow<FileItem?> = _renameTarget.asStateFlow()

    private val _showDeleteConfirm = MutableStateFlow(false)
    val showDeleteConfirm: StateFlow<Boolean> = _showDeleteConfirm.asStateFlow()

    private val _showSortDialog = MutableStateFlow(false)
    val showSortDialog: StateFlow<Boolean> = _showSortDialog.asStateFlow()

    private val _showAboutDialog = MutableStateFlow(false)
    val showAboutDialog: StateFlow<Boolean> = _showAboutDialog.asStateFlow()

    private val _errorDialogMessage = MutableStateFlow<String?>(null)
    val errorDialogMessage: StateFlow<String?> = _errorDialogMessage.asStateFlow()

    private val _snackbar = MutableStateFlow<SnackbarBanner?>(null)
    val snackbar: StateFlow<SnackbarBanner?> = _snackbar.asStateFlow()

    private val _archiveViewerState = MutableStateFlow<ArchiveViewerState?>(null)
    val archiveViewerState: StateFlow<ArchiveViewerState?> = _archiveViewerState.asStateFlow()

    private var activeOperationJob: Job? = null
    private var lastDeletedBackups: List<DeletedBackup> = emptyList()

    init {
        viewModelScope.launch {
            vfsRepo.ensureSeeded()
            refreshDirectory(showSkeleton = true)
            refreshVolumeStats()
        }
        viewModelScope.launch {
            combine(preferences, searchQuery, searchSubfolders, isSearchActive) { _, _, _, _ -> Unit }
                .drop(1)
                .collect {
                    refreshDirectory(showSkeleton = false)
                }
        }
    }

    private fun currentDirFile(): File = vfsRepo.resolveVirtualPath(_currentVirtualPath.value).second

    fun refreshDirectory(showSkeleton: Boolean = false) {
        viewModelScope.launch {
            if (showSkeleton) _isLoading.value = true
            val prefs = preferences.value
            val vol = _currentVolume.value
            val dir = currentDirFile()
            val list = if (_isSearchActive.value && _searchQuery.value.isNotBlank()) {
                vfsRepo.searchFiles(
                    volume = vol,
                    dir = dir,
                    query = _searchQuery.value,
                    recursive = _searchSubfolders.value,
                    showHidden = prefs.showHidden,
                    foldersFirst = prefs.foldersFirst,
                    sortField = prefs.sortField,
                    sortOrder = prefs.sortOrder
                )
            } else {
                vfsRepo.listDirectory(
                    volume = vol,
                    dir = dir,
                    showHidden = prefs.showHidden,
                    foldersFirst = prefs.foldersFirst,
                    sortField = prefs.sortField,
                    sortOrder = prefs.sortOrder
                )
            }
            _items.value = list
            _isLoading.value = false
            _isRefreshing.value = false
        }
    }

    fun pullToRefresh() {
        _isRefreshing.value = true
        refreshDirectory(showSkeleton = false)
        refreshVolumeStats()
    }

    fun refreshVolumeStats() {
        viewModelScope.launch {
            val device = vfsRepo.getVolumeStats(VolumeType.DEVICE)
            val sd = vfsRepo.getVolumeStats(VolumeType.SDCARD)
            _volumeStats.value = mapOf(VolumeType.DEVICE to device, VolumeType.SDCARD to sd)
        }
    }

    fun navigateToVirtualPath(virtualPath: String) {
        val (vol, file) = vfsRepo.resolveVirtualPath(virtualPath)
        if (!file.exists()) return
        _currentVolume.value = vol
        _currentVirtualPath.value = vfsRepo.toVirtualPath(vol, file)
        _selectedPaths.value = emptySet()
        _focusedItem.value = null
        _isSearchActive.value = false
        _searchQuery.value = ""
        _activeScreen.value = AppScreen.Browser
        refreshDirectory(showSkeleton = false)
    }

    fun switchVolume(volume: VolumeType) {
        navigateToVirtualPath(volume.virtualRoot)
    }

    fun openFolder(item: FileItem) {
        if (!item.isDirectory) return
        _currentVirtualPath.value = item.virtualPath
        _selectedPaths.value = emptySet()
        _focusedItem.value = null
        _isSearchActive.value = false
        _searchQuery.value = ""
        refreshDirectory(showSkeleton = false)
    }

    fun navigateUp(): Boolean {
        if (_activeScreen.value !is AppScreen.Browser) {
            if (_activeScreen.value is AppScreen.ArchiveViewer) {
                val av = _archiveViewerState.value
                if (av != null && av.currentSubPath.isNotEmpty()) {
                    val parent = av.currentSubPath.trimEnd('/').substringBeforeLast('/', "")
                    _archiveViewerState.value = av.copy(
                        currentSubPath = if (parent.isEmpty()) "" else "$parent/",
                        selectedFullPaths = emptySet()
                    )
                    return true
                }
            }
            _activeScreen.value = AppScreen.Browser
            _archiveViewerState.value = null
            return true
        }
        if (_selectedPaths.value.isNotEmpty()) {
            _selectedPaths.value = emptySet()
            return true
        }
        if (_isSearchActive.value) {
            _isSearchActive.value = false
            _searchQuery.value = ""
            return true
        }
        val cur = _currentVirtualPath.value
        val root = _currentVolume.value.virtualRoot
        if (cur == root) return false
        val parent = cur.substringBeforeLast('/')
        _currentVirtualPath.value = if (parent.length < root.length) root else parent
        _focusedItem.value = null
        refreshDirectory(showSkeleton = false)
        return true
    }

    fun onItemClick(item: FileItem) {
        if (_selectedPaths.value.isNotEmpty()) {
            toggleSelection(item)
            return
        }
        _focusedItem.value = item
        when {
            item.isDirectory -> openFolder(item)
            item.isArchive -> {
                when (preferences.value.defaultExtractMode) {
                    DefaultExtractMode.HERE -> startExtractArchive(item, currentDirFile(), _currentVirtualPath.value, null)
                    DefaultExtractMode.SUBFOLDER -> {
                        val subName = archiveBaseName(item.name)
                        val dest = File(currentDirFile(), subName)
                        startExtractArchive(item, dest, "${_currentVirtualPath.value}/$subName", null)
                    }
                    DefaultExtractMode.ASK -> _actionSheetArchive.value = item
                }
            }
            else -> previewFile(item)
        }
    }

    fun onItemLongPress(item: FileItem) {
        HapticHelper.tick(appContext)
        toggleSelection(item)
    }

    fun toggleSelection(item: FileItem) {
        val current = _selectedPaths.value.toMutableSet()
        if (current.contains(item.absolutePath)) current.remove(item.absolutePath) else current.add(item.absolutePath)
        _selectedPaths.value = current
        if (current.size == 1) {
            _focusedItem.value = _items.value.firstOrNull { it.absolutePath in current }
        }
    }

    fun selectAll() {
        _selectedPaths.value = _items.value.map { it.absolutePath }.toSet()
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun getSelectedItems(): List<FileItem> {
        val paths = _selectedPaths.value
        return _items.value.filter { it.absolutePath in paths }
    }

    fun setSearchActive(active: Boolean) {
        _isSearchActive.value = active
        if (!active) _searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSearchSubfolders() {
        _searchSubfolders.value = !_searchSubfolders.value
    }

    // Archive Action Sheet
    fun dismissActionSheet() {
        _actionSheetArchive.value = null
    }

    fun openActionSheetFor(item: FileItem) {
        _actionSheetArchive.value = item
    }

    fun requestViewArchive(item: FileItem, password: String? = null) {
        _actionSheetArchive.value = null
        viewModelScope.launch {
            try {
                if (password == null && ArchiveEngine.isArchiveEncrypted(item.toFile())) {
                    _passwordPrompt.value = PasswordPromptState(item, PasswordActionType.VIEW)
                    return@launch
                }
                val (meta, entries) = ArchiveEngine.inspectArchive(item.toFile(), password)
                database.recentArchiveDao().record(
                    RecentArchiveEntity(item.virtualPath, item.name, meta.format.label)
                )
                _archiveViewerState.value = ArchiveViewerState(
                    archiveItem = item,
                    password = password,
                    metadata = meta,
                    allEntries = entries
                )
                _activeScreen.value = AppScreen.ArchiveViewer(item, password)
            } catch (_: ArchivePasswordRequiredException) {
                _passwordPrompt.value = PasswordPromptState(item, PasswordActionType.VIEW)
            } catch (_: ArchiveWrongPasswordException) {
                _passwordPrompt.value = PasswordPromptState(
                    item, PasswordActionType.VIEW, errorMessage = stringsFor(preferences.value.language).wrongPasswordError
                )
            } catch (e: ArchiveUnsupportedException) {
                _errorDialogMessage.value = e.message
            } catch (e: Exception) {
                _errorDialogMessage.value = "Cannot open archive: ${e.message ?: "Corrupted or unsupported file"}"
            }
        }
    }

    fun extractHere(item: FileItem) {
        _actionSheetArchive.value = null
        startExtractArchive(item, currentDirFile(), _currentVirtualPath.value, null)
    }

    fun extractToSubfolder(item: FileItem) {
        _actionSheetArchive.value = null
        val subName = archiveBaseName(item.name)
        val target = File(currentDirFile(), subName)
        startExtractArchive(item, target, "${_currentVirtualPath.value}/$subName", null)
    }

    fun openExtractDestinationPicker(item: FileItem, password: String? = null) {
        _actionSheetArchive.value = null
        _destinationPickerArchive.value = item to password
    }

    fun dismissDestinationPicker() {
        _destinationPickerArchive.value = null
    }

    fun confirmExtractDestination(destVirtualPath: String) {
        val pair = _destinationPickerArchive.value ?: return
        _destinationPickerArchive.value = null
        val (_, destDir) = vfsRepo.resolveVirtualPath(destVirtualPath)
        startExtractArchive(pair.first, destDir, destVirtualPath, pair.second)
    }

    fun startExtractArchive(
        item: FileItem,
        destDir: File,
        destVirtualRoot: String,
        password: String?,
        selectedEntries: Set<String>? = null
    ) {
        viewModelScope.launch {
            if (password == null && ArchiveEngine.isArchiveEncrypted(item.toFile())) {
                _passwordPrompt.value = PasswordPromptState(
                    archiveItem = item,
                    actionType = PasswordActionType.EXTRACT,
                    targetDir = destDir,
                    selectedEntries = selectedEntries
                )
                return@launch
            }
            launchBackgroundOperation("Extracting ${item.name}") {
                var applyAllResolution: ConflictResolution? = null
                try {
                    ArchiveEngine.extractArchive(
                        archiveFile = item.toFile(),
                        destDir = destDir,
                        destVirtualRoot = destVirtualRoot,
                        password = password,
                        selectedEntryPaths = selectedEntries,
                        onProgress = { upd -> updateProgress(upd.currentFile, upd.percent) },
                        onConflict = { info ->
                            applyAllResolution?.let { return@extractArchive it }
                            val deferred = CompletableDeferred<Pair<ConflictResolution, Boolean>>()
                            _conflictDialog.value = ConflictDialogState(info, deferred)
                            val (choice, applyAll) = deferred.await()
                            if (applyAll) applyAllResolution = choice
                            choice
                        }
                    )
                    HapticHelper.success(appContext)
                    refreshDirectory()
                    refreshVolumeStats()
                    val s = stringsFor(preferences.value.language)
                    showBanner("${s.completed}: ${item.name}", s.openFolder) {
                        navigateToVirtualPath(destVirtualRoot)
                    }
                } catch (_: ArchivePasswordRequiredException) {
                    _passwordPrompt.value = PasswordPromptState(item, PasswordActionType.EXTRACT, destDir, selectedEntries)
                } catch (_: ArchiveWrongPasswordException) {
                    _passwordPrompt.value = PasswordPromptState(
                        item, PasswordActionType.EXTRACT, destDir, selectedEntries,
                        errorMessage = stringsFor(preferences.value.language).wrongPasswordError
                    )
                } catch (e: ArchiveUnsupportedException) {
                    _errorDialogMessage.value = e.message
                } catch (_: CancellationException) {
                    showBanner("Extraction cancelled")
                } catch (e: Exception) {
                    _errorDialogMessage.value = "Extraction failed: ${e.message ?: "Archive may be corrupt."}"
                }
            }
        }
    }

    fun requestTestIntegrity(item: FileItem, password: String? = null) {
        _actionSheetArchive.value = null
        viewModelScope.launch {
            if (password == null && ArchiveEngine.isArchiveEncrypted(item.toFile())) {
                _passwordPrompt.value = PasswordPromptState(item, PasswordActionType.TEST)
                return@launch
            }
            launchBackgroundOperation("Testing ${item.name}") {
                try {
                    val report = ArchiveEngine.testIntegrity(item.toFile(), password) { upd ->
                        updateProgress(upd.currentFile, upd.percent)
                    }
                    HapticHelper.success(appContext)
                    _integrityReport.value = report
                } catch (_: ArchivePasswordRequiredException) {
                    _passwordPrompt.value = PasswordPromptState(item, PasswordActionType.TEST)
                } catch (_: ArchiveWrongPasswordException) {
                    _passwordPrompt.value = PasswordPromptState(
                        item, PasswordActionType.TEST,
                        errorMessage = stringsFor(preferences.value.language).wrongPasswordError
                    )
                } catch (e: Exception) {
                    _errorDialogMessage.value = "Integrity check failed: ${e.message}"
                }
            }
        }
    }

    fun dismissIntegrityReport() {
        _integrityReport.value = null
    }

    fun submitPasswordPrompt(password: String) {
        val state = _passwordPrompt.value ?: return
        _passwordPrompt.value = null
        when (state.actionType) {
            PasswordActionType.VIEW -> requestViewArchive(state.archiveItem, password)
            PasswordActionType.EXTRACT -> startExtractArchive(
                state.archiveItem,
                state.targetDir ?: currentDirFile(),
                _currentVirtualPath.value,
                password,
                state.selectedEntries
            )
            PasswordActionType.TEST -> requestTestIntegrity(state.archiveItem, password)
        }
    }

    fun dismissPasswordPrompt() {
        _passwordPrompt.value = null
    }

    // Create Archive
    fun openCreateArchiveForSelection() {
        val selected = getSelectedItems()
        if (selected.isNotEmpty()) {
            _createArchiveSources.value = selected
        }
    }

    fun openCreateEmptyArchive() {
        _createArchiveSources.value = emptyList()
    }

    fun dismissCreateArchive() {
        _createArchiveSources.value = null
    }

    fun createArchive(
        archiveName: String,
        format: ArchiveFormat,
        level: CompressionLevel,
        password: String?,
        splitSizeBytes: Long,
        deleteSourceFiles: Boolean,
        separateArchives: Boolean
    ) {
        val sources = _createArchiveSources.value ?: emptyList()
        _createArchiveSources.value = null
        _selectedPaths.value = emptySet()

        val destDir = currentDirFile()
        val cleanName = ensureArchiveExtension(archiveName.trim().ifEmpty { "archive" }, format)

        launchBackgroundOperation("Compressing $cleanName") {
            try {
                if (separateArchives && sources.size > 1) {
                    sources.forEachIndexed { idx, src ->
                        val base = src.name.substringBeforeLast('.').ifEmpty { src.name }
                        val singleName = ensureArchiveExtension(base, format)
                        val outFile = File(destDir, singleName)
                        ArchiveEngine.createArchive(
                            sources = listOf(src.toFile()),
                            destArchive = outFile,
                            format = format,
                            level = level,
                            password = password?.takeIf { it.isNotEmpty() },
                            splitSizeBytes = splitSizeBytes
                        ) { upd ->
                            val overall = ((idx * 100) + upd.percent) / sources.size
                            updateProgress(upd.currentFile, overall)
                        }
                    }
                } else {
                    val outFile = File(destDir, cleanName)
                    ArchiveEngine.createArchive(
                        sources = sources.map { it.toFile() },
                        destArchive = outFile,
                        format = format,
                        level = level,
                        password = password?.takeIf { it.isNotEmpty() },
                        splitSizeBytes = splitSizeBytes
                    ) { upd -> updateProgress(upd.currentFile, upd.percent) }
                }
                if (deleteSourceFiles && sources.isNotEmpty()) {
                    sources.forEach { it.toFile().deleteRecursively() }
                }
                HapticHelper.success(appContext)
                refreshDirectory()
                refreshVolumeStats()
                val s = stringsFor(preferences.value.language)
                showBanner("${s.completed}: $cleanName", s.openFolder) {
                    navigateToVirtualPath(_currentVirtualPath.value)
                }
            } catch (_: CancellationException) {
                showBanner("Compression cancelled")
            } catch (e: Exception) {
                _errorDialogMessage.value = "Compression failed: ${e.message ?: "Insufficient space or invalid file"}"
            }
        }
    }

    private fun ensureArchiveExtension(name: String, format: ArchiveFormat): String {
        val lower = name.lowercase()
        return when (format) {
            ArchiveFormat.ZIP -> if (lower.endsWith(".zip")) name else "$name.zip"
            ArchiveFormat.SEVEN_Z -> if (lower.endsWith(".7z")) name else "$name.7z"
            ArchiveFormat.TAR -> if (lower.endsWith(".tar")) name else "$name.tar"
            ArchiveFormat.GZ -> if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".gz")) name else "$name.tar.gz"
            else -> name
        }
    }

    private fun archiveBaseName(name: String): String {
        return when {
            name.lowercase().endsWith(".tar.gz") -> name.dropLast(7)
            name.contains('.') -> name.substringBeforeLast('.')
            else -> "${name}_extracted"
        }.ifEmpty { "extracted" }
    }

    // Archive Viewer actions (navigate, preview, partial extract, edit ZIP)
    fun openArchiveEntry(entry: ArchiveEntryItem) {
        val av = _archiveViewerState.value ?: return
        if (entry.isDirectory) {
            val next = entry.fullPath.trimEnd('/') + "/"
            _archiveViewerState.value = av.copy(currentSubPath = next, selectedFullPaths = emptySet())
            return
        }
        viewModelScope.launch {
            try {
                val bytes = ArchiveEngine.readEntryBytes(av.archiveItem.toFile(), entry.fullPath, av.password)
                when {
                    FormatUtils.isImagePreviewable(entry.name) -> {
                        _previewDialog.value = PreviewDialogState(entry.name, isImage = true, imageBytes = bytes)
                    }
                    FormatUtils.isTextPreviewable(entry.name) || bytes.all { it == 9.toByte() || it == 10.toByte() || it == 13.toByte() || (it >= 32 && it <= 126) } -> {
                        _previewDialog.value = PreviewDialogState(entry.name, isImage = false, textContent = String(bytes, Charsets.UTF_8))
                    }
                    else -> {
                        _errorDialogMessage.value = "Binary file (${FormatUtils.formatBytes(entry.sizeBytes)}). Extract it to open externally."
                    }
                }
            } catch (_: ArchiveWrongPasswordException) {
                _errorDialogMessage.value = stringsFor(preferences.value.language).wrongPasswordError
            } catch (e: Exception) {
                _errorDialogMessage.value = "Unable to preview entry: ${e.message}"
            }
        }
    }

    fun navigateArchiveBreadcrumb(subPath: String) {
        val av = _archiveViewerState.value ?: return
        _archiveViewerState.value = av.copy(currentSubPath = subPath, selectedFullPaths = emptySet())
    }

    fun toggleArchiveEntrySelection(fullPath: String) {
        val av = _archiveViewerState.value ?: return
        val next = av.selectedFullPaths.toMutableSet()
        if (next.contains(fullPath)) next.remove(fullPath) else next.add(fullPath)
        _archiveViewerState.value = av.copy(selectedFullPaths = next)
    }

    fun extractSelectedArchiveEntries() {
        val av = _archiveViewerState.value ?: return
        if (av.selectedFullPaths.isEmpty()) return
        val sub = archiveBaseName(av.archiveItem.name)
        val dest = File(currentDirFile(), sub)
        startExtractArchive(
            item = av.archiveItem,
            destDir = dest,
            destVirtualRoot = "${_currentVirtualPath.value}/$sub",
            password = av.password,
            selectedEntries = av.selectedFullPaths
        )
        _archiveViewerState.value = av.copy(selectedFullPaths = emptySet())
    }

    fun removeSelectedFromZip() {
        val av = _archiveViewerState.value ?: return
        if (av.archiveItem.archiveFormat != ArchiveFormat.ZIP || av.selectedFullPaths.isEmpty()) return
        viewModelScope.launch {
            try {
                ArchiveEngine.removeEntriesFromZip(av.archiveItem.toFile(), av.selectedFullPaths.toList(), av.password)
                HapticHelper.success(appContext)
                showBanner("Removed ${av.selectedFullPaths.size} item(s) from ${av.archiveItem.name}")
                requestViewArchive(av.archiveItem, av.password)
                refreshDirectory()
            } catch (e: Exception) {
                _errorDialogMessage.value = "Failed to edit ZIP: ${e.message}"
            }
        }
    }

    fun openAddFilesToArchive(item: FileItem, password: String? = null) {
        _actionSheetArchive.value = null
        _addFilesTargetArchive.value = item to password
    }

    fun dismissAddFilesToArchive() {
        _addFilesTargetArchive.value = null
    }

    fun addVirtualFilesToZip(files: List<FileItem>) {
        val target = _addFilesTargetArchive.value ?: return
        _addFilesTargetArchive.value = null
        if (files.isEmpty()) return
        val subPath = _archiveViewerState.value?.currentSubPath ?: ""
        viewModelScope.launch {
            try {
                ArchiveEngine.addFilesToZip(
                    archiveFile = target.first.toFile(),
                    files = files.map { it.toFile() },
                    subFolderInZip = subPath,
                    password = target.second
                )
                HapticHelper.success(appContext)
                showBanner("Added ${files.size} file(s) to ${target.first.name}")
                if (_activeScreen.value is AppScreen.ArchiveViewer) {
                    requestViewArchive(target.first, target.second)
                }
                refreshDirectory()
                refreshVolumeStats()
            } catch (e: Exception) {
                _errorDialogMessage.value = "Could not add files to ZIP: ${e.message}"
            }
        }
    }

    // File Operations (Folder, Rename, Copy/Move, Delete+Undo, Import, Info, Preview, Share)
    fun openNewFolderDialog() { _showNewFolderDialog.value = true }
    fun dismissNewFolderDialog() { _showNewFolderDialog.value = false }
    fun createNewFolder(name: String) {
        _showNewFolderDialog.value = false
        viewModelScope.launch {
            runCatching {
                vfsRepo.createFolder(currentDirFile(), name)
            }.onSuccess {
                refreshDirectory()
                showBanner("Created folder '$name'")
            }.onFailure {
                _errorDialogMessage.value = it.message
            }
        }
    }

    fun openRenameDialog(item: FileItem) { _renameTarget.value = item }
    fun dismissRenameDialog() { _renameTarget.value = null }
    fun confirmRename(newName: String) {
        val target = _renameTarget.value ?: return
        _renameTarget.value = null
        _selectedPaths.value = emptySet()
        viewModelScope.launch {
            runCatching {
                vfsRepo.renameItem(target, newName)
            }.onSuccess {
                refreshDirectory()
                showBanner("Renamed to $newName")
            }.onFailure {
                _errorDialogMessage.value = it.message
            }
        }
    }

    fun copySelectionToClipboard() {
        val sel = getSelectedItems()
        if (sel.isNotEmpty()) {
            _clipboard.value = ClipboardState(sel, isMove = false)
            _selectedPaths.value = emptySet()
            showBanner("Copied ${sel.size} item(s). Navigate and tap Paste.")
        }
    }

    fun moveSelectionToClipboard() {
        val sel = getSelectedItems()
        if (sel.isNotEmpty()) {
            _clipboard.value = ClipboardState(sel, isMove = true)
            _selectedPaths.value = emptySet()
            showBanner("Moving ${sel.size} item(s). Navigate and tap Paste.")
        }
    }

    fun cancelClipboard() {
        _clipboard.value = null
    }

    fun pasteClipboardHere() {
        val clip = _clipboard.value ?: return
        _clipboard.value = null
        val destDir = currentDirFile()
        val destVirtual = _currentVirtualPath.value
        launchBackgroundOperation(if (clip.isMove) "Moving items" else "Copying items") {
            var applyAllResolution: ConflictResolution? = null
            try {
                updateProgress(clip.items.firstOrNull()?.name ?: "", 35)
                vfsRepo.copyOrMoveItems(clip.items, destDir, destVirtual, clip.isMove) { info ->
                    applyAllResolution?.let { return@copyOrMoveItems it }
                    val deferred = CompletableDeferred<Pair<ConflictResolution, Boolean>>()
                    _conflictDialog.value = ConflictDialogState(info, deferred)
                    val (choice, applyAll) = deferred.await()
                    if (applyAll) applyAllResolution = choice
                    choice
                }
                updateProgress("", 100)
                HapticHelper.success(appContext)
                refreshDirectory()
                refreshVolumeStats()
                showBanner(if (clip.isMove) "Moved ${clip.items.size} item(s)" else "Copied ${clip.items.size} item(s)")
            } catch (e: Exception) {
                _errorDialogMessage.value = "Paste failed: ${e.message}"
            }
        }
    }

    fun requestDeleteSelection() {
        if (_selectedPaths.value.isNotEmpty()) _showDeleteConfirm.value = true
    }

    fun dismissDeleteConfirm() { _showDeleteConfirm.value = false }

    fun confirmDeleteSelection() {
        _showDeleteConfirm.value = false
        val items = getSelectedItems()
        _selectedPaths.value = emptySet()
        viewModelScope.launch {
            lastDeletedBackups = vfsRepo.deleteWithUndoBackup(items)
            refreshDirectory()
            refreshVolumeStats()
            val s = stringsFor(preferences.value.language)
            showBanner("Deleted ${items.size} item(s)", s.undo) {
                viewModelScope.launch {
                    vfsRepo.restoreUndoBackups(lastDeletedBackups)
                    lastDeletedBackups = emptyList()
                    refreshDirectory()
                    refreshVolumeStats()
                }
            }
        }
    }

    fun importExternalUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val destDir = currentDirFile()
        launchBackgroundOperation("Importing ${uris.size} file(s)") {
            uris.forEachIndexed { idx, uri ->
                updateProgress("File ${idx + 1}/${uris.size}", ((idx + 1) * 100) / uris.size)
                vfsRepo.importUriToFolder(uri, destDir)
            }
            HapticHelper.success(appContext)
            refreshDirectory()
            refreshVolumeStats()
            showBanner("Imported ${uris.size} file(s)")
        }
    }

    fun previewFile(item: FileItem) {
        viewModelScope.launch {
            val file = item.toFile()
            when {
                FormatUtils.isImagePreviewable(item.name) -> {
                    _previewDialog.value = PreviewDialogState(item.name, isImage = true, imageFile = file)
                }
                FormatUtils.isTextPreviewable(item.name) || item.sizeBytes < 64 * 1024 -> {
                    val text = vfsRepo.readTextPreview(file)
                    _previewDialog.value = PreviewDialogState(item.name, isImage = false, textContent = text)
                }
                else -> openFileInfo(item)
            }
        }
    }

    fun dismissPreview() {
        _previewDialog.value = null
    }

    fun shareFile(item: FileItem) {
        if (item.isDirectory) return
        runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                item.toFile()
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = FormatUtils.detectMimeType(item.name, false)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, item.name).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        }.onFailure {
            _errorDialogMessage.value = "Unable to share file: ${it.message}"
        }
    }

    // File Info + On-Demand Hashes
    fun openFileInfo(item: FileItem) {
        _actionSheetArchive.value = null
        _fileInfoDialog.value = FileInfoDialogState(item = item)
        if (item.isArchive) {
            viewModelScope.launch {
                runCatching { ArchiveEngine.inspectArchive(item.toFile()) }
                    .onSuccess { (meta, _) ->
                        _fileInfoDialog.value = _fileInfoDialog.value?.copy(archiveMetadata = meta)
                    }
                    .onFailure { err ->
                        val msg = if (err is ArchivePasswordRequiredException) "Encrypted (unlock to inspect entries)" else err.message
                        _fileInfoDialog.value = _fileInfoDialog.value?.copy(archiveError = msg)
                    }
            }
        }
    }

    fun computeInfoChecksums() {
        val current = _fileInfoDialog.value ?: return
        if (current.item.isDirectory || current.isComputingHash) return
        _fileInfoDialog.value = current.copy(isComputingHash = true)
        viewModelScope.launch {
            val (md5, sha256) = withContext(Dispatchers.IO) {
                FormatUtils.computeHashes(current.item.toFile())
            }
            _fileInfoDialog.value = _fileInfoDialog.value?.copy(
                md5 = md5,
                sha256 = sha256,
                isComputingHash = false
            )
        }
    }

    fun dismissFileInfo() {
        _fileInfoDialog.value = null
    }

    // Progress & Conflict Helpers
    private fun launchBackgroundOperation(title: String, block: suspend () -> Unit) {
        activeOperationJob?.cancel()
        _progressState.value = ProgressUiState(title = title, currentFile = "", percent = 0)
        activeOperationJob = viewModelScope.launch {
            try {
                block()
            } finally {
                _progressState.value = null
                _conflictDialog.value = null
            }
        }
    }

    private fun updateProgress(currentFile: String, percent: Int) {
        _progressState.value = _progressState.value?.copy(
            currentFile = currentFile,
            percent = percent.coerceIn(0, 100)
        )
    }

    fun hideProgressDialog() {
        _progressState.value = _progressState.value?.copy(isHidden = true)
    }

    fun showProgressDialog() {
        _progressState.value = _progressState.value?.copy(isHidden = false)
    }

    fun toggleKeepScreenOn() {
        val cur = _progressState.value ?: return
        _progressState.value = cur.copy(keepScreenOn = !cur.keepScreenOn)
    }

    fun cancelActiveOperation() {
        activeOperationJob?.cancel()
        _progressState.value = null
        _conflictDialog.value?.deferred?.complete(ConflictResolution.CANCEL to false)
        _conflictDialog.value = null
    }

    fun resolveConflict(resolution: ConflictResolution, applyToAll: Boolean) {
        val state = _conflictDialog.value ?: return
        _conflictDialog.value = null
        state.deferred.complete(resolution to applyToAll)
    }

    // Bookmarks, Settings, Sort, Onboarding
    fun toggleBookmarkCurrentFolder() {
        val vPath = _currentVirtualPath.value
        val existing = bookmarks.value.any { it.virtualPath == vPath }
        viewModelScope.launch {
            if (existing) {
                database.bookmarkDao().deleteByPath(vPath)
                showBanner("Bookmark removed")
            } else {
                val title = vPath.substringAfterLast('/').ifEmpty { _currentVolume.value.name }
                database.bookmarkDao().upsert(BookmarkEntity(vPath, title, _currentVolume.value.id))
                showBanner("Bookmarked '$title'")
            }
        }
    }

    fun listAllFoldersForVolume(volume: VolumeType): List<Pair<String, File>> = vfsRepo.listAllSubfolders(volume)

    fun openSettings() { _activeScreen.value = AppScreen.Settings }
    fun closeSettings() { _activeScreen.value = AppScreen.Browser }

    fun toggleGridView() { viewModelScope.launch { prefsRepo.setGridView(!preferences.value.isGridView) } }
    fun toggleShowHidden() { viewModelScope.launch { prefsRepo.setShowHidden(!preferences.value.showHidden) } }
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { prefsRepo.setThemeMode(mode) } }
    fun setDefaultExtractMode(mode: DefaultExtractMode) { viewModelScope.launch { prefsRepo.setDefaultExtractMode(mode) } }
    fun setDefaultFormat(fmt: ArchiveFormat) { viewModelScope.launch { prefsRepo.setDefaultFormat(fmt) } }
    fun setDefaultLevel(lvl: CompressionLevel) { viewModelScope.launch { prefsRepo.setDefaultLevel(lvl) } }
    fun setFoldersFirst(first: Boolean) { viewModelScope.launch { prefsRepo.setFoldersFirst(first) } }
    fun setSort(field: SortField, order: SortOrder) { viewModelScope.launch { prefsRepo.setSort(field, order) } }
    fun setThumbnailsEnabled(enabled: Boolean) { viewModelScope.launch { prefsRepo.setThumbnailsEnabled(enabled) } }
    fun setLanguage(lang: AppLanguage) { viewModelScope.launch { prefsRepo.setLanguage(lang) } }
    fun completeOnboarding() { viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) } }

    fun clearTempData() {
        viewModelScope.launch {
            val freed = vfsRepo.clearTempCache()
            showBanner("Cleared ${FormatUtils.formatBytes(freed)} of cache")
        }
    }

    fun restoreSampleWorkspace() {
        viewModelScope.launch {
            _isLoading.value = true
            vfsRepo.ensureSeeded(forceReset = true)
            _currentVolume.value = VolumeType.DEVICE
            _currentVirtualPath.value = VolumeType.DEVICE.virtualRoot
            refreshDirectory(showSkeleton = true)
            refreshVolumeStats()
            showBanner("Sample folders restored")
        }
    }

    fun openSortDialog() { _showSortDialog.value = true }
    fun dismissSortDialog() { _showSortDialog.value = false }
    fun openAboutDialog() { _showAboutDialog.value = true }
    fun dismissAboutDialog() { _showAboutDialog.value = false }
    fun dismissErrorDialog() { _errorDialogMessage.value = null }
    fun dismissSnackbar() { _snackbar.value = null }

    fun showBanner(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _snackbar.value = SnackbarBanner(message = message, actionLabel = actionLabel, onAction = onAction)
    }
}
