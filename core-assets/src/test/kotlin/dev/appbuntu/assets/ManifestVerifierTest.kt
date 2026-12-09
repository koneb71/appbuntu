package dev.appbuntu.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures under src/test/resources/minisign were produced by minisign 2.0.0 with `-G -E` (Ed25519); the secret key is not in the repo. */
class ManifestVerifierTest {
    private fun res(name: String): ByteArray = checkNotNull(javaClass.getResourceAsStream(name)) { "missing test resource $name" }.use { it.readBytes() }
    private val pub = Minisign.PublicKey.parse(res("/minisign/test-key.pub").toString(Charsets.UTF_8))
    private val message = res("/minisign/message.txt")
    private val signature = res("/minisign/message.txt.minisig").toString(Charsets.UTF_8)

    @Test fun verifiesRealMinisignOutput() {
        ManifestVerifier(listOf(pub)).verify("message.txt", message, signature)
    }

    @Test fun rejectsUnsignedWithClearMessage() {
        val e = assertThrows(Minisign.VerificationException::class.java) { ManifestVerifier(listOf(pub)).verify("latest.json", message, null) }
        assertTrue(e.message, e.message!!.contains("latest.json is not signed") && e.message!!.contains("latest.json.minisig"))
    }

    @Test fun rejectsWhenBuildHasNoKeys() {
        val e = assertThrows(Minisign.VerificationException::class.java) { ManifestVerifier(emptyList()).verify("latest.json", message, signature) }
        assertTrue(e.message, e.message!!.contains("no trusted signing key"))
    }

    @Test fun rejectsTamperedMessage() {
        val tampered = message.copyOf().also { it[0] = (it[0] + 1).toByte() }
        val e = assertThrows(Minisign.VerificationException::class.java) { ManifestVerifier(listOf(pub)).verify("latest.json", tampered, signature) }
        assertTrue(e.message, e.message!!.startsWith("latest.json failed signature verification"))
    }

    @Test fun rejectsGarbageSignatureFile() {
        assertThrows(Minisign.VerificationException::class.java) { ManifestVerifier(listOf(pub)).verify("latest.json", message, "not a signature") }
    }

    @Test fun skipOnlyWhenBuildAllowsIt() {
        assertTrue(ManifestVerifier(listOf(pub), allowSkip = true).skips(true))
        assertFalse(ManifestVerifier(listOf(pub), allowSkip = true).skips(false))
        assertFalse("release builds must verify unconditionally", ManifestVerifier(listOf(pub), allowSkip = false).skips(true))
    }

    @Test fun bundledKeyResourceIsGeneratedAtBuildTime() {
        // :core-assets:generate<Variant>TrustedKeys writes this from the .pub files in keys/; an absent resource means the wiring broke.
        assertNotNull("trusted-keys.txt resource missing", TrustedKeys::class.java.getResourceAsStream(TrustedKeys.RESOURCE))
        val keys = TrustedKeys.load() // throws if a committed .pub is not an Ed25519 minisign key
        assertEquals(TrustedKeys.lines().size, keys.size)
        assertEquals(keys.size, AssetStore.TRUSTED_PUBLIC_KEYS.size)
    }
}
