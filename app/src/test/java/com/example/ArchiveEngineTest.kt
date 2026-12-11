package com.example

import com.example.data.ArchiveFormat
import com.example.data.CompressionLevel
import com.example.data.ConflictResolution
import com.example.utils.FormatUtils
import com.example.workers.ArchiveEngine
import com.example.workers.ArchiveWrongPasswordException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveEngineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun zipCreateInspectTestExtractAndEdit_worksEndToEnd() = runBlocking {
        val srcDir = tempFolder.newFolder("src")
        val f1 = File(srcDir, "hello.txt").apply { writeText("Hello PackRight!") }
        val f2 = File(srcDir, "extra.txt").apply { writeText("Extra payload") }
        val zipOut = File(tempFolder.root, "bundle.zip")

        ArchiveEngine.createArchive(
            sources = listOf(f1),
            destArchive = zipOut,
            format = ArchiveFormat.ZIP,
            level = CompressionLevel.NORMAL,
            password = "secret",
            splitSizeBytes = 0L,
            onProgress = {}
        )

        assertTrue(zipOut.exists())
        assertTrue(ArchiveEngine.isArchiveEncrypted(zipOut))

        val (meta, entries) = ArchiveEngine.inspectArchive(zipOut, "secret")
        assertEquals(ArchiveFormat.ZIP, meta.format)
        assertEquals(1, entries.size)

        // Wrong password throws ArchiveWrongPasswordException when reading
        var wrongPwdCaught = false
        try {
            ArchiveEngine.readEntryBytes(zipOut, "hello.txt", "wrong")
        } catch (_: ArchiveWrongPasswordException) {
            wrongPwdCaught = true
        }
        assertTrue(wrongPwdCaught)

        // Integrity check passes with right password
        val report = ArchiveEngine.testIntegrity(zipOut, "secret") {}
        assertTrue(report.passed)
        assertEquals(1, report.checkedEntries)

        // Add and remove entry in ZIP
        ArchiveEngine.addFilesToZip(zipOut, listOf(f2), "", "secret")
        val (_, afterAdd) = ArchiveEngine.inspectArchive(zipOut, "secret")
        assertEquals(2, afterAdd.size)

        ArchiveEngine.removeEntriesFromZip(zipOut, listOf("hello.txt"), "secret")
        val (_, afterRemove) = ArchiveEngine.inspectArchive(zipOut, "secret")
        assertEquals(1, afterRemove.size)
        assertEquals("extra.txt", afterRemove.first().name)

        // Extract and verify content
        val extractDir = tempFolder.newFolder("out")
        ArchiveEngine.extractArchive(
            archiveFile = zipOut,
            destDir = extractDir,
            destVirtualRoot = "/out",
            password = "secret",
            onProgress = {},
            onConflict = { ConflictResolution.REPLACE }
        )
        assertEquals("Extra payload", File(extractDir, "extra.txt").readText())
    }

    @Test
    fun sevenZipAndTarGz_createAndExtractSuccessfully() = runBlocking {
        val src = tempFolder.newFile("data.csv").apply { writeText("a,b,c\n1,2,3\n") }

        val sevenZ = File(tempFolder.root, "test.7z")
        ArchiveEngine.createArchive(listOf(src), sevenZ, ArchiveFormat.SEVEN_Z, CompressionLevel.NORMAL, null, 0L) {}
        val (meta7z, entries7z) = ArchiveEngine.inspectArchive(sevenZ)
        assertEquals(ArchiveFormat.SEVEN_Z, meta7z.format)
        assertEquals(1, entries7z.size)
        val out7z = tempFolder.newFolder("out7z")
        ArchiveEngine.extractArchive(sevenZ, out7z, "/out7z", null, null, {}, { ConflictResolution.REPLACE })
        assertEquals("a,b,c\n1,2,3\n", File(out7z, "data.csv").readText())

        val tarGz = File(tempFolder.root, "test.tar.gz")
        ArchiveEngine.createArchive(listOf(src), tarGz, ArchiveFormat.GZ, CompressionLevel.MAXIMUM, null, 0L) {}
        val (metaGz, entriesGz) = ArchiveEngine.inspectArchive(tarGz)
        assertEquals(ArchiveFormat.GZ, metaGz.format)
        assertEquals(1, entriesGz.size)
        val outGz = tempFolder.newFolder("outgz")
        ArchiveEngine.extractArchive(tarGz, outGz, "/outgz", null, null, {}, { ConflictResolution.REPLACE })
        assertEquals("a,b,c\n1,2,3\n", File(outGz, "data.csv").readText())

        val (md5, sha256) = FormatUtils.computeHashes(src)
        assertEquals(32, md5.length)
        assertEquals(64, sha256.length)
    }
}
