package id.mushafku

import id.mushafku.data.AppUpdater
import id.mushafku.data.ParsedVersion
import id.mushafku.data.PushManager
import id.mushafku.data.UpdateChannel
import id.mushafku.data.UpdateCheckReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AppUpdaterTest {
    private val samplePayload = """
        [
          {
            "tag_name": "v0.1.0-ci.2.aaaa111",
            "prerelease": true,
            "draft": false,
            "html_url": "https://github.com/tekocheng/mushafku/releases/tag/v0.1.0-ci.2.aaaa111",
            "body": "CI 2",
            "assets": [
              {
                "name": "Mushafku-v0.1.0-ci.2.aaaa111.apk",
                "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.1.0-ci.2.aaaa111/Mushafku-v0.1.0-ci.2.aaaa111.apk",
                "size": 1000
              },
              {
                "name": "SHA256SUMS.txt",
                "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.1.0-ci.2.aaaa111/SHA256SUMS.txt",
                "size": 100
              }
            ]
          },
          {
            "tag_name": "v0.1.0-ci.10.bbbb222",
            "prerelease": true,
            "draft": false,
            "html_url": "https://github.com/tekocheng/mushafku/releases/tag/v0.1.0-ci.10.bbbb222",
            "body": "CI 10",
            "assets": [
              {
                "name": "Mushafku-v0.1.0-ci.10.bbbb222.apk",
                "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.1.0-ci.10.bbbb222/Mushafku-v0.1.0-ci.10.bbbb222.apk",
                "size": 1000
              },
              {
                "name": "SHA256SUMS.txt",
                "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.1.0-ci.10.bbbb222/SHA256SUMS.txt",
                "size": 100
              }
            ]
          },
          {
            "tag_name": "v0.1.0",
            "prerelease": false,
            "draft": false,
            "html_url": "https://github.com/tekocheng/mushafku/releases/tag/v0.1.0",
            "body": "Stable",
            "assets": [
              {
                "name": "Mushafku-v0.1.0.apk",
                "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.1.0/Mushafku-v0.1.0.apk",
                "size": 1200
              },
              {
                "name": "SHA256SUMS.txt",
                "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.1.0/SHA256SUMS.txt",
                "size": 100
              }
            ]
          }
        ]
    """.trimIndent()

    @Test
    fun versionOrderingHandlesCiAndStableCorrectly() {
        val ci2 = ParsedVersion.parse("0.1.0-ci.2.aaaa111")!!
        val ci10 = ParsedVersion.parse("0.1.0-ci.10.bbbb222")!!
        val stable = ParsedVersion.parse("v0.1.0")!!
        val nextCi = ParsedVersion.parse("0.2.0-ci.1.cccc333")!!

        assertTrue(ci10 > ci2)
        assertTrue(stable > ci10)
        assertTrue(nextCi > stable)
        assertEquals(ci10, ParsedVersion.parse("0.1.0-ci.10.bbbb222-debug"))
    }

    @Test
    fun stableChannelIgnoresCiPrereleases() {
        val found = AppUpdater.findUpdateFromJson(samplePayload, "0.1.0-ci.1.0000000", UpdateChannel.STABLE)
        assertNotNull(found)
        assertEquals("v0.1.0", found!!.tagName)

        assertNull(AppUpdater.findUpdateFromJson(samplePayload, "0.1.0", UpdateChannel.STABLE))
    }

    @Test
    fun ciChannelPicksHighestOverallIncludingStable() {
        val found = AppUpdater.findUpdateFromJson(samplePayload, "0.1.0-ci.2.aaaa111", UpdateChannel.CI)
        assertNotNull(found)
        assertEquals("v0.1.0", found!!.tagName)
    }

    @Test
    fun singleReleaseParserSupportsLatestEndpointForStable() {
        val single = """
            {
              "tag_name": "v0.6.0",
              "prerelease": false,
              "draft": false,
              "html_url": "https://github.com/tekocheng/mushafku/releases/tag/v0.6.0",
              "body": "Rilis stabil",
              "assets": [
                {
                  "name": "Mushafku-v0.6.0.apk",
                  "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.6.0/Mushafku-v0.6.0.apk",
                  "size": 1200
                },
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/tekocheng/mushafku/releases/download/v0.6.0/SHA256SUMS.txt",
                  "size": 100
                }
              ]
            }
        """.trimIndent()
        val found = AppUpdater.findUpdateFromSingleReleaseJson(single, "0.6.0-ci.15.aaaa111", UpdateChannel.STABLE)
        assertNotNull(found)
        assertEquals("v0.6.0", found!!.tagName)
        assertNull(AppUpdater.findUpdateFromSingleReleaseJson(single, "0.6.0", UpdateChannel.STABLE))
    }

    @Test
    fun shouldAutoCheckRespectsToggleWindowAndClockRollback() {
        val now = 10L * 60L * 60L * 1000L
        assertFalse(AppUpdater.shouldAutoCheck(0L, now, enabled = false))
        assertTrue(AppUpdater.shouldAutoCheck(0L, now, enabled = true))
        assertFalse(AppUpdater.shouldAutoCheck(now - (AppUpdater.AUTO_CHECK_INTERVAL_MS - 60_000L), now, enabled = true))
        assertTrue(AppUpdater.shouldAutoCheck(now - AppUpdater.AUTO_CHECK_INTERVAL_MS, now, enabled = true))
        assertTrue(AppUpdater.shouldAutoCheck(now + 60_000L, now, enabled = true))
        assertFalse(
            AppUpdater.shouldAutoCheck(
                lastSuccessMillis = now - 30_000L,
                lastFailMillis = 0L,
                nowMillis = now,
                enabled = true,
                coldStart = true,
            ),
        )
        assertTrue(
            AppUpdater.shouldAutoCheck(
                lastSuccessMillis = now - AppUpdater.AUTO_COLD_START_MIN_INTERVAL_MS,
                lastFailMillis = 0L,
                nowMillis = now,
                enabled = true,
                coldStart = true,
            ),
        )
        assertFalse(AppUpdater.shouldAutoCheck(0L, lastFailMillis = now - 60_000L, nowMillis = now, enabled = true))
        assertTrue(
            AppUpdater.shouldAutoCheck(
                0L,
                lastFailMillis = now - AppUpdater.AUTO_RETRY_COOLDOWN_MS,
                nowMillis = now,
                enabled = true,
            ),
        )
        assertTrue(UpdateCheckReceiver.shouldPostNotification("v0.8.4-ci.1.aaa", notifiedTag = null, dismissedTag = null))
        assertFalse(UpdateCheckReceiver.shouldPostNotification("v0.8.4-ci.1.aaa", notifiedTag = "v0.8.4-ci.1.aaa", dismissedTag = null))
        assertFalse(UpdateCheckReceiver.shouldPostNotification("v0.8.4-ci.1.aaa", notifiedTag = null, dismissedTag = "v0.8.4-ci.1.aaa"))
        assertTrue(UpdateCheckReceiver.shouldPostNotification("v0.8.4-ci.2.bbb", notifiedTag = "v0.8.4-ci.1.aaa", dismissedTag = "v0.8.4-ci.1.aaa"))
        assertEquals(
            "Perbaikan bug widget",
            AppUpdater.cleanReleaseNotes("**Perbaikan** bug widget\n**Full Changelog**: https://github.com/x/y/compare/a...b"),
        )
        assertEquals(
            "Catatan",
            AppUpdater.cleanReleaseNotes("Catatan\nFull Changelog: https://github.com/x/y/compare/a...b"),
        )
        assertEquals(600, AppUpdater.cleanReleaseNotes("a".repeat(800)).length)
    }

    @Test
    fun parseRejectsInvalidVersionStringsAndOverflow() {
        assertNull(ParsedVersion.parse(""))
        assertNull(ParsedVersion.parse("0.7.2-rc1"))
        assertNull(ParsedVersion.parse("0.7"))
        assertNull(ParsedVersion.parse("v0.7.2\nfoo"))
        assertNull(ParsedVersion.parse("0.1.0-ci.99999999999999.aaaa111"))
    }

    @Test
    fun updaterRejectsDraftPrereleaseMissingAssetsAndForeignRepo() {
        val draft = """[{"tag_name":"v9.0.0","draft":true,"prerelease":false,"assets":[{"name":"Mushafku-v9.0.0.apk","browser_download_url":"https://github.com/tekocheng/mushafku/releases/download/v9.0.0/Mushafku-v9.0.0.apk","size":100},{"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/tekocheng/mushafku/releases/download/v9.0.0/SHA256SUMS.txt","size":100}]}]"""
        assertNull(AppUpdater.findUpdateFromJson(draft, "0.1.0", UpdateChannel.CI))

        val preSingle = """{"tag_name":"v9.0.0-ci.1.aaaa111","draft":false,"prerelease":true,"assets":[{"name":"Mushafku-v9.0.0-ci.1.aaaa111.apk","browser_download_url":"https://github.com/tekocheng/mushafku/releases/download/v9.0.0-ci.1.aaaa111/Mushafku-v9.0.0-ci.1.aaaa111.apk","size":100},{"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/tekocheng/mushafku/releases/download/v9.0.0-ci.1.aaaa111/SHA256SUMS.txt","size":100}]}"""
        assertNull(AppUpdater.findUpdateFromSingleReleaseJson(preSingle, "0.1.0", UpdateChannel.STABLE))

        val noApk = """[{"tag_name":"v9.0.0","draft":false,"prerelease":false,"assets":[{"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/tekocheng/mushafku/releases/download/v9.0.0/SHA256SUMS.txt","size":100}]}]"""
        assertNull(AppUpdater.findUpdateFromJson(noApk, "0.1.0", UpdateChannel.STABLE))

        val noSums = """[{"tag_name":"v9.0.0","draft":false,"prerelease":false,"assets":[{"name":"Mushafku-v9.0.0.apk","browser_download_url":"https://github.com/tekocheng/mushafku/releases/download/v9.0.0/Mushafku-v9.0.0.apk","size":100}]}]"""
        assertNull(AppUpdater.findUpdateFromJson(noSums, "0.1.0", UpdateChannel.STABLE))

        val foreignOrigin = """[{"tag_name":"v9.0.0","draft":false,"prerelease":false,"assets":[{"name":"Mushafku-v9.0.0.apk","browser_download_url":"https://evil.example/Mushafku-v9.0.0.apk","size":100},{"name":"SHA256SUMS.txt","browser_download_url":"https://evil.example/SHA256SUMS.txt","size":100}]}]"""
        assertNull(AppUpdater.findUpdateFromJson(foreignOrigin, "0.1.0", UpdateChannel.STABLE))

        val foreignRepoPrefix = """[{"tag_name":"v9.0.0","draft":false,"prerelease":false,"assets":[{"name":"Mushafku-v9.0.0.apk","browser_download_url":"https://github.com/tekocheng/mushafku-evil/releases/download/v9.0.0/Mushafku-v9.0.0.apk","size":100},{"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/tekocheng/mushafku-evil/releases/download/v9.0.0/SHA256SUMS.txt","size":100}]}]"""
        assertNull(AppUpdater.findUpdateFromJson(foreignRepoPrefix, "0.1.0", UpdateChannel.STABLE))
    }

    @Test
    fun sha256SumsParserExtractsMatchingFileHash() {
        val hash = "a".repeat(64)
        val sums = "$hash  Mushafku-v0.1.0.apk\r\n${"b".repeat(64)}  other.apk\r\n"
        assertEquals(hash, AppUpdater.parseSha256ForFile(sums, "Mushafku-v0.1.0.apk"))
        assertEquals(hash, AppUpdater.parseSha256ForFile("${hash.uppercase()} *dist/Mushafku-v0.1.0.apk\r\n", "Mushafku-v0.1.0.apk"))
        assertNull(AppUpdater.parseSha256ForFile("${"g".repeat(64)}  Mushafku-v0.1.0.apk\n", "Mushafku-v0.1.0.apk"))
        assertNull(AppUpdater.parseSha256ForFile("${"a".repeat(63)}  Mushafku-v0.1.0.apk\n", "Mushafku-v0.1.0.apk"))
        assertNull(AppUpdater.parseSha256ForFile(sums, "missing.apk"))
    }

    @Test
    fun verifyOrDeleteApkRemovesFileOnMismatchAndKeepsOnMatch() {
        val dir = Files.createTempDirectory("mushafku-apk-verify").toFile()
        try {
            val file = java.io.File(dir, "app.apk").apply { writeBytes("hello".toByteArray()) }
            val goodHash = AppUpdater.sha256Of(file)
            AppUpdater.verifyOrDeleteApk(file, goodHash)
            assertTrue(file.isFile)

            var threw = false
            try {
                AppUpdater.verifyOrDeleteApk(file, "0".repeat(64))
            } catch (_: IllegalStateException) {
                threw = true
            }
            assertTrue(threw)
            assertFalse(file.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun fcmTopicsPayloadParsingAndDeliveryGatesWork() {
        assertEquals(setOf("mushafku_app_stable"), PushManager.fcmAppTopics(UpdateChannel.STABLE))
        assertEquals(setOf("mushafku_app_stable", "mushafku_app_ci"), PushManager.fcmAppTopics(UpdateChannel.CI))

        val parsed = PushManager.parsePushPayloadMap(
            mapOf(
                "type" to "app_update",
                "repo" to "tekocheng/mushafku",
                "tag" to "v0.8.5-ci.1.abc1234",
                "prerelease" to "true",
                "title" to "Update Mushafku v0.8.5-ci.1.abc1234",
                "body" to "Jalur CI tersedia.",
            ),
        )
        assertNotNull(parsed)
        assertEquals("app_update", parsed!!.type)
        assertEquals("v0.8.5-ci.1.abc1234", parsed.tag)
        assertTrue(parsed.prerelease)
        assertNull(PushManager.parsePushPayloadMap(mapOf("type" to "")))
        assertNull(PushManager.parsePushPayloadMap(mapOf("type" to "app_update")))

        assertTrue(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "0.8.4-ci.58.4ba0cae",
                tag = "v0.8.4",
                isPrerelease = false,
                notifiedTag = null,
                dismissedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "0.8.4-ci.58.4ba0cae",
                tag = "v0.8.5-ci.1.abc1234",
                isPrerelease = true,
                notifiedTag = null,
                dismissedTag = null,
            ),
        )
        assertTrue(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.CI,
                currentVersion = "0.8.4-ci.58.4ba0cae",
                tag = "v0.8.5-ci.1.abc1234",
                isPrerelease = true,
                notifiedTag = null,
                dismissedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.CI,
                currentVersion = "0.8.5-ci.1.abc1234",
                tag = "v0.8.5-ci.1.abc1234",
                isPrerelease = true,
                notifiedTag = null,
                dismissedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = false,
                channel = UpdateChannel.CI,
                currentVersion = "0.8.4",
                tag = "v0.8.5",
                isPrerelease = false,
                notifiedTag = null,
                dismissedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.CI,
                currentVersion = "0.8.4",
                tag = "v0.8.5",
                isPrerelease = false,
                notifiedTag = "v0.8.5",
                dismissedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.CI,
                currentVersion = "0.8.4",
                tag = "v0.8.5",
                isPrerelease = false,
                notifiedTag = null,
                dismissedTag = "v0.8.5",
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdate = true,
                channel = UpdateChannel.CI,
                currentVersion = "0.8.4",
                tag = "v0.8.5",
                isPrerelease = false,
                notifiedTag = null,
                dismissedTag = null,
                repo = "tekocheng/bootkit",
            ),
        )
    }
}
