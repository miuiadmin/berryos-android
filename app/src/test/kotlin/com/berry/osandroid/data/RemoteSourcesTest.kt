package com.berry.osandroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSourcesTest {
    @Test
    fun parsesGitHubReleasesAndSkipsNonImages() {
        val json = """
        [
          {
            "tag_name": "v0.2.1-beta.23",
            "name": "BerryOS 0.2.1-beta.23",
            "draft": false,
            "published_at": "2026-12-31T21:00:00Z",
            "assets": [
              {"name": "berryos-0.2.1-beta.23-core-x86_64.data.img", "size": 8396800, "browser_download_url": "https://example.test/data.img"},
              {"name": "berryos-0.2.1-beta.23-desktop-arm64.img", "size": 118489088, "browser_download_url": "https://example.test/desktop.img", "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"},
              {"name": "berryos-0.2.1-beta.23-core-preview-x86_64.img", "size": 59768832, "browser_download_url": "https://example.test/preview.img"},
              {"name": "berryos-0.2.1-beta.23-core-arm64.img", "size": 84934656, "browser_download_url": "https://example.test/core.img"},
              {"name": "berryos-0.2.1-beta.23-core-x86_64.sha256", "size": 744, "browser_download_url": "https://example.test/x.sha256"},
              {"name": "berryos-0.2.1-beta.23-core-x86_64.manifest.txt", "size": 640, "browser_download_url": "https://example.test/m.txt"},
              {"name": "berryos-0.2.1-beta.23-diagnostics-x86_64.img", "size": 1048576, "browser_download_url": "https://example.test/diag.img"}
            ]
          },
          {
            "tag_name": "v0.2.1-beta.23-draft",
            "draft": true,
            "assets": [
              {"name": "berryos-draft-core-arm64.img", "size": 1, "browser_download_url": "https://example.test/x.img"}
            ]
          }
        ]
        """.trimIndent()
        val rels = ReleaseParsers.fromGitHub(json)
        assertEquals(1, rels.size)
        val rel = rels[0]
        assertEquals("v0.2.1-beta.23", rel.tag)
        assertEquals(4, rel.images.size)
        assertEquals("berryos-0.2.1-beta.23-desktop-arm64.img", rel.images[0].fileName)
        assertEquals("desktop", rel.images[0].edition)
        assertEquals("arm64", rel.images[0].abi)
        assertEquals("sha256:" + "a".repeat(64).replace("sha256:", ""), "sha256:" + rel.images[0].sha256)
        assertEquals("core", rel.images[1].edition)
        assertEquals("arm64", rel.images[1].abi)
        assertEquals("preview", rel.images[2].edition)
        assertEquals("x86_64", rel.images[2].abi)
        assertEquals("diagnostics", rel.images[3].edition)
        assertTrue(rel.images.none { it.fileName.contains(".data.img") })
        assertTrue(rel.images.none { it.fileName.endsWith(".sha256") })
    }

    @Test
    fun parsesGitLabReleaseLinks() {
        val json = """
        [
          {
            "tag_name": "v0.2.1-beta.23",
            "name": "BerryOS 0.2.1-beta.23",
            "released_at": "2026-12-31T21:00:00Z",
            "assets": {
              "links": [
                {"name": "berryos-0.2.1-beta.23-core-arm64.img", "url": "https://gitlab.com/x/y/-/releases/v0.2.1-beta.23/downloads/berryos-0.2.1-beta.23-core-arm64.img", "direct_asset_url": "https://gitlab.com/x/y/-/releases/v0.2.1-beta.23/downloads/berryos-0.2.1-beta.23-core-arm64.img"},
                {"name": "notes.txt", "url": "https://gitlab.com/x/y/-/releases/v0.2.1-beta.23/downloads/notes.txt"},
                {"name": "berryos-0.2.1-beta.23-core-x86_64.data.img", "url": "https://gitlab.com/x/y/-/releases/v0.2.1-beta.23/downloads/data.img"}
              ]
            }
          }
        ]
        """.trimIndent()
        val rels = ReleaseParsers.fromGitLab(json)
        assertEquals(1, rels.size)
        assertEquals(1, rels[0].images.size)
        val img = rels[0].images[0]
        assertEquals("gitlab", img.source)
        assertEquals("arm64", img.abi)
        assertEquals("core", img.edition)
        assertTrue(img.url.contains("core-arm64.img"))
    }

    @Test
    fun normalizesGitLabProjectInput() {
        assertEquals("group/project", ReleaseParsers.normalizeGitLabProject("group/project"))
        assertEquals("group/sub/project", ReleaseParsers.normalizeGitLabProject("https://gitlab.com/group/sub/project.git"))
        assertEquals("group/project", ReleaseParsers.normalizeGitLabProject("https://gitlab.com/group/project/-/releases"))
        assertEquals("group/project", ReleaseParsers.normalizeGitLabProject(" https://gitlab.com/group/project/-/releases/v1?x=1 "))
        assertEquals("", ReleaseParsers.normalizeGitLabProject("   "))
    }

    @Test
    fun imageAssetFilterAndAbi() {
        assertTrue(ReleaseParsers.isImageAsset("berryos-0.2.1-beta.23-core-arm64.img"))
        assertFalse(ReleaseParsers.isImageAsset("berryos-0.2.1-beta.23-core-x86_64.data.img"))
        assertFalse(ReleaseParsers.isImageAsset("berryos-0.2.1-beta.23-core-arm64.img.sha256"))
        assertEquals("x86_64", ReleaseParsers.abiOf("x86_64"))
        assertEquals("arm64", ReleaseParsers.abiOf("aarch64"))
    }
}
