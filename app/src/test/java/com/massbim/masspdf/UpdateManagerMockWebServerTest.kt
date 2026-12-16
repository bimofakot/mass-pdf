package com.massbim.masspdf

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.update.ApkValidationResult
import com.massbim.masspdf.update.AppUpdateManager
import com.massbim.masspdf.update.GitHubUpdateApi
import com.massbim.masspdf.update.UpdateCheckResult
import com.squareup.moshi.Moshi
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

@RunWith(RobolectricTestRunner::class)
class UpdateManagerMockWebServerTest {

    private lateinit var context: Application
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var server: MockWebServer
    private lateinit var okHttp: OkHttpClient
    private lateinit var api: GitHubUpdateApi

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = UserPreferencesRepository(context)
        server = MockWebServer().apply { start() }
        okHttp = OkHttpClient.Builder().build()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
            .build()
            .create(GitHubUpdateApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun checkForUpdates_fetchesReleaseShaAndChangelogAndRespects304Etag() = runTest {
        val fakeSha = "a".repeat(64)
        val baseUrl = server.url("/").toString().trimEnd('/')
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("releases/latest") && request.getHeader("If-None-Match") == "\"etag-v9\"" -> {
                        MockResponse().setResponseCode(304).addHeader("ETag", "\"etag-v9\"")
                    }
                    path.contains("releases/latest") -> {
                        val json = """
                            {
                              "tag_name": "v9.0.0",
                              "name": "Mass PDF v9.0.0",
                              "body": "## What's Changed\n* Auto note",
                              "assets": [
                                {
                                  "name": "Mass-PDF-Terbaru.apk",
                                  "browser_download_url": "$baseUrl/download/v9.0.0/Mass-PDF-Terbaru.apk",
                                  "size": 1048576
                                },
                                {
                                  "name": "Mass-PDF-Terbaru.apk.sha256",
                                  "browser_download_url": "$baseUrl/download/v9.0.0/Mass-PDF-Terbaru.apk.sha256",
                                  "size": 90
                                }
                              ]
                            }
                        """.trimIndent()
                        MockResponse()
                            .setResponseCode(200)
                            .addHeader("ETag", "\"etag-v9\"")
                            .setBody(json)
                    }
                    path.endsWith(
                        ".sha256"
                    ) -> MockResponse().setResponseCode(200).setBody("$fakeSha  Mass-PDF-Terbaru.apk")
                    path.endsWith("CHANGELOG.md") -> {
                        MockResponse().setResponseCode(200).setBody(
                            """
                            ## [9.0.0] — Rilis MockWebServer
                            ### Ditambahkan
                            - Fitur uji otomatis rilis
                            ---
                            """.trimIndent()
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val manager = createManager(allowUntrustedTestHosts = true)
        val first = manager.checkForUpdates(forceManual = true)
        assertTrue(first is UpdateCheckResult.UpdateAvailable)
        val info = (first as UpdateCheckResult.UpdateAvailable).info
        assertEquals("v9.0.0", info.versionTag)
        assertEquals(fakeSha, info.sha256Digest)
        assertTrue(info.releaseNotes.contains("Fitur uji otomatis rilis"))

        val cached304 = manager.checkForUpdates(forceManual = true)
        assertTrue(cached304 is UpdateCheckResult.UpdateAvailable)
        assertEquals("v9.0.0", (cached304 as UpdateCheckResult.UpdateAvailable).info.versionTag)
    }

    @Test
    fun checkForUpdates_fallsBackToGithubWebRedirectWhenApiRateLimited() = runTest {
        val baseUrl = server.url("/").toString().trimEnd('/')
        val validSha = sha256Hex("mock-apk-bytes".toByteArray())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/repos/bimofakot/mass-pdf/releases/latest" -> MockResponse().setResponseCode(403)
                    path == "/web/releases/latest" -> {
                        MockResponse().setResponseCode(302).addHeader("Location", "$baseUrl/releases/tag/v9.2.0")
                    }
                    path == "/download/v9.2.0/Mass-PDF-Terbaru.apk.sha256" -> {
                        MockResponse().setResponseCode(200).setBody(validSha)
                    }
                    path == "/download/v9.2.0/Mass-PDF-Terbaru.apk" && request.method == "HEAD" -> {
                        MockResponse().setResponseCode(200).addHeader("Content-Length", "2048")
                    }
                    path.endsWith("CHANGELOG.md") -> MockResponse().setResponseCode(404)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val manager = createManager(allowUntrustedTestHosts = true)
        val result = manager.checkForUpdates(forceManual = true)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals("v9.2.0", info.versionTag)
        assertEquals(2048L, info.apkSizeBytes)
        assertEquals(validSha, info.sha256Digest)
    }

    @Test
    fun downloadAndValidateApk_blocksUntrustedHostsAndDeletesMismatchedSha() = runTest {
        val strictManager = createManager(allowUntrustedTestHosts = false)
        val blockedUrlResult = strictManager.downloadAndValidateApk(
            apkUrl = server.url("/download/Mass-PDF-Terbaru.apk").toString(),
            apkName = "Mass-PDF-Terbaru.apk",
            expectedSha256 = "a".repeat(64)
        )
        assertTrue(blockedUrlResult is ApkValidationResult.Invalid)

        server.enqueue(MockResponse().setResponseCode(200).setBody("tampered-apk-binary"))
        val testManager = createManager(allowUntrustedTestHosts = true)
        val mismatchResult = testManager.downloadAndValidateApk(
            apkUrl = server.url("/download/Mass-PDF-Terbaru.apk").toString(),
            apkName = "Tampered.apk",
            expectedSha256 = "b".repeat(64)
        )
        assertTrue(mismatchResult is ApkValidationResult.Invalid)
        val leftFile = File(File(context.cacheDir, "updates"), "Tampered.apk")
        assertFalse(leftFile.exists())
    }

    private fun createManager(allowUntrustedTestHosts: Boolean): AppUpdateManager {
        val baseUrl = server.url("/").toString().trimEnd('/')
        return AppUpdateManager(
            context = context,
            prefs = prefs,
            okHttp = okHttp,
            api = api,
            githubLatestWebUrl = "$baseUrl/web/releases/latest",
            githubReleaseDownloadBase = "$baseUrl/download",
            rawChangelogBaseUrl = "$baseUrl/raw",
            allowUntrustedTestHosts = allowUntrustedTestHosts
        )
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }
}
