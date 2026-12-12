package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import com.example.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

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
}
