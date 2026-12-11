package com.example.utils

import com.example.data.ArchiveFormat
import com.example.data.FileCategory
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {
    private val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    private val shortDateFormat = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(4)
        val unit = "KMGT"[exp - 1]
        val value = bytes / 1024.0.pow(exp.toDouble())
        return String.format(Locale.US, "%.2f %sB", value, unit)
    }

    fun formatSizeWithExactBytes(bytes: Long): String = "${formatBytes(bytes)} ($bytes B)"

    fun formatDate(timestamp: Long): String = dateFormat.format(Date(timestamp))

    fun formatShortDate(timestamp: Long): String = shortDateFormat.format(Date(timestamp))

    fun detectCategory(name: String, isDirectory: Boolean): FileCategory {
        if (isDirectory) return FileCategory.FOLDER
        if (ArchiveFormat.fromFileName(name) != ArchiveFormat.UNKNOWN) return FileCategory.ARCHIVE
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" -> FileCategory.IMAGE
            "mp3", "wav", "ogg", "flac", "aac", "m4a" -> FileCategory.AUDIO
            "mp4", "mkv", "mov", "webm", "avi" -> FileCategory.VIDEO
            "txt", "md", "csv", "pdf", "doc", "docx", "rtf", "log" -> FileCategory.DOCUMENT
            "kt", "java", "ts", "tsx", "js", "json", "xml", "yml", "yaml", "c", "cpp", "py", "sh", "html", "css" -> FileCategory.CODE
            else -> FileCategory.OTHER
        }
    }

    fun detectMimeType(name: String, isDirectory: Boolean): String {
        if (isDirectory) return "inode/directory"
        val archiveFmt = ArchiveFormat.fromFileName(name)
        if (archiveFmt != ArchiveFormat.UNKNOWN) return archiveFmt.mimeType
        return when (name.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "txt", "log" -> "text/plain"
            "md" -> "text/markdown"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "mp4" -> "video/mp4"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }
    }

    fun isTextPreviewable(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("txt", "md", "csv", "json", "xml", "log", "kt", "java", "ts", "js", "py", "c", "cpp", "h", "sh", "yml", "yaml", "html", "css", "ini", "conf")
    }

    fun isImagePreviewable(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")
    }

    fun computeHashes(file: File): Pair<String, String> {
        val md5 = MessageDigest.getInstance("MD5")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { fis ->
            var read: Int
            while (fis.read(buffer).also { read = it } != -1) {
                md5.update(buffer, 0, read)
                sha256.update(buffer, 0, read)
            }
        }
        return md5.digest().toHex() to sha256.digest().toHex()
    }

    fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
