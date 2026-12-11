package com.example.data

import java.io.File

enum class VolumeType(val id: String, val virtualRoot: String, val totalCapacityBytes: Long) {
    DEVICE("device", "/storage/emulated/0", 64L * 1024 * 1024 * 1024),
    SDCARD("sdcard", "/storage/1A0A-2514", 32L * 1024 * 1024 * 1024)
}

enum class ArchiveFormat(
    val extension: String,
    val label: String,
    val mimeType: String,
    val supportsCreate: Boolean,
    val supportsEdit: Boolean,
    val supportsPasswordCreate: Boolean,
    val supportsSplit: Boolean
) {
    ZIP("zip", "ZIP", "application/zip", true, true, true, true),
    SEVEN_Z("7z", "7z", "application/x-7z-compressed", true, false, false, false),
    TAR("tar", "TAR", "application/x-tar", true, false, false, false),
    GZ("tar.gz", "GZ (tar.gz)", "application/gzip", true, false, false, false),
    RAR("rar", "RAR", "application/vnd.rar", false, false, false, false),
    UNKNOWN("", "Unknown", "application/octet-stream", false, false, false, false);

    companion object {
        fun fromFileName(name: String): ArchiveFormat {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> GZ
                lower.endsWith(".gz") -> GZ
                lower.endsWith(".zip") || lower.endsWith(".zipx") -> ZIP
                lower.endsWith(".7z") -> SEVEN_Z
                lower.endsWith(".tar") -> TAR
                lower.endsWith(".rar") -> RAR
                else -> UNKNOWN
            }
        }
    }
}

enum class CompressionLevel(val label: String) {
    STORE("Store"),
    FAST("Fast"),
    NORMAL("Normal"),
    MAXIMUM("Maximum")
}

enum class SortField {
    NAME, SIZE, DATE, TYPE
}

enum class SortOrder {
    ASC, DESC
}

enum class ThemeMode {
    DARK, LIGHT, SYSTEM
}

enum class DefaultExtractMode {
    ASK, HERE, SUBFOLDER
}

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी (Hindi)")
}

enum class FileCategory {
    FOLDER, ARCHIVE, IMAGE, AUDIO, VIDEO, DOCUMENT, CODE, OTHER
}

data class FileItem(
    val name: String,
    val absolutePath: String,
    val virtualPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val archiveFormat: ArchiveFormat = if (isDirectory) ArchiveFormat.UNKNOWN else ArchiveFormat.fromFileName(name),
    val category: FileCategory = FileCategory.OTHER,
    val isHidden: Boolean = name.startsWith("."),
    val isEncryptedArchive: Boolean = false,
    val childCount: Int = 0
) {
    val isArchive: Boolean get() = !isDirectory && archiveFormat != ArchiveFormat.UNKNOWN
    fun toFile(): File = File(absolutePath)
}

data class VolumeStats(
    val volume: VolumeType,
    val usedBytes: Long,
    val freeBytes: Long,
    val totalBytes: Long
)

data class ArchiveEntryItem(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val compressedSizeBytes: Long,
    val lastModified: Long,
    val isEncrypted: Boolean = false,
    val crc: Long = 0L
)

data class ArchiveMetadata(
    val format: ArchiveFormat,
    val compressionMethod: String,
    val isSolid: Boolean,
    val isEncrypted: Boolean,
    val fileCount: Int,
    val folderCount: Int,
    val totalUncompressedSize: Long,
    val archiveSize: Long
) {
    val compressionRatioPercent: Int
        get() = if (totalUncompressedSize > 0L) {
            ((archiveSize.toDouble() / totalUncompressedSize.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 100
}

data class IntegrityReport(
    val archiveName: String,
    val passed: Boolean,
    val checkedEntries: Int,
    val errors: List<String>
)

data class ConflictInfo(
    val targetVirtualPath: String,
    val fileName: String,
    val sourceSize: Long,
    val sourceModified: Long,
    val existingSize: Long,
    val existingModified: Long
)

enum class ConflictResolution {
    REPLACE, SKIP, CANCEL
}

data class ClipboardState(
    val items: List<FileItem>,
    val isMove: Boolean
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultExtractMode: DefaultExtractMode = DefaultExtractMode.ASK,
    val defaultFormat: ArchiveFormat = ArchiveFormat.ZIP,
    val defaultCompressionLevel: CompressionLevel = CompressionLevel.NORMAL,
    val showHidden: Boolean = false,
    val foldersFirst: Boolean = true,
    val sortField: SortField = SortField.NAME,
    val sortOrder: SortOrder = SortOrder.ASC,
    val thumbnailsEnabled: Boolean = true,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val onboardingCompleted: Boolean = false,
    val isGridView: Boolean = false
)
