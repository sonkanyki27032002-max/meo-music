package com.meomusic.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.StandardCharsets

class AppUpdateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `parseUpdateManifestJson parses valid manifest with camelCase and snake_case fields`() {
        val validJson = """
            {
              "versionCode": 5,
              "versionName": "2.2.0",
              "releaseDate": "2026-12-23",
              "releaseNotes": "Smart Home Widget + Real Audio Metadata",
              "apkUrl": "https://github.com/sonkanyki27032002-max/meo-music/releases/download/v2.2.0/MeoMusic-2.2.0.apk",
              "sha256": "ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789",
              "minimumSupportedVersion": 2
            }
        """.trimIndent()

        val manifest = AppUpdateManager.parseUpdateManifestJson(validJson)
        assertEquals(5, manifest.versionCode)
        assertEquals("2.2.0", manifest.versionName)
        assertEquals("2026-12-23", manifest.releaseDate)
        assertEquals("Smart Home Widget + Real Audio Metadata", manifest.releaseNotes)
        assertEquals(
            "https://github.com/sonkanyki27032002-max/meo-music/releases/download/v2.2.0/MeoMusic-2.2.0.apk",
            manifest.apkUrl
        )
        assertEquals(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
            manifest.sha256
        )
        assertEquals(2, manifest.minimumSupportedVersion)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parseUpdateManifestJson rejects manifest with invalid apkUrl scheme`() {
        val badUrlJson = """
            {
              "versionCode": 3,
              "versionName": "2.2.0",
              "apkUrl": "ftp://example.com/app.apk"
            }
        """.trimIndent()
        AppUpdateManager.parseUpdateManifestJson(badUrlJson)
    }

    @Test
    fun `parseGitHubReleaseJson ignores draft and prerelease and parses stable release assets`() {
        val draftJson = """
            {
              "tag_name": "v2.3.0",
              "draft": true,
              "prerelease": false,
              "body": "Draft build",
              "assets": []
            }
        """.trimIndent()
        assertNull("Draft release must be ignored", AppUpdateManager.parseGitHubReleaseJson(draftJson))

        val prereleaseJson = """
            {
              "tag_name": "v2.3.0-beta1",
              "draft": false,
              "prerelease": true,
              "body": "Beta build",
              "assets": []
            }
        """.trimIndent()
        assertNull("Prerelease must be ignored", AppUpdateManager.parseGitHubReleaseJson(prereleaseJson))

        val sha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val stableJson = """
            {
              "tag_name": "v2.3.0",
              "published_at": "2026-12-23T10:00:00Z",
              "draft": false,
              "prerelease": false,
              "body": "versionCode: 4\nSHA-256: $sha",
              "assets": [
                {
                  "name": "update-manifest.json",
                  "browser_download_url": "https://github.com/org/repo/releases/download/v2.3.0/update-manifest.json"
                },
                {
                  "name": "MeoMusic-v2.3.0-release.apk",
                  "browser_download_url": "https://github.com/org/repo/releases/download/v2.3.0/MeoMusic-v2.3.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateManager.parseGitHubReleaseJson(stableJson)
        assertNotNull(release)
        assertEquals("v2.3.0", release!!.tagName)
        assertFalse(release.isDraft)
        assertFalse(release.isPrerelease)
        assertEquals(
            "https://github.com/org/repo/releases/download/v2.3.0/update-manifest.json",
            release.manifestAssetUrl
        )
        assertEquals(
            "https://github.com/org/repo/releases/download/v2.3.0/MeoMusic-v2.3.0-release.apk",
            release.apkAssetUrl
        )
        assertEquals(sha, release.sha256FromNotes)
        assertEquals(4, release.inferredVersionCode)
    }

    @Test
    fun `isUpdateEligible enforces upgrade up-to-date downgrade protection and minimumSupportedVersion`() {
        val manifestV5Min2 = UpdateManifest(
            versionCode = 5,
            versionName = "2.5.0",
            releaseDate = "2026-12-23",
            releaseNotes = "Release",
            apkUrl = "https://example.com/app.apk",
            sha256 = "",
            minimumSupportedVersion = 2
        )

        // Eligible: versionCode > current AND current >= minimumSupportedVersion
        assertTrue(AppUpdateManager.isUpdateEligible(currentVersionCode = 2, manifest = manifestV5Min2))
        assertTrue(AppUpdateManager.isUpdateEligible(currentVersionCode = 4, manifest = manifestV5Min2))

        // Up-to-date: versionCode == current -> NOT eligible
        assertFalse(AppUpdateManager.isUpdateEligible(currentVersionCode = 5, manifest = manifestV5Min2))

        // Downgrade protection: versionCode < current -> NOT eligible
        assertFalse(AppUpdateManager.isUpdateEligible(currentVersionCode = 6, manifest = manifestV5Min2))

        // Minimum supported version check: current < minimumSupportedVersion -> NOT eligible
        assertFalse(AppUpdateManager.isUpdateEligible(currentVersionCode = 1, manifest = manifestV5Min2))
    }

    @Test
    fun `computeSha256 and verifyChecksum pass on valid bytes and fail on corrupted bytes`() {
        val validBytes = "MeoMusic-HiRes-APK-Payload-v2.1.0".toByteArray(StandardCharsets.UTF_8)
        val expectedSha = AppUpdateManager.computeSha256(validBytes)
        assertEquals(64, expectedSha.length)

        val tempApk = tempFolder.newFile("test.apk")
        tempApk.writeBytes(validBytes)

        val fileSha = AppUpdateManager.computeSha256(tempApk)
        assertEquals(expectedSha, fileSha)
        assertTrue(AppUpdateManager.verifyChecksum(fileSha, expectedSha))
        assertTrue("Checksum comparison should be case-insensitive", AppUpdateManager.verifyChecksum(fileSha, expectedSha.uppercase()))

        // Corrupted payload must fail checksum verification
        val corruptedBytes = validBytes.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        val corruptedSha = AppUpdateManager.computeSha256(corruptedBytes)
        assertFalse(AppUpdateManager.verifyChecksum(corruptedSha, expectedSha))

        // Invalid length checksum must fail
        assertFalse(AppUpdateManager.verifyChecksum("short", expectedSha))
        assertFalse(AppUpdateManager.verifyChecksum(expectedSha, ""))
    }

    @Test
    fun `isValidUpdateUrl accepts valid https URLs and rejects http and unsafe schemes`() {
        assertTrue(AppUpdateManager.isValidUpdateUrl("https://github.com/org/repo/releases/download/v2.1.0/app.apk"))
        assertTrue(AppUpdateManager.isValidUpdateUrl("  HTTPS://example.com/update-manifest.json  "))

        assertFalse(AppUpdateManager.isValidUpdateUrl("http://192.168.1.10:8080/update-manifest.json"))
        assertFalse(AppUpdateManager.isValidUpdateUrl(""))
        assertFalse(AppUpdateManager.isValidUpdateUrl("   "))
        assertFalse(AppUpdateManager.isValidUpdateUrl("ftp://example.com/app.apk"))
        assertFalse(AppUpdateManager.isValidUpdateUrl("file:///sdcard/app.apk"))
        assertFalse(AppUpdateManager.isValidUpdateUrl("javascript:alert(1)"))
        assertFalse(AppUpdateManager.isValidUpdateUrl("github.com/org/repo"))
    }

    @Test
    fun `compareSemanticVersions compares major minor patch and prerelease suffixes accurately`() {
        assertTrue(AppUpdateManager.compareSemanticVersions("2.1.0", "2.0.0") > 0)
        assertTrue(AppUpdateManager.compareSemanticVersions("2.1.0", "1.0.0-audiophile") > 0)
        assertTrue(AppUpdateManager.compareSemanticVersions("v2.1.1", "2.1.0") > 0)
        assertEquals(0, AppUpdateManager.compareSemanticVersions("v2.1.0", "2.1.0"))
        assertTrue(AppUpdateManager.compareSemanticVersions("1.9.9", "2.0.0") < 0)
    }
}
