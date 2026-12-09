package dev.appbuntu.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * src/test/resources/latest/latest.json was written by `tools/release/make-latest-json.py` (--base-url form) over two
 * dummy tarballs and signed with the test key, then copied here. Regenerate it when the script's output format changes.
 */
class LatestIndexTest {
    private fun text(name: String) = checkNotNull(javaClass.getResourceAsStream(name)) { "missing $name" }.use { it.readBytes() }
    private val base = "https://github.com/appbuntu/appbuntu/releases/download/images-v2026.12.09"
    private val pub = Minisign.PublicKey.parse(text("/minisign/test-key.pub").toString(Charsets.UTF_8))

    @Test fun scriptOutputParsesAndCarriesSignatureUrls() {
        val index = assetJson.decodeFromString(LatestIndex.serializer(), text("/latest/latest.json").toString(Charsets.UTF_8))
        assertEquals(1, index.schema)
        assertTrue(index.generated.isNotEmpty())
        val stable = index.channels["stable"] ?: error("no stable channel")
        assertEquals("2026.12.09", stable.version)
        assertEquals(setOf("proot", "avf"), stable.artifacts.keys)
        val proot = stable.artifacts.getValue("proot")
        assertEquals("$base/appbuntu-proot-ubuntu-24.04-arm64.tar.zst", proot.url)
        assertEquals("appbuntu-proot-ubuntu-24.04-arm64.tar.zst", proot.fileName)
        assertEquals("24.04", proot.ubuntu)
        assertEquals("tar.zst", proot.format)
        assertEquals(1000L, proot.size)
        assertEquals(64, proot.sha256.length)
        assertEquals(1, proot.minAppVersion)
        assertEquals("$base/appbuntu-proot-ubuntu-24.04-arm64.tar.zst.manifest.json", proot.manifestUrl)
        assertEquals(proot.manifestUrl + ".minisig", proot.manifestSigUrl)
    }

    @Test fun signedIndexAndManifestVerifyAndAgree() {
        val verifier = ManifestVerifier(listOf(pub))
        val indexBytes = text("/latest/latest.json")
        verifier.verify("latest.json", indexBytes, text("/latest/latest.json.minisig").toString(Charsets.UTF_8))
        val proot = assetJson.decodeFromString(LatestIndex.serializer(), indexBytes.toString(Charsets.UTF_8)).channels.getValue("stable").artifacts.getValue("proot")
        val mName = "appbuntu-proot-ubuntu-24.04-arm64.tar.zst.manifest.json"
        val mBytes = text("/latest/$mName")
        verifier.verify(mName, mBytes, text("/latest/$mName.minisig").toString(Charsets.UTF_8))
        val manifest = assetJson.decodeFromString(ArtifactManifest.serializer(), mBytes.toString(Charsets.UTF_8))
        assertEquals("proot", manifest.backend)
        val file = manifest.files.single()
        assertEquals(proot.fileName, file.name)
        assertEquals(proot.sha256, file.sha256)
        assertEquals(proot.size, file.size)
    }

    @Test fun relativeUrlsFromTheDevLoopStillParse() {
        val dev = """{"schema":1,"generated":"x","channels":{"stable":{"version":"dev","artifacts":{"proot":{"ubuntu":"24.04","url":"appbuntu-proot-ubuntu-24.04-arm64.tar.zst","size":5,"sha256":"ab","format":"tar.zst","min_app_version":1,"manifest_url":"a.manifest.json","manifest_sig_url":"a.manifest.json.minisig"}}}}}"""
        val proot = assetJson.decodeFromString(LatestIndex.serializer(), dev).channels.getValue("stable").artifacts.getValue("proot")
        assertEquals("appbuntu-proot-ubuntu-24.04-arm64.tar.zst", proot.fileName)
        assertEquals("a.manifest.json.minisig", proot.manifestSigUrl)
    }
}
