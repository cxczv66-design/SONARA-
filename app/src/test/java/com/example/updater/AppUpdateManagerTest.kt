package com.example.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun parseUpdateInfo_parsesValidVersionJson() {
        val raw = """
            {
              "versionCode": 12,
              "versionName": "1.2.4",
              "apkUrl": "https://github.com/sonara-org/SONARA/releases/download/v1.2.4/SONARA-v1.2.4.apk",
              "changelog": "Improved lock-screen playback and faster stream failover."
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseUpdateInfo(raw)
        assertNotNull(parsed)
        assertEquals(12, parsed!!.versionCode)
        assertEquals("1.2.4", parsed.versionName)
        assertEquals(
            "https://github.com/sonara-org/SONARA/releases/download/v1.2.4/SONARA-v1.2.4.apk",
            parsed.apkUrl
        )
        assertEquals("Improved lock-screen playback and faster stream failover.", parsed.changelog)
    }

    @Test
    fun parseUpdateInfo_rejectsInvalidOrZeroVersion() {
        assertNull(AppUpdateManager.parseUpdateInfo("{bad json"))
        assertNull(
            AppUpdateManager.parseUpdateInfo(
                """{"versionCode":0,"versionName":"1.0.0","apkUrl":"https://example.com/a.apk"}"""
            )
        )
        assertNull(
            AppUpdateManager.parseUpdateInfo(
                """{"versionCode":2,"versionName":"","apkUrl":"https://example.com/a.apk"}"""
            )
        )
    }

    @Test
    fun isConfiguredUpdateUrl_skipsPlaceholderAndNonHttps() {
        assertFalse(
            AppUpdateManager.isConfiguredUpdateUrl(
                "https://raw.githubusercontent.com/YOUR_GITHUB_USERNAME/SONARA/main/version.json"
            )
        )
        assertFalse(AppUpdateManager.isConfiguredUpdateUrl(""))
        assertFalse(AppUpdateManager.isConfiguredUpdateUrl("http://insecure.example.com/version.json"))
        assertTrue(
            AppUpdateManager.isConfiguredUpdateUrl(
                "https://raw.githubusercontent.com/acme/SONARA/main/version.json"
            )
        )
    }

    @Test
    fun isUpdateNewer_checksStrictlyHigherVersionCodeAndHttpsUrl() {
        val newer = UpdateInfo(
            versionCode = 5,
            versionName = "1.0.5",
            apkUrl = "https://github.com/acme/SONARA/releases/download/v1.0.5/SONARA-v1.0.5.apk"
        )
        val same = newer.copy(versionCode = 4)
        val insecure = newer.copy(apkUrl = "http://github.com/acme/a.apk")

        assertTrue(AppUpdateManager.isUpdateNewer(newer, currentVersionCode = 4))
        assertFalse(AppUpdateManager.isUpdateNewer(same, currentVersionCode = 4))
        assertFalse(AppUpdateManager.isUpdateNewer(insecure, currentVersionCode = 4))
    }
}
