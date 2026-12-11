package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.provider.OpenableColumns
import com.example.utils.FormatUtils
import com.example.workers.ArchiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DeletedBackup(
    val originalFile: File,
    val backupFile: File
)

class VfsRepository(
    private val context: Context,
    private val database: PackRightDatabase
) {
    private val vfsRoot = File(context.filesDir, "vfs")
    private val deviceRoot = File(vfsRoot, "device")
    private val sdCardRoot = File(vfsRoot, "sdcard")
    private val seedMarker = File(vfsRoot, ".seeded_v1")

    fun rootForVolume(volume: VolumeType): File = when (volume) {
        VolumeType.DEVICE -> deviceRoot
        VolumeType.SDCARD -> sdCardRoot
    }

    fun toVirtualPath(volume: VolumeType, file: File): String {
        val root = rootForVolume(volume).canonicalPath
        val path = file.canonicalPath
        val rel = path.removePrefix(root).replace('\\', '/')
        return if (rel.isEmpty() || rel == "/") volume.virtualRoot else "${volume.virtualRoot}$rel"
    }

    fun resolveVirtualPath(virtualPath: String): Pair<VolumeType, File> {
        val clean = virtualPath.trimEnd('/')
        return if (clean.startsWith(VolumeType.SDCARD.virtualRoot)) {
            val rel = clean.removePrefix(VolumeType.SDCARD.virtualRoot).trimStart('/')
            VolumeType.SDCARD to if (rel.isEmpty()) sdCardRoot else File(sdCardRoot, rel)
        } else {
            val rel = clean.removePrefix(VolumeType.DEVICE.virtualRoot).trimStart('/')
            VolumeType.DEVICE to if (rel.isEmpty()) deviceRoot else File(deviceRoot, rel)
        }
    }

    suspend fun ensureSeeded(forceReset: Boolean = false) = withContext(Dispatchers.IO) {
        if (!forceReset && seedMarker.exists()) return@withContext
        if (forceReset) {
            vfsRoot.deleteRecursively()
        }
        deviceRoot.mkdirs()
        sdCardRoot.mkdirs()

        // Main device folders
        val docs = File(deviceRoot, "Documents").apply { mkdirs() }
        val downloads = File(deviceRoot, "Downloads").apply { mkdirs() }
        val pictures = File(deviceRoot, "Pictures").apply { mkdirs() }
        val music = File(deviceRoot, "Music").apply { mkdirs() }
        val movies = File(deviceRoot, "Movies").apply { mkdirs() }
        File(deviceRoot, ".packright_cache").apply { mkdirs() }
            .let { File(it, "session.tmp").writeText("temp_index=ok\n") }

        // Seed Documents
        val readme = File(docs, "README.txt").apply {
            writeText(
                """
                Welcome to PackRight!
                =====================
                PackRight is a local-first archive manager for Android.
                
                Try these built-in samples:
                - Tap Downloads/starter_pack.zip to browse inside without extracting.
                - Tap Downloads/project_assets.7z to inspect a real 7z archive.
                - Tap Downloads/logs_backup.tar.gz to test TAR+GZIP extraction.
                - Tap Downloads/secret_vault.zip and unlock with password: packright
                
                Tip: Long-press any file or tap its leading icon to multi-select, compress, copy, move, or inspect MD5/SHA-256 hashes.
                """.trimIndent()
            )
        }
        val notes = File(docs, "Project_Notes.md").apply {
            writeText(
                """
                # PackRight Architecture Notes
                - Formats supported for creation: ZIP (AES-256 + Split), 7z, TAR, GZ
                - Formats supported for browsing & extraction: ZIP, 7z, TAR, GZ, RAR4
                - Checksums: MD5 & SHA-256 computed on demand
                """.trimIndent()
            )
        }
        val budget = File(docs, "Budget_2026.csv").apply {
            writeText(
                """
                Category,Planned,Actual,Status
                Cloud Backup,0,0,Local-only
                Storage Expansion,120,95,Completed
                Media Archival,80,64,Active
                """.trimIndent()
            )
        }

        // Seed sample PNG artwork in Pictures so thumbnails and image preview work immediately
        val img1 = File(pictures, "mint_prism.png").also {
            createSamplePng(it, 0xFF0F1419.toInt(), 0xFF2DD4A7.toInt(), 0xFFF5A524.toInt())
        }
        val img2 = File(pictures, "amber_horizon.png").also {
            createSamplePng(it, 0xFF1A212B.toInt(), 0xFFF5A524.toInt(), 0xFF38BDF8.toInt())
        }
        File(pictures, "slate_grid.png").also {
            createSamplePng(it, 0xFF121A24.toInt(), 0xFF38BDF8.toInt(), 0xFF2DD4A7.toInt())
        }

        File(music, "Synth_Session_Cue.txt").writeText("BPM: 118\nKey: D Minor\nFormat: Lossless Master Notes\n")
        File(movies, "Clip_Storyboard.txt").writeText("Scene 01: Wide establishing shot\nScene 02: Archive reveal transition\n")

        // Create real sample archives in Downloads
        val starterZip = File(downloads, "starter_pack.zip")
        runCatching {
            ArchiveEngine.createArchive(
                sources = listOf(readme, notes, budget, img1),
                destArchive = starterZip,
                format = ArchiveFormat.ZIP,
                level = CompressionLevel.NORMAL,
                password = null,
                splitSizeBytes = 0L,
                onProgress = {}
            )
        }

        val assets7z = File(downloads, "project_assets.7z")
        runCatching {
            ArchiveEngine.createArchive(
                sources = listOf(notes, img2),
                destArchive = assets7z,
                format = ArchiveFormat.SEVEN_Z,
                level = CompressionLevel.NORMAL,
                password = null,
                splitSizeBytes = 0L,
                onProgress = {}
            )
        }

        val logsGz = File(downloads, "logs_backup.tar.gz")
        runCatching {
            ArchiveEngine.createArchive(
                sources = listOf(readme, budget),
                destArchive = logsGz,
                format = ArchiveFormat.GZ,
                level = CompressionLevel.NORMAL,
                password = null,
                splitSizeBytes = 0L,
                onProgress = {}
            )
        }

        val vaultZip = File(downloads, "secret_vault.zip")
        runCatching {
            ArchiveEngine.createArchive(
                sources = listOf(notes, budget),
                destArchive = vaultZip,
                format = ArchiveFormat.ZIP,
                level = CompressionLevel.MAXIMUM,
                password = "packright",
                splitSizeBytes = 0L,
                onProgress = {}
            )
        }

        // SD Card volume seed
        val sdBackups = File(sdCardRoot, "Backups").apply { mkdirs() }
        File(sdCardRoot, "Media").apply { mkdirs() }.let { media ->
            createSamplePng(File(media, "sdcard_cover.png"), 0xFF1A1423.toInt(), 0xFFA78BFA.toInt(), 0xFF2DD4A7.toInt())
        }
        val sdNote = File(sdBackups, "restore_manifest.txt").apply {
            writeText("SD Card backup snapshot\nVolume: 1A0A-2514\nVerified: OK\n")
        }
        runCatching {
            ArchiveEngine.createArchive(
                sources = listOf(sdNote),
                destArchive = File(sdBackups, "weekly_backup.zip"),
                format = ArchiveFormat.ZIP,
                level = CompressionLevel.NORMAL,
                password = null,
                splitSizeBytes = 0L,
                onProgress = {}
            )
        }

        // Seed default bookmarks if empty
        if (database.bookmarkDao().count() == 0 || forceReset) {
            database.bookmarkDao().upsert(BookmarkEntity("${VolumeType.DEVICE.virtualRoot}/Downloads", "Downloads", VolumeType.DEVICE.id))
            database.bookmarkDao().upsert(BookmarkEntity("${VolumeType.DEVICE.virtualRoot}/Documents", "Documents", VolumeType.DEVICE.id))
            database.bookmarkDao().upsert(BookmarkEntity("${VolumeType.DEVICE.virtualRoot}/Pictures", "Pictures", VolumeType.DEVICE.id))
            database.bookmarkDao().upsert(BookmarkEntity(VolumeType.SDCARD.virtualRoot, "SD card", VolumeType.SDCARD.id))
        }

        seedMarker.writeText("1")
    }

    private fun createSamplePng(dest: File, bg: Int, primary: Int, accent: Int) {
        val bmp = Bitmap.createBitmap(360, 270, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint().apply {
            shader = LinearGradient(0f, 0f, 360f, 270f, bg, Color.BLACK, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 360f, 270f, bgPaint)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary; alpha = 210 }
        canvas.drawCircle(135f, 130f, 70f, circlePaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; alpha = 225 }
        canvas.drawRoundRect(175f, 95f, 295f, 205f, 24f, 24f, accentPaint)

        FileOutputStream(dest).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bmp.recycle()
    }

    suspend fun listDirectory(
        volume: VolumeType,
        dir: File,
        showHidden: Boolean,
        foldersFirst: Boolean,
        sortField: SortField,
        sortOrder: SortOrder
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val children = dir.listFiles()?.toList().orEmpty()
        val filtered = children.filter { showHidden || !it.name.startsWith(".") }
        val mapped = filtered.map { f ->
            val fmt = if (f.isDirectory) ArchiveFormat.UNKNOWN else ArchiveFormat.fromFileName(f.name)
            val encrypted = if (fmt != ArchiveFormat.UNKNOWN) {
                runCatching {
                    if (fmt == ArchiveFormat.ZIP) net.lingala.zip4j.ZipFile(f).isEncrypted else false
                }.getOrDefault(false)
            } else false
            FileItem(
                name = f.name,
                absolutePath = f.absolutePath,
                virtualPath = toVirtualPath(volume, f),
                isDirectory = f.isDirectory,
                sizeBytes = if (f.isDirectory) 0L else f.length(),
                lastModified = f.lastModified(),
                archiveFormat = fmt,
                category = FormatUtils.detectCategory(f.name, f.isDirectory),
                isHidden = f.name.startsWith("."),
                isEncryptedArchive = encrypted,
                childCount = if (f.isDirectory) (f.listFiles()?.count { showHidden || !it.name.startsWith(".") } ?: 0) else 0
            )
        }
        sortItems(mapped, foldersFirst, sortField, sortOrder)
    }

    suspend fun searchFiles(
        volume: VolumeType,
        dir: File,
        query: String,
        recursive: Boolean,
        showHidden: Boolean,
        foldersFirst: Boolean,
        sortField: SortField,
        sortOrder: SortOrder
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@withContext listDirectory(volume, dir, showHidden, foldersFirst, sortField, sortOrder)
        val matches = mutableListOf<FileItem>()
        fun scan(current: File) {
            val files = current.listFiles() ?: return
            for (f in files) {
                if (!showHidden && f.name.startsWith(".")) continue
                if (f.name.lowercase().contains(q)) {
                    val fmt = if (f.isDirectory) ArchiveFormat.UNKNOWN else ArchiveFormat.fromFileName(f.name)
                    matches.add(
                        FileItem(
                            name = f.name,
                            absolutePath = f.absolutePath,
                            virtualPath = toVirtualPath(volume, f),
                            isDirectory = f.isDirectory,
                            sizeBytes = if (f.isDirectory) 0L else f.length(),
                            lastModified = f.lastModified(),
                            archiveFormat = fmt,
                            category = FormatUtils.detectCategory(f.name, f.isDirectory),
                            isHidden = f.name.startsWith("."),
                            childCount = if (f.isDirectory) (f.listFiles()?.size ?: 0) else 0
                        )
                    )
                }
                if (recursive && f.isDirectory) scan(f)
            }
        }
        scan(dir)
        sortItems(matches, foldersFirst, sortField, sortOrder)
    }

    private fun sortItems(
        items: List<FileItem>,
        foldersFirst: Boolean,
        sortField: SortField,
        sortOrder: SortOrder
    ): List<FileItem> {
        val baseComparator = Comparator<FileItem> { a, b ->
            val cmp = when (sortField) {
                SortField.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
                SortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
                SortField.DATE -> a.lastModified.compareTo(b.lastModified)
                SortField.TYPE -> a.name.substringAfterLast('.', "").lowercase()
                    .compareTo(b.name.substringAfterLast('.', "").lowercase())
            }
            if (sortOrder == SortOrder.ASC) cmp else -cmp
        }
        return if (foldersFirst) {
            items.sortedWith(compareByDescending<FileItem> { it.isDirectory }.then(baseComparator))
        } else {
            items.sortedWith(baseComparator)
        }
    }

    suspend fun getVolumeStats(volume: VolumeType): VolumeStats = withContext(Dispatchers.IO) {
        val root = rootForVolume(volume)
        val used = computeDirectorySize(root)
        val total = volume.totalCapacityBytes
        val free = (total - used).coerceAtLeast(0L)
        VolumeStats(volume, used, free, total)
    }

    private fun computeDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (!dir.isDirectory) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += if (child.isDirectory) computeDirectorySize(child) else child.length()
        }
        return total
    }

    suspend fun createFolder(parentDir: File, name: String): File = withContext(Dispatchers.IO) {
        val clean = name.trim().replace('/', '_')
        require(clean.isNotEmpty()) { "Folder name cannot be empty" }
        val target = File(parentDir, clean)
        if (target.exists()) throw IllegalStateException("A file or folder named '$clean' already exists.")
        target.mkdirs()
        target
    }

    suspend fun renameItem(item: FileItem, newName: String): File = withContext(Dispatchers.IO) {
        val clean = newName.trim().replace('/', '_')
        require(clean.isNotEmpty()) { "Name cannot be empty" }
        val src = item.toFile()
        val dest = File(src.parentFile, clean)
        if (dest.exists()) throw IllegalStateException("'$clean' already exists.")
        if (!src.renameTo(dest)) throw IllegalStateException("Could not rename item.")
        dest
    }

    suspend fun deleteWithUndoBackup(items: List<FileItem>): List<DeletedBackup> = withContext(Dispatchers.IO) {
        val trashDir = File(context.cacheDir, "trash_${System.currentTimeMillis()}").apply { mkdirs() }
        val backups = mutableListOf<DeletedBackup>()
        items.forEachIndexed { idx, item ->
            val src = item.toFile()
            if (src.exists()) {
                val backup = File(trashDir, "${idx}_${src.name}")
                src.copyRecursively(backup, overwrite = true)
                src.deleteRecursively()
                backups.add(DeletedBackup(src, backup))
            }
        }
        backups
    }

    suspend fun restoreUndoBackups(backups: List<DeletedBackup>) = withContext(Dispatchers.IO) {
        for (b in backups) {
            b.originalFile.parentFile?.mkdirs()
            b.backupFile.copyRecursively(b.originalFile, overwrite = true)
            b.backupFile.deleteRecursively()
        }
    }

    suspend fun copyOrMoveItems(
        items: List<FileItem>,
        destDir: File,
        destVirtualRoot: String,
        isMove: Boolean,
        onConflict: suspend (ConflictInfo) -> ConflictResolution
    ) = withContext(Dispatchers.IO) {
        for (item in items) {
            val src = item.toFile()
            val target = File(destDir, src.name)
            if (src.canonicalPath == target.canonicalPath) continue
            if (target.exists()) {
                val decision = onConflict(
                    ConflictInfo(
                        targetVirtualPath = "$destVirtualRoot/${src.name}",
                        fileName = src.name,
                        sourceSize = item.sizeBytes,
                        sourceModified = item.lastModified,
                        existingSize = target.length(),
                        existingModified = target.lastModified()
                    )
                )
                when (decision) {
                    ConflictResolution.SKIP -> continue
                    ConflictResolution.CANCEL -> return@withContext
                    ConflictResolution.REPLACE -> target.deleteRecursively()
                }
            }
            src.copyRecursively(target, overwrite = true)
            if (isMove) src.deleteRecursively()
        }
    }

    suspend fun importUriToFolder(uri: Uri, destDir: File): File = withContext(Dispatchers.IO) {
        var displayName = "imported_file_${System.currentTimeMillis()}"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    cursor.getString(idx)?.let { if (it.isNotBlank()) displayName = it }
                }
            }
        }
        var target = File(destDir, displayName)
        var counter = 1
        val base = displayName.substringBeforeLast('.')
        val ext = displayName.substringAfterLast('.', "")
        while (target.exists()) {
            val nextName = if (ext.isNotEmpty() && displayName.contains('.')) "$base ($counter).$ext" else "$displayName ($counter)"
            target = File(destDir, nextName)
            counter++
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot read selected file.")
        target
    }

    suspend fun clearTempCache(): Long = withContext(Dispatchers.IO) {
        val size = computeDirectorySize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        size
    }

    suspend fun readTextPreview(file: File, maxBytes: Int = 128 * 1024): String = withContext(Dispatchers.IO) {
        val len = file.length().coerceAtMost(maxBytes.toLong()).toInt()
        val buf = ByteArray(len)
        file.inputStream().use { it.read(buf) }
        String(buf, Charsets.UTF_8)
    }

    fun listAllSubfolders(volume: VolumeType): List<Pair<String, File>> {
        val root = rootForVolume(volume)
        val result = mutableListOf<Pair<String, File>>()
        result.add(volume.virtualRoot to root)
        fun walk(dir: File) {
            dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { sub ->
                    result.add(toVirtualPath(volume, sub) to sub)
                    walk(sub)
                }
        }
        walk(root)
        return result
    }
}
