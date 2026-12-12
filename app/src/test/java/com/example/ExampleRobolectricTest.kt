package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.files.ImportedPdfResult
import com.example.data.files.IntentPdfImporter
import com.example.data.files.PdfFileScanner
import com.example.data.files.SharePdfHelper
import com.example.data.prefs.UserPreferencesRepository
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import com.example.update.ApkValidationResult
import com.example.update.AppUpdateManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Mass PDF`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Mass PDF", appName)
    }

    @Test
    fun `semantic version comparison handles 1_10_0 greater than 1_2_0`() {
        assertTrue(AppUpdateManager.isVersionNewer("v1.10.0", "1.2.0"))
        assertTrue(AppUpdateManager.isVersionNewer("1.10.0", "1.2.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.2.0", "1.10.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.0.0", "1.0.0"))
    }

    @Test
    fun `pdf validator rejects empty and non-pdf files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emptyFile = File(context.cacheDir, "empty.pdf").apply { writeBytes(ByteArray(0)) }
        assertTrue(PdfValidator.validateFile(emptyFile) is PdfValidationResult.Invalid)

        val badHeader = File(context.cacheDir, "bad.pdf").apply { writeText("HELLO_WORLD") }
        assertTrue(PdfValidator.validateFile(badHeader) is PdfValidationResult.Invalid)

        val validHeader = File(context.cacheDir, "good.pdf").apply { writeText("%PDF-1.4\n...") }
        assertTrue(PdfValidator.validateFile(validHeader) is PdfValidationResult.Valid)

        emptyFile.delete()
        badHeader.delete()
        validHeader.delete()
    }

    @Test
    fun `sanitizePdfName and resolveConfinedTargetFile block path traversal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val baseDir = File(context.cacheDir, "test_confined").apply { mkdirs() }

        val sanitized = IntentPdfImporter.sanitizePdfName("../../etc/passwd")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertTrue(sanitized.endsWith(".pdf"))

        assertNull(IntentPdfImporter.resolveConfinedTargetFile(baseDir, "../../escape.pdf"))
        val safeFile = IntentPdfImporter.resolveConfinedTargetFile(baseDir, "abc__$sanitized")
        assertTrue(safeFile != null && safeFile.canonicalPath.startsWith(baseDir.canonicalPath))
        baseDir.deleteRecursively()
    }

    @Test
    fun `copyWithSizeLimit aborts when stream exceeds maxBytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val target = File(context.cacheDir, "oversize.pdf")
        val payload = ByteArray(2048) { 0x25 }
        var threw = false
        try {
            IntentPdfImporter.copyWithSizeLimit(ByteArrayInputStream(payload), target, 1024L)
        } catch (_: IOException) {
            threw = true
        }
        assertTrue(threw)
        target.delete()
    }

    @Test
    fun `intent importer rejects cleartext http links`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val importer = IntentPdfImporter(context)
            val result = importer.importFromIntentUri(Uri.parse("http://example.com/doc.pdf"))
            assertTrue(result is ImportedPdfResult.Error)
        }
    }

    @Test
    fun `update manager enforces trusted github https urls and mandatory sha256`() {
        assertTrue(
            AppUpdateManager.isTrustedGithubApkUrl(
                "https://github.com/bimofakot/mass-pdf/releases/download/v1.0.1/Mass-PDF-Terbaru.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isTrustedGithubApkUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123.apk"
            )
        )
        assertFalse(AppUpdateManager.isTrustedGithubApkUrl("http://github.com/evil.apk"))
        assertFalse(AppUpdateManager.isTrustedGithubApkUrl("https://evil.example.com/Mass-PDF.apk"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AppUpdateManager(context, UserPreferencesRepository(context))
        val fakeApk = File(context.cacheDir, "fake_update.apk").apply { writeText("not_an_apk") }
        val validation = manager.validateDownloadedApk(fakeApk, null)
        assertTrue(validation is ApkValidationResult.Invalid)
        assertFalse(fakeApk.exists())
    }

    @Test
    fun `scanner excludes shared_pdfs directory from library scan`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val shareDir = File(context.cacheDir, SharePdfHelper.SHARED_DIR_NAME).apply { mkdirs() }
            val sharedFile = File(shareDir, "share_test.pdf").apply { writeText("%PDF-1.4\n...") }
            val scanner = PdfFileScanner(context)
            val scanned = scanner.scanDevicePdfs()
            assertFalse(scanned.any { it.localPath == sharedFile.absolutePath })
            sharedFile.delete()
        }
    }
}
