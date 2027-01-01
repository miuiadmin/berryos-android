package com.berry.osandroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun versionComparisonIsNumeric() {
        assertTrue(UpdateParsers.isNewer("0.2.0", "0.3.0"))
        assertTrue(UpdateParsers.isNewer("0.2.0", "0.10.0"))
        assertTrue(UpdateParsers.isNewer("0.2.0", "v0.2.1"))
        assertFalse(UpdateParsers.isNewer("0.2.0", "0.2.0"))
        assertFalse(UpdateParsers.isNewer("0.3.0", "0.2.9"))
        assertEquals(0, UpdateParsers.compareVersions("v0.2", "0.2.0"))
        assertEquals(1, UpdateParsers.compareVersions("1.0.0", "0.99.99"))
    }

    @Test
    fun extractsVersionFromTagOrAssetName() {
        assertEquals("0.3.0", UpdateParsers.versionOf("v0.3.0"))
        assertEquals("0.3.0", UpdateParsers.versionOf("berryos-android-0.3.0.apk"))
        assertNull(UpdateParsers.versionOf("latest"))
    }

    @Test
    fun parsesGitHubReleasesAndPicksNewestStableApk() {
        val json = """
        [
          {
            "tag_name": "v0.2.0",
            "name": "BerryOS for Android v0.2.0",
            "draft": false,
            "prerelease": false,
            "body": "old notes",
            "published_at": "2027-01-01T00:00:00Z",
            "html_url": "https://github.com/miuiadmin/berryos-android/releases/tag/v0.2.0",
            "assets": [
              {"name": "berryos-android-0.2.0.apk", "size": 62578794, "browser_download_url": "https://example.test/0.2.0.apk", "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"},
              {"name": "berryos-android-0.2.0.apk.sha256", "size": 92, "browser_download_url": "https://example.test/0.2.0.apk.sha256"}
            ]
          },
          {
            "tag_name": "v0.3.0",
            "name": "BerryOS for Android v0.3.0",
            "draft": false,
            "prerelease": false,
            "body": "new notes",
            "published_at": "2027-02-01T00:00:00Z",
            "html_url": "https://github.com/miuiadmin/berryos-android/releases/tag/v0.3.0",
            "assets": [
              {"name": "THIRD-PARTY-NOTICES.md", "size": 2305, "browser_download_url": "https://example.test/notices.md"},
              {"name": "berryos-android-0.3.0.apk", "size": 63000000, "browser_download_url": "https://example.test/0.3.0.apk", "digest": "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}
            ]
          },
          {
            "tag_name": "v0.4.0-beta.1",
            "name": "beta",
            "draft": false,
            "prerelease": true,
            "body": "beta",
            "assets": [{"name": "berryos-android-0.4.0-beta.1.apk", "size": 1, "browser_download_url": "https://example.test/beta.apk"}]
          },
          {
            "tag_name": "v9.9.9",
            "name": "draft",
            "draft": true,
            "prerelease": false,
            "assets": [{"name": "berryos-android-9.9.9.apk", "size": 1, "browser_download_url": "https://example.test/draft.apk"}]
          }
        ]
        """.trimIndent()
        val release = UpdateParsers.fromGitHubReleases(json)
        assertNotNull(release)
        assertEquals("v0.3.0", release!!.tag)
        assertEquals("0.3.0", release.version)
        assertEquals("BerryOS for Android v0.3.0", release.title)
        assertEquals("new notes", release.notes)
        assertEquals("https://example.test/0.3.0.apk", release.apkUrl)
        assertEquals("berryos-android-0.3.0.apk", release.apkName)
        assertEquals(63000000L, release.sizeBytes)
        assertEquals("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", release.apkSha256)
    }

    @Test
    fun releaseWithoutApkAssetIsIgnored() {
        val json = """[{"tag_name":"v1.0.0","draft":false,"prerelease":false,"assets":[{"name":"notes.txt","browser_download_url":"https://example.test/n.txt"}]}]"""
        assertNull(UpdateParsers.fromGitHubReleases(json))
        assertNull(UpdateParsers.fromGitHubReleases("not json"))
    }

    @Test
    fun parsesSingleRelease() {
        val json = """{"tag_name":"v0.5.0","name":"v0.5.0","draft":false,"prerelease":false,"assets":[{"name":"berryos-android-0.5.0.apk","size":10,"browser_download_url":"https://example.test/a.apk"}]}"""
        val r = UpdateParsers.fromGitHubRelease(json)
        assertEquals("0.5.0", r?.version)
        assertNull(r?.apkSha256)
    }

    @Test
    fun parsesAtomFeedFallback() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <updated>2027-02-01T00:00:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/miuiadmin/berryos-android/releases/tag/v0.3.0"/>
                <title>BerryOS for Android v0.3.0</title>
                <content type="html">&lt;h1&gt;Title&lt;/h1&gt;
&lt;ul&gt;
&lt;li&gt;&lt;strong&gt;Feature&lt;/strong&gt;: works &amp;amp; ok&lt;/li&gt;
&lt;/ul&gt;</content>
              </entry>
              <entry>
                <updated>2027-03-01T00:00:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/miuiadmin/berryos-android/releases/tag/v0.4.0-beta.1"/>
                <title>beta</title>
                <content type="html">beta</content>
              </entry>
            </feed>
        """.trimIndent()
        val r = UpdateParsers.fromAtom(xml)
        assertNotNull(r)
        assertEquals("v0.3.0", r!!.tag)
        assertEquals("0.3.0", r.version)
        assertEquals("BerryOS for Android v0.3.0", r.title)
        assertEquals("https://github.com/miuiadmin/berryos-android/releases/download/v0.3.0/berryos-android-0.3.0.apk", r.apkUrl)
        assertTrue(r.notes.contains("Feature: works & ok"))
        assertFalse(r.notes.contains("<h1>"))
        assertNull(r.apkSha256)
    }
}
