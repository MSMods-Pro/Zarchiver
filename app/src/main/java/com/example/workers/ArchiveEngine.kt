package com.example.workers

import com.example.data.ArchiveEntryItem
import com.example.data.ArchiveFormat
import com.example.data.ArchiveMetadata
import com.example.data.CompressionLevel
import com.example.data.ConflictInfo
import com.example.data.ConflictResolution
import com.example.data.IntegrityReport
import com.github.junrar.Archive as RarArchive
import com.github.junrar.exception.UnsupportedRarV5Exception
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel as Zip4jLevel
import net.lingala.zip4j.model.enums.CompressionMethod as Zip4jMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.Deflater

class ArchivePasswordRequiredException(message: String = "Password required") : Exception(message)
class ArchiveWrongPasswordException(message: String = "Incorrect password") : Exception(message)
class ArchiveUnsupportedException(message: String) : Exception(message)

data class ProgressUpdate(
    val currentFile: String,
    val percent: Int
)

object ArchiveEngine {

    private fun resolveSafeTarget(destDir: File, entryPath: String): File {
        val cleanRelative = entryPath.replace('\\', '/').trimStart('/')
        val outFile = File(destDir, cleanRelative)
        val destCanonical = destDir.canonicalPath
        val outCanonical = outFile.canonicalPath
        if (outCanonical != destCanonical && !outCanonical.startsWith(destCanonical + File.separator)) {
            throw SecurityException("Blocked unsafe path traversal entry: $entryPath")
        }
        return outFile
    }

    private fun collectFilesRecursively(sources: List<File>): List<Pair<File, String>> {
        val result = mutableListOf<Pair<File, String>>()
        fun walk(file: File, relativeBase: String) {
            val relPath = if (relativeBase.isEmpty()) file.name else "$relativeBase/${file.name}"
            if (file.isDirectory) {
                result.add(file to "$relPath/")
                file.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { child ->
                    walk(child, relPath)
                }
            } else {
                result.add(file to relPath)
            }
        }
        sources.forEach { walk(it, "") }
        return result
    }

    suspend fun isArchiveEncrypted(archiveFile: File): Boolean = withContext(Dispatchers.IO) {
        when (ArchiveFormat.fromFileName(archiveFile.name)) {
            ArchiveFormat.ZIP -> runCatching {
                val zf = ZipFile(archiveFile)
                zf.isEncrypted || zf.fileHeaders.any { it.isEncrypted }
            }.getOrDefault(false)
            ArchiveFormat.SEVEN_Z -> runCatching {
                SevenZFile.builder().setFile(archiveFile).get().use { sz ->
                    var e = sz.nextEntry
                    while (e != null) {
                        if (!e.isDirectory && e.size > 0) {
                            sz.getInputStream(e).read()
                            break
                        }
                        e = sz.nextEntry
                    }
                }
                false
            }.getOrElse { it is PasswordRequiredException || it.cause is PasswordRequiredException }
            ArchiveFormat.RAR -> runCatching {
                RarArchive(archiveFile).use { it.isEncrypted }
            }.getOrDefault(false)
            else -> false
        }
    }

    suspend fun inspectArchive(
        archiveFile: File,
        password: String? = null
    ): Pair<ArchiveMetadata, List<ArchiveEntryItem>> = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
        when (format) {
            ArchiveFormat.ZIP -> inspectZip(archiveFile, password)
            ArchiveFormat.SEVEN_Z -> inspect7z(archiveFile, password)
            ArchiveFormat.TAR -> inspectTar(archiveFile, gzipped = false)
            ArchiveFormat.GZ -> inspectGzipOrTarGz(archiveFile)
            ArchiveFormat.RAR -> inspectRar(archiveFile)
            ArchiveFormat.UNKNOWN -> throw ArchiveUnsupportedException("Unsupported archive format: ${archiveFile.name}")
        }
    }

    private fun inspectZip(file: File, password: String?): Pair<ArchiveMetadata, List<ArchiveEntryItem>> {
        val zf = if (!password.isNullOrEmpty()) ZipFile(file, password.toCharArray()) else ZipFile(file)
        if (!zf.isValidZipFile) throw IllegalStateException("Archive appears corrupted or incomplete.")
        val headers = zf.fileHeaders
        val entries = headers.map { h ->
            ArchiveEntryItem(
                name = h.fileName.trimEnd('/').substringAfterLast('/'),
                fullPath = h.fileName.replace('\\', '/'),
                isDirectory = h.isDirectory,
                sizeBytes = h.uncompressedSize,
                compressedSizeBytes = h.compressedSize,
                lastModified = h.lastModifiedTimeEpoch,
                isEncrypted = h.isEncrypted,
                crc = h.crc
            )
        }
        val anyEncrypted = headers.any { it.isEncrypted }
        val method = headers.firstOrNull { !it.isDirectory }?.compressionMethod?.name ?: "DEFLATE"
        val totalUncompressed = entries.filter { !it.isDirectory }.sumOf { it.sizeBytes }
        val meta = ArchiveMetadata(
            format = ArchiveFormat.ZIP,
            compressionMethod = if (anyEncrypted) "$method (AES-256)" else method,
            isSolid = false,
            isEncrypted = anyEncrypted,
            fileCount = entries.count { !it.isDirectory },
            folderCount = entries.count { it.isDirectory },
            totalUncompressedSize = totalUncompressed,
            archiveSize = file.length()
        )
        return meta to entries
    }

    private fun inspect7z(file: File, password: String?): Pair<ArchiveMetadata, List<ArchiveEntryItem>> {
        val builder = SevenZFile.builder().setFile(file)
        if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
        try {
            builder.get().use { sz ->
                val entries = mutableListOf<ArchiveEntryItem>()
                var methodName = "LZMA2"
                for (entry in sz.entries) {
                    val m = entry.contentMethods?.firstOrNull()?.method?.name
                    if (m != null) methodName = m
                    entries.add(
                        ArchiveEntryItem(
                            name = entry.name.trimEnd('/').substringAfterLast('/'),
                            fullPath = entry.name.replace('\\', '/'),
                            isDirectory = entry.isDirectory,
                            sizeBytes = entry.size,
                            compressedSizeBytes = entry.size,
                            lastModified = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else file.lastModified(),
                            isEncrypted = !password.isNullOrEmpty(),
                            crc = if (entry.hasCrc) entry.crcValue else 0L
                        )
                    )
                }
                val meta = ArchiveMetadata(
                    format = ArchiveFormat.SEVEN_Z,
                    compressionMethod = "7z / $methodName",
                    isSolid = true,
                    isEncrypted = !password.isNullOrEmpty(),
                    fileCount = entries.count { !it.isDirectory },
                    folderCount = entries.count { it.isDirectory },
                    totalUncompressedSize = entries.filter { !it.isDirectory }.sumOf { it.sizeBytes },
                    archiveSize = file.length()
                )
                return meta to entries
            }
        } catch (e: PasswordRequiredException) {
            throw ArchivePasswordRequiredException("Password required for 7z archive")
        } catch (e: Exception) {
            if (e.cause is PasswordRequiredException || e.message?.contains("password", true) == true) {
                if (password.isNullOrEmpty()) throw ArchivePasswordRequiredException()
                throw ArchiveWrongPasswordException()
            }
            throw e
        }
    }

    private fun inspectTar(file: File, gzipped: Boolean): Pair<ArchiveMetadata, List<ArchiveEntryItem>> {
        val entries = mutableListOf<ArchiveEntryItem>()
        val rawIn = BufferedInputStream(FileInputStream(file))
        val stream = if (gzipped) GzipCompressorInputStream(rawIn) else rawIn
        TarArchiveInputStream(stream).use { tis ->
            var entry: TarArchiveEntry? = tis.nextEntry
            while (entry != null) {
                entries.add(
                    ArchiveEntryItem(
                        name = entry.name.trimEnd('/').substringAfterLast('/'),
                        fullPath = entry.name.replace('\\', '/'),
                        isDirectory = entry.isDirectory,
                        sizeBytes = entry.size,
                        compressedSizeBytes = entry.size,
                        lastModified = entry.modTime.time
                    )
                )
                entry = tis.nextEntry
            }
        }
        val format = if (gzipped) ArchiveFormat.GZ else ArchiveFormat.TAR
        val meta = ArchiveMetadata(
            format = format,
            compressionMethod = if (gzipped) "TAR + GZIP" else "POSIX TAR",
            isSolid = gzipped,
            isEncrypted = false,
            fileCount = entries.count { !it.isDirectory },
            folderCount = entries.count { it.isDirectory },
            totalUncompressedSize = entries.filter { !it.isDirectory }.sumOf { it.sizeBytes },
            archiveSize = file.length()
        )
        return meta to entries
    }

    private fun inspectGzipOrTarGz(file: File): Pair<ArchiveMetadata, List<ArchiveEntryItem>> {
        return try {
            val res = inspectTar(file, gzipped = true)
            if (res.second.isNotEmpty()) res else inspectRawGzip(file)
        } catch (_: Exception) {
            inspectRawGzip(file)
        }
    }

    private fun inspectRawGzip(file: File): Pair<ArchiveMetadata, List<ArchiveEntryItem>> {
        val innerName = file.name.removeSuffix(".gz").ifEmpty { "${file.name}.out" }
        var total = 0L
        GzipCompressorInputStream(BufferedInputStream(FileInputStream(file))).use { gis ->
            val buf = ByteArray(8192)
            var r: Int
            while (gis.read(buf).also { r = it } != -1) {
                total += r
            }
        }
        val entry = ArchiveEntryItem(
            name = innerName,
            fullPath = innerName,
            isDirectory = false,
            sizeBytes = total,
            compressedSizeBytes = file.length(),
            lastModified = file.lastModified()
        )
        val meta = ArchiveMetadata(
            format = ArchiveFormat.GZ,
            compressionMethod = "GZIP",
            isSolid = false,
            isEncrypted = false,
            fileCount = 1,
            folderCount = 0,
            totalUncompressedSize = total,
            archiveSize = file.length()
        )
        return meta to listOf(entry)
    }

    private fun inspectRar(file: File): Pair<ArchiveMetadata, List<ArchiveEntryItem>> {
        try {
            RarArchive(file).use { rar ->
                if (rar.isEncrypted) {
                    throw ArchiveUnsupportedException("Encrypted RAR archives cannot be decrypted without native RAR5 support.")
                }
                val entries = rar.fileHeaders.map { h ->
                    val path = h.fileName.replace('\\', '/')
                    ArchiveEntryItem(
                        name = path.trimEnd('/').substringAfterLast('/'),
                        fullPath = path,
                        isDirectory = h.isDirectory,
                        sizeBytes = h.fullUnpackSize,
                        compressedSizeBytes = h.fullPackSize,
                        lastModified = h.mTime?.time ?: file.lastModified(),
                        isEncrypted = h.isEncrypted
                    )
                }
                val meta = ArchiveMetadata(
                    format = ArchiveFormat.RAR,
                    compressionMethod = "RAR4",
                    isSolid = rar.mainHeader?.isSolid == true,
                    isEncrypted = rar.isEncrypted,
                    fileCount = entries.count { !it.isDirectory },
                    folderCount = entries.count { it.isDirectory },
                    totalUncompressedSize = entries.filter { !it.isDirectory }.sumOf { it.sizeBytes },
                    archiveSize = file.length()
                )
                return meta to entries
            }
        } catch (e: UnsupportedRarV5Exception) {
            throw ArchiveUnsupportedException("RAR5 format is not supported yet. RAR4, ZIP, 7z, TAR, and GZ are supported.")
        }
    }

    suspend fun readEntryBytes(
        archiveFile: File,
        entryFullPath: String,
        password: String? = null,
        maxBytes: Int = 512 * 1024
    ): ByteArray = withContext(Dispatchers.IO) {
        val targetNorm = entryFullPath.replace('\\', '/').trim('/')
        when (ArchiveFormat.fromFileName(archiveFile.name)) {
            ArchiveFormat.ZIP -> {
                val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                val header = zf.fileHeaders.firstOrNull {
                    it.fileName.replace('\\', '/').trim('/') == targetNorm
                } ?: throw IllegalArgumentException("Entry not found: $entryFullPath")
                try {
                    zf.getInputStream(header).use { input ->
                        readLimited(input, maxBytes)
                    }
                } catch (e: ZipException) {
                    if (e.type == ZipException.Type.WRONG_PASSWORD) throw ArchiveWrongPasswordException()
                    if (header.isEncrypted && password.isNullOrEmpty()) throw ArchivePasswordRequiredException()
                    throw e
                }
            }
            ArchiveFormat.SEVEN_Z -> {
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sz ->
                    var e: SevenZArchiveEntry? = sz.nextEntry
                    while (e != null) {
                        if (e.name.replace('\\', '/').trim('/') == targetNorm) {
                            return@withContext readLimited(sz.getInputStream(e), maxBytes)
                        }
                        e = sz.nextEntry
                    }
                    throw IllegalArgumentException("Entry not found: $entryFullPath")
                }
            }
            ArchiveFormat.TAR -> readTarEntryBytes(archiveFile, false, targetNorm, maxBytes)
            ArchiveFormat.GZ -> {
                try {
                    readTarEntryBytes(archiveFile, true, targetNorm, maxBytes)
                } catch (_: Exception) {
                    GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gis ->
                        readLimited(gis, maxBytes)
                    }
                }
            }
            ArchiveFormat.RAR -> {
                RarArchive(archiveFile).use { rar ->
                    val header = rar.fileHeaders.firstOrNull {
                        it.fileName.replace('\\', '/').trim('/') == targetNorm
                    } ?: throw IllegalArgumentException("Entry not found: $entryFullPath")
                    val baos = ByteArrayOutputStream()
                    rar.extractFile(header, baos)
                    val bytes = baos.toByteArray()
                    if (bytes.size > maxBytes) bytes.copyOf(maxBytes) else bytes
                }
            }
            ArchiveFormat.UNKNOWN -> throw ArchiveUnsupportedException("Unsupported archive format")
        }
    }

    private fun readTarEntryBytes(file: File, gzipped: Boolean, targetNorm: String, maxBytes: Int): ByteArray {
        val rawIn = BufferedInputStream(FileInputStream(file))
        val stream = if (gzipped) GzipCompressorInputStream(rawIn) else rawIn
        TarArchiveInputStream(stream).use { tis ->
            var e = tis.nextEntry
            while (e != null) {
                if (e.name.replace('\\', '/').trim('/') == targetNorm) {
                    return readLimited(tis, maxBytes)
                }
                e = tis.nextEntry
            }
        }
        throw IllegalArgumentException("Entry not found: $targetNorm")
    }

    private fun readLimited(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            baos.write(buf, 0, read)
            total += read
        }
        return baos.toByteArray()
    }

    suspend fun createArchive(
        sources: List<File>,
        destArchive: File,
        format: ArchiveFormat,
        level: CompressionLevel,
        password: String?,
        splitSizeBytes: Long,
        onProgress: (ProgressUpdate) -> Unit
    ) = withContext(Dispatchers.IO) {
        destArchive.parentFile?.mkdirs()
        val allEntries = collectFilesRecursively(sources)
        val totalCount = allEntries.size.coerceAtLeast(1)

        when (format) {
            ArchiveFormat.ZIP -> {
                val params = ZipParameters().apply {
                    compressionMethod = if (level == CompressionLevel.STORE) Zip4jMethod.STORE else Zip4jMethod.DEFLATE
                    compressionLevel = when (level) {
                        CompressionLevel.STORE -> Zip4jLevel.NO_COMPRESSION
                        CompressionLevel.FAST -> Zip4jLevel.FAST
                        CompressionLevel.NORMAL -> Zip4jLevel.NORMAL
                        CompressionLevel.MAXIMUM -> Zip4jLevel.ULTRA
                    }
                    if (!password.isNullOrEmpty()) {
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                }
                val zipFile = if (!password.isNullOrEmpty()) {
                    ZipFile(destArchive, password.toCharArray())
                } else {
                    ZipFile(destArchive)
                }

                if (splitSizeBytes >= 65536L) {
                    // Stage files into a temporary directory for split ZIP creation
                    val stageDir = File(destArchive.parentFile, ".packright_stage_${System.currentTimeMillis()}")
                    stageDir.mkdirs()
                    try {
                        allEntries.forEachIndexed { idx, (file, relPath) ->
                            currentCoroutineContext().ensureActive()
                            onProgress(ProgressUpdate(file.name, ((idx * 50) / totalCount)))
                            val target = File(stageDir, relPath.trimEnd('/'))
                            if (file.isDirectory) target.mkdirs() else {
                                target.parentFile?.mkdirs()
                                file.copyTo(target, overwrite = true)
                            }
                        }
                        params.isIncludeRootFolder = false
                        onProgress(ProgressUpdate(destArchive.name, 75))
                        zipFile.createSplitZipFileFromFolder(stageDir, params, true, splitSizeBytes)
                    } finally {
                        stageDir.deleteRecursively()
                    }
                } else {
                    if (allEntries.isEmpty()) {
                        // Create empty valid zip
                        val emptyStage = File(destArchive.parentFile, ".empty_${System.currentTimeMillis()}")
                        emptyStage.mkdirs()
                        try {
                            params.isIncludeRootFolder = false
                            zipFile.addFolder(emptyStage, params)
                        } finally {
                            emptyStage.deleteRecursively()
                        }
                    } else {
                        allEntries.forEachIndexed { idx, (file, relPath) ->
                            currentCoroutineContext().ensureActive()
                            onProgress(ProgressUpdate(file.name, ((idx + 1) * 100) / totalCount))
                            val entryParams = ZipParameters(params).apply {
                                fileNameInZip = relPath
                            }
                            if (file.isDirectory) {
                                // Ensure directory header exists
                                zipFile.addStream(ByteArray(0).inputStream(), entryParams)
                            } else {
                                zipFile.addFile(file, entryParams)
                            }
                        }
                    }
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                val method = when (level) {
                    CompressionLevel.STORE -> SevenZMethod.COPY
                    CompressionLevel.FAST -> SevenZMethod.DEFLATE
                    CompressionLevel.NORMAL, CompressionLevel.MAXIMUM -> SevenZMethod.LZMA2
                }
                SevenZOutputFile(destArchive).use { sevenZ ->
                    sevenZ.setContentCompression(method)
                    val buf = ByteArray(16384)
                    allEntries.forEachIndexed { idx, (file, relPath) ->
                        currentCoroutineContext().ensureActive()
                        onProgress(ProgressUpdate(file.name, ((idx + 1) * 100) / totalCount))
                        val entry = sevenZ.createArchiveEntry(file, relPath)
                        sevenZ.putArchiveEntry(entry)
                        if (!file.isDirectory) {
                            FileInputStream(file).use { fis ->
                                var r: Int
                                while (fis.read(buf).also { r = it } != -1) {
                                    currentCoroutineContext().ensureActive()
                                    sevenZ.write(buf, 0, r)
                                }
                            }
                        }
                        sevenZ.closeArchiveEntry()
                    }
                }
            }

            ArchiveFormat.TAR, ArchiveFormat.GZ -> {
                val rawOut = BufferedOutputStream(FileOutputStream(destArchive))
                val outStream = if (format == ArchiveFormat.GZ) {
                    val gzParams = GzipParameters().apply {
                        compressionLevel = when (level) {
                            CompressionLevel.STORE -> Deflater.NO_COMPRESSION
                            CompressionLevel.FAST -> Deflater.BEST_SPEED
                            CompressionLevel.NORMAL -> Deflater.DEFAULT_COMPRESSION
                            CompressionLevel.MAXIMUM -> Deflater.BEST_COMPRESSION
                        }
                    }
                    GzipCompressorOutputStream(rawOut, gzParams)
                } else rawOut

                TarArchiveOutputStream(outStream).use { tos ->
                    tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    tos.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                    val buf = ByteArray(16384)
                    allEntries.forEachIndexed { idx, (file, relPath) ->
                        currentCoroutineContext().ensureActive()
                        onProgress(ProgressUpdate(file.name, ((idx + 1) * 100) / totalCount))
                        val entry = tos.createArchiveEntry(file, relPath)
                        tos.putArchiveEntry(entry)
                        if (!file.isDirectory) {
                            FileInputStream(file).use { fis ->
                                var r: Int
                                while (fis.read(buf).also { r = it } != -1) {
                                    currentCoroutineContext().ensureActive()
                                    tos.write(buf, 0, r)
                                }
                            }
                        }
                        tos.closeArchiveEntry()
                    }
                    tos.finish()
                }
            }

            ArchiveFormat.RAR, ArchiveFormat.UNKNOWN -> {
                throw ArchiveUnsupportedException("Creating ${format.label} archives is not supported.")
            }
        }
    }

    suspend fun extractArchive(
        archiveFile: File,
        destDir: File,
        destVirtualRoot: String,
        password: String?,
        selectedEntryPaths: Set<String>? = null,
        onProgress: (ProgressUpdate) -> Unit,
        onConflict: suspend (ConflictInfo) -> ConflictResolution
    ) = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        var applyAllResolution: ConflictResolution? = null

        suspend fun checkConflictAndPrepare(
            outFile: File,
            relPath: String,
            srcSize: Long,
            srcModified: Long
        ): Boolean {
            if (!outFile.exists()) return true
            val decision = applyAllResolution ?: onConflict(
                ConflictInfo(
                    targetVirtualPath = "$destVirtualRoot/${relPath.trimStart('/')}",
                    fileName = outFile.name,
                    sourceSize = srcSize,
                    sourceModified = srcModified,
                    existingSize = outFile.length(),
                    existingModified = outFile.lastModified()
                )
            )
            return when (decision) {
                ConflictResolution.REPLACE -> true
                ConflictResolution.SKIP -> false
                ConflictResolution.CANCEL -> throw CancellationException("Cancelled by user")
            }
        }

        fun matchesSelection(entryPath: String): Boolean {
            if (selectedEntryPaths == null) return true
            val norm = entryPath.replace('\\', '/').trim('/')
            return selectedEntryPaths.any { sel ->
                val selNorm = sel.replace('\\', '/').trim('/')
                norm == selNorm || norm.startsWith("$selNorm/")
            }
        }

        when (ArchiveFormat.fromFileName(archiveFile.name)) {
            ArchiveFormat.ZIP -> {
                val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                if (!zf.isValidZipFile) throw IllegalStateException("Corrupt or invalid ZIP archive.")
                val headers = zf.fileHeaders.filter { matchesSelection(it.fileName) }
                val total = headers.size.coerceAtLeast(1)
                headers.forEachIndexed { idx, header ->
                    currentCoroutineContext().ensureActive()
                    val rel = header.fileName.replace('\\', '/')
                    onProgress(ProgressUpdate(rel.substringAfterLast('/'), ((idx + 1) * 100) / total))
                    val outFile = resolveSafeTarget(destDir, rel)
                    if (header.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        val shouldWrite = checkConflictAndPrepare(
                            outFile, rel, header.uncompressedSize, header.lastModifiedTimeEpoch
                        )
                        if (shouldWrite) {
                            try {
                                zf.extractFile(header, destDir.absolutePath)
                            } catch (e: ZipException) {
                                if (e.type == ZipException.Type.WRONG_PASSWORD) throw ArchiveWrongPasswordException()
                                if (header.isEncrypted && password.isNullOrEmpty()) throw ArchivePasswordRequiredException()
                                throw e
                            }
                        }
                    }
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                try {
                    builder.get().use { sz ->
                        val total = sz.entries.count().coerceAtLeast(1)
                        var idx = 0
                        var entry = sz.nextEntry
                        val buf = ByteArray(16384)
                        while (entry != null) {
                            currentCoroutineContext().ensureActive()
                            idx++
                            if (matchesSelection(entry.name)) {
                                onProgress(ProgressUpdate(entry.name.substringAfterLast('/'), (idx * 100) / total))
                                val outFile = resolveSafeTarget(destDir, entry.name)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    val mod = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else archiveFile.lastModified()
                                    if (checkConflictAndPrepare(outFile, entry.name, entry.size, mod)) {
                                        FileOutputStream(outFile).use { fos ->
                                            sz.getInputStream(entry).use { ins ->
                                                var r: Int
                                                while (ins.read(buf).also { r = it } != -1) {
                                                    currentCoroutineContext().ensureActive()
                                                    fos.write(buf, 0, r)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            entry = sz.nextEntry
                        }
                    }
                } catch (e: PasswordRequiredException) {
                    throw ArchivePasswordRequiredException()
                }
            }

            ArchiveFormat.TAR, ArchiveFormat.GZ -> {
                val isGz = ArchiveFormat.fromFileName(archiveFile.name) == ArchiveFormat.GZ
                var extractedAsTar = false
                if (!isGz || archiveFile.name.lowercase().endsWith(".tar.gz") || archiveFile.name.lowercase().endsWith(".tgz") || isTarInsideGz(archiveFile)) {
                    extractedAsTar = true
                    val rawIn = BufferedInputStream(FileInputStream(archiveFile))
                    val stream = if (isGz) GzipCompressorInputStream(rawIn) else rawIn
                    TarArchiveInputStream(stream).use { tis ->
                        var entry = tis.nextEntry
                        var idx = 0
                        val buf = ByteArray(16384)
                        while (entry != null) {
                            currentCoroutineContext().ensureActive()
                            idx++
                            if (matchesSelection(entry.name)) {
                                onProgress(ProgressUpdate(entry.name.substringAfterLast('/'), (idx * 12).coerceAtMost(95)))
                                val outFile = resolveSafeTarget(destDir, entry.name)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    if (checkConflictAndPrepare(outFile, entry.name, entry.size, entry.modTime.time)) {
                                        FileOutputStream(outFile).use { fos ->
                                            var r: Int
                                            while (tis.read(buf).also { r = it } != -1) {
                                                currentCoroutineContext().ensureActive()
                                                fos.write(buf, 0, r)
                                            }
                                        }
                                    }
                                }
                            }
                            entry = tis.nextEntry
                        }
                    }
                }
                if (!extractedAsTar) {
                    val outName = archiveFile.name.removeSuffix(".gz").ifEmpty { "${archiveFile.name}.out" }
                    val outFile = resolveSafeTarget(destDir, outName)
                    onProgress(ProgressUpdate(outName, 50))
                    if (checkConflictAndPrepare(outFile, outName, archiveFile.length(), archiveFile.lastModified())) {
                        GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gis ->
                            FileOutputStream(outFile).use { fos -> gis.copyTo(fos) }
                        }
                    }
                }
                onProgress(ProgressUpdate(archiveFile.name, 100))
            }

            ArchiveFormat.RAR -> {
                try {
                    RarArchive(archiveFile).use { rar ->
                        if (rar.isEncrypted) throw ArchiveUnsupportedException("Encrypted RAR archives are not supported.")
                        val headers = rar.fileHeaders.filter { matchesSelection(it.fileName) }
                        val total = headers.size.coerceAtLeast(1)
                        headers.forEachIndexed { idx, h ->
                            currentCoroutineContext().ensureActive()
                            val rel = h.fileName.replace('\\', '/')
                            onProgress(ProgressUpdate(rel.substringAfterLast('/'), ((idx + 1) * 100) / total))
                            val outFile = resolveSafeTarget(destDir, rel)
                            if (h.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                if (checkConflictAndPrepare(outFile, rel, h.fullUnpackSize, h.mTime?.time ?: archiveFile.lastModified())) {
                                    FileOutputStream(outFile).use { fos -> rar.extractFile(h, fos) }
                                }
                            }
                        }
                    }
                } catch (e: UnsupportedRarV5Exception) {
                    throw ArchiveUnsupportedException("RAR5 archives are not supported yet. Try ZIP, 7z, TAR, GZ, or RAR4.")
                }
            }

            ArchiveFormat.UNKNOWN -> throw ArchiveUnsupportedException("Unsupported archive format.")
        }
    }

    private fun isTarInsideGz(file: File): Boolean {
        return runCatching {
            GzipCompressorInputStream(BufferedInputStream(FileInputStream(file))).use { gis ->
                TarArchiveInputStream(gis).use { tis ->
                    tis.nextEntry != null
                }
            }
        }.getOrDefault(false)
    }

    suspend fun testIntegrity(
        archiveFile: File,
        password: String?,
        onProgress: (ProgressUpdate) -> Unit
    ): IntegrityReport = withContext(Dispatchers.IO) {
        val errors = mutableListOf<String>()
        var checked = 0
        when (ArchiveFormat.fromFileName(archiveFile.name)) {
            ArchiveFormat.ZIP -> {
                val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                if (!zf.isValidZipFile) {
                    return@withContext IntegrityReport(archiveFile.name, false, 0, listOf("Invalid ZIP central directory header"))
                }
                val headers = zf.fileHeaders
                val total = headers.size.coerceAtLeast(1)
                val buf = ByteArray(8192)
                headers.forEachIndexed { idx, h ->
                    currentCoroutineContext().ensureActive()
                    onProgress(ProgressUpdate(h.fileName, ((idx + 1) * 100) / total))
                    if (!h.isDirectory) {
                        checked++
                        try {
                            zf.getInputStream(h).use { ins ->
                                while (ins.read(buf) != -1) { /* CRC verified by ZipInputStream */ }
                            }
                        } catch (e: ZipException) {
                            if (e.type == ZipException.Type.WRONG_PASSWORD) throw ArchiveWrongPasswordException()
                            if (h.isEncrypted && password.isNullOrEmpty()) throw ArchivePasswordRequiredException()
                            errors.add("${h.fileName}: ${e.message ?: "CRC/stream error"}")
                        } catch (e: Exception) {
                            errors.add("${h.fileName}: ${e.message ?: "Corrupted data"}")
                        }
                    }
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sz ->
                    val buf = ByteArray(8192)
                    var e = sz.nextEntry
                    while (e != null) {
                        currentCoroutineContext().ensureActive()
                        if (!e.isDirectory) {
                            checked++
                            onProgress(ProgressUpdate(e.name, (checked * 10).coerceAtMost(95)))
                            try {
                                sz.getInputStream(e).use { ins -> while (ins.read(buf) != -1) {} }
                            } catch (ex: Exception) {
                                errors.add("${e.name}: ${ex.message}")
                            }
                        }
                        e = sz.nextEntry
                    }
                }
            }

            ArchiveFormat.TAR, ArchiveFormat.GZ -> {
                val isGz = ArchiveFormat.fromFileName(archiveFile.name) == ArchiveFormat.GZ
                val buf = ByteArray(8192)
                try {
                    val rawIn = BufferedInputStream(FileInputStream(archiveFile))
                    val stream = if (isGz) GzipCompressorInputStream(rawIn) else rawIn
                    TarArchiveInputStream(stream).use { tis ->
                        var e = tis.nextEntry
                        while (e != null) {
                            currentCoroutineContext().ensureActive()
                            checked++
                            onProgress(ProgressUpdate(e.name, 50))
                            while (tis.read(buf) != -1) {}
                            e = tis.nextEntry
                        }
                    }
                } catch (e: Exception) {
                    errors.add(e.message ?: "Stream verification failed")
                }
            }

            ArchiveFormat.RAR -> {
                RarArchive(archiveFile).use { rar ->
                    val headers = rar.fileHeaders
                    val total = headers.size.coerceAtLeast(1)
                    headers.forEachIndexed { idx, h ->
                        currentCoroutineContext().ensureActive()
                        onProgress(ProgressUpdate(h.fileName, ((idx + 1) * 100) / total))
                        if (!h.isDirectory) {
                            checked++
                            try {
                                rar.extractFile(h, ByteArrayOutputStream())
                            } catch (e: Exception) {
                                errors.add("${h.fileName}: ${e.message}")
                            }
                        }
                    }
                }
            }

            ArchiveFormat.UNKNOWN -> errors.add("Unsupported archive format")
        }
        onProgress(ProgressUpdate(archiveFile.name, 100))
        IntegrityReport(archiveFile.name, errors.isEmpty(), checked, errors)
    }

    suspend fun addFilesToZip(
        archiveFile: File,
        files: List<File>,
        subFolderInZip: String,
        password: String?
    ) = withContext(Dispatchers.IO) {
        val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
        val basePrefix = subFolderInZip.trim('/')
        val params = ZipParameters().apply {
            compressionMethod = Zip4jMethod.DEFLATE
            compressionLevel = Zip4jLevel.NORMAL
            if (!password.isNullOrEmpty()) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }
        val items = collectFilesRecursively(files)
        for ((f, rel) in items) {
            val zipPath = if (basePrefix.isEmpty()) rel else "$basePrefix/$rel"
            val p = ZipParameters(params).apply { fileNameInZip = zipPath }
            if (f.isDirectory) {
                zf.addStream(ByteArray(0).inputStream(), p)
            } else {
                zf.addFile(f, p)
            }
        }
    }

    suspend fun removeEntriesFromZip(
        archiveFile: File,
        entryPaths: List<String>,
        password: String?
    ) = withContext(Dispatchers.IO) {
        val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
        zf.removeFiles(entryPaths)
    }
}
