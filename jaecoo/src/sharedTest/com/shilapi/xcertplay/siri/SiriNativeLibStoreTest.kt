package com.shilapi.xcertplay.siri

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SiriNativeLibStoreTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Test fun missingWithoutFiles() {
        assertFalse(SiriNativeLibStore.isReady(app))
        assertEquals(SiriNativeLibStore.Status.MISSING, SiriNativeLibStore.status(app))
        assertTrue(SiriNativeLibStore.statusLine(app).contains("vosk=missing"))
    }

    @Test fun parseManifestReadsPacks() {
        val manifest = SiriNativeLibStore.parseManifest(
            """
            {
              "abi": "arm64-v8a",
              "packs": [
                {"id":"vosk","version":"0.3.75","file":"vosk-0.3.75-arm64-v8a.zip","sha256":"abc"},
                {"id":"desay-siri","version":"1","file":"desay-siri-1-arm64-v8a.zip","sha256":"def"}
              ]
            }
            """.trimIndent(),
        )
        assertEquals("arm64-v8a", manifest.abi)
        assertEquals(2, manifest.packs.size)
        assertEquals("vosk", manifest.packs[0].id)
        assertEquals("0.3.75", manifest.packs[0].version)
    }

    @Test fun flattenZipEntryNameStripsOneDirectory() {
        assertEquals("libvosk.so", SiriNativeLibStore.flattenZipEntryName("vosk-0.3.75/libvosk.so"))
        assertEquals("libvosk.so", SiriNativeLibStore.flattenZipEntryName("libvosk.so"))
        assertNull(SiriNativeLibStore.flattenZipEntryName("a/b/c.so"))
        assertNull(SiriNativeLibStore.flattenZipEntryName("/"))
    }

    @Test fun unzipFlatExtractsSoAtRoot() {
        val zip = File(app.cacheDir, "pack.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("pack-1/libvosk.so"))
            zos.write(byteArrayOf(1, 2, 3, 4))
            zos.closeEntry()
        }
        val dest = File(app.cacheDir, "out")
        dest.mkdirs()
        SiriNativeLibStore.unzipFlat(zip, dest)
        assertTrue(File(dest, "libvosk.so").isFile)
        assertEquals(4, File(dest, "libvosk.so").length())
    }

    @Test fun unzippedFilesArePresentBeforeInstalledJson() {
        SiriNativeLibStore.rootDir(app).deleteRecursively()
        val dest = SiriNativeLibStore.packDir(app, "vosk")
        dest.mkdirs()
        File(dest, "libvosk.so").writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(SiriNativeLibStore.packFilesPresent(app, "vosk"))
        assertFalse(SiriNativeLibStore.isPackReady(app, "vosk"))
        File(SiriNativeLibStore.rootDir(app), "installed.json").writeText("""{"vosk":"0.3.75"}""")
        assertTrue(SiriNativeLibStore.isPackReady(app, "vosk"))
    }
}
