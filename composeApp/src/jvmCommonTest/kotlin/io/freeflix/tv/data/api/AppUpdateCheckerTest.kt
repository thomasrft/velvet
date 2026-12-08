package io.freeflix.tv.data.api

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `normalizeSourceToEndpoint supports owner-repo github URLs and direct JSON URLs`() {
        assertEquals(
            "https://api.github.com/repos/example/velvet/releases/latest",
            AppUpdateChecker.normalizeSourceToEndpoint("example/velvet")
        )
        assertEquals(
            "https://api.github.com/repos/example/velvet/releases/latest",
            AppUpdateChecker.normalizeSourceToEndpoint("https://github.com/example/velvet")
        )
        assertEquals(
            "https://api.github.com/repos/example/velvet/releases/latest",
            AppUpdateChecker.normalizeSourceToEndpoint("https://github.com/example/velvet/releases")
        )
        assertEquals(
            "http://192.168.1.25:8787/update.json",
            AppUpdateChecker.normalizeSourceToEndpoint("  http://192.168.1.25:8787/update.json  ")
        )
        assertNull(AppUpdateChecker.normalizeSourceToEndpoint("   "))
        assertNull(AppUpdateChecker.normalizeSourceToEndpoint("not-a-valid-source"))
    }

    @Test
    fun `isNewerVersion compares versionCode first then semver segments`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.4.0", null, "1.3.0", 6))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.10.0", null, "1.9.5", 6))
        assertFalse(AppUpdateChecker.isNewerVersion("1.3.0", null, "1.3.0", 6))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.9", null, "1.3.0", 6))

        assertTrue(AppUpdateChecker.isNewerVersion("1.3.0", 7, "1.3.0", 6))
        assertFalse(AppUpdateChecker.isNewerVersion("1.4.0", 5, "1.3.0", 6))
    }

    @Test
    fun `parseUpdateResponse parses both GitHub Releases and custom update json`() {
        val ghJson = """
            {
              "tag_name": "v1.4.0",
              "body": "Améliorations lecteur et OTA",
              "html_url": "https://github.com/example/velvet/releases/tag/v1.4.0",
              "assets": [
                {
                  "name": "velvet-v1.4.0.apk",
                  "size": 42000000,
                  "browser_download_url": "https://github.com/example/velvet/releases/download/v1.4.0/velvet-v1.4.0.apk"
                },
                {
                  "name": "Velvet-1.4.0.dmg",
                  "size": 75000000,
                  "browser_download_url": "https://github.com/example/velvet/releases/download/v1.4.0/Velvet-1.4.0.dmg"
                }
              ]
            }
        """.trimIndent()

        val ghParsed = AppUpdateChecker.parseUpdateResponse(ghJson, osName = "Mac OS X")
        assertNotNull(ghParsed)
        assertEquals("1.4.0", ghParsed!!.versionName)
        assertEquals("Améliorations lecteur et OTA", ghParsed.releaseNotes)
        assertEquals(42_000_000L, ghParsed.apkSizeBytes)
        assertTrue(ghParsed.apkDownloadUrl!!.endsWith(".apk"))
        assertTrue(ghParsed.desktopDownloadUrl!!.endsWith(".dmg"))

        val customJson = """
            {
              "versionName": "1.3.1",
              "versionCode": 7,
              "apkUrl": "http://192.168.1.25:8787/velvet.apk",
              "apkSizeBytes": 39500000,
              "notes": "OTA LAN test"
            }
        """.trimIndent()

        val customParsed = AppUpdateChecker.parseUpdateResponse(customJson)
        assertNotNull(customParsed)
        assertEquals("1.3.1", customParsed!!.versionName)
        assertEquals(7, customParsed.versionCode)
        assertEquals("http://192.168.1.25:8787/velvet.apk", customParsed.apkDownloadUrl)
        assertEquals(39_500_000L, customParsed.apkSizeBytes)
        assertEquals("OTA LAN test", customParsed.releaseNotes)
    }

    @Test
    fun `checkForUpdate returns update info when newer and null when already up to date`() = runTest {
        val bodyJson = """
            {
              "versionName": "1.4.0",
              "versionCode": 7,
              "apkUrl": "http://192.168.1.25:8787/velvet.apk"
            }
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val checker = AppUpdateChecker(client)
        val newer = checker.checkForUpdate("http://192.168.1.25:8787/update.json", "1.3.0", 6)
        assertTrue(newer.isSuccess)
        assertEquals("1.4.0", newer.getOrNull()?.versionName)

        val upToDate = checker.checkForUpdate("http://192.168.1.25:8787/update.json", "1.4.0", 7)
        assertTrue(upToDate.isSuccess)
        assertNull(upToDate.getOrNull())
    }
}
