package dev.appbuntu.assets

import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64

class MinisignTest {
    private val gen = Ed25519KeyPairGenerator().apply { init(Ed25519KeyGenerationParameters(SecureRandom())) }
    private val pair = gen.generateKeyPair()
    private val priv = pair.private as Ed25519PrivateKeyParameters
    private val pub = pair.public as Ed25519PublicKeyParameters
    private val keyId = ByteArray(8) { (it * 7).toByte() }

    private fun sign(msg: ByteArray): ByteArray { val s = Ed25519Signer(); s.init(true, priv); s.update(msg, 0, msg.size); return s.generateSignature() }
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    private fun pubFile() = "untrusted comment: test key\n" + b64("Ed".toByteArray() + keyId + pub.encoded) + "\n"

    private fun sigFile(message: ByteArray, prehashed: Boolean, trusted: String = "timestamp:1 file:x"): String {
        val sig = sign(if (prehashed) Minisign.blake2b512(message) else message)
        val global = sign(sig + trusted.toByteArray())
        return "untrusted comment: sig\n" + b64((if (prehashed) "ED" else "Ed").toByteArray() + keyId + sig) + "\ntrusted comment: $trusted\n" + b64(global) + "\n"
    }

    @Test fun verifiesPrehashedSignature() {
        val msg = "hello".toByteArray()
        Minisign.verify(msg, sigFile(msg, prehashed = true), listOf(Minisign.PublicKey.parse(pubFile())))
    }

    @Test fun verifiesLegacySignature() {
        val msg = "hello".toByteArray()
        Minisign.verify(msg, sigFile(msg, prehashed = false), listOf(Minisign.PublicKey.parse(pubFile())))
    }

    @Test fun rejectsTamperedMessage() {
        val sig = sigFile("hello".toByteArray(), prehashed = true)
        assertThrows(Minisign.VerificationException::class.java) { Minisign.verify("hellp".toByteArray(), sig, listOf(Minisign.PublicKey.parse(pubFile()))) }
    }

    @Test fun rejectsUnknownKey() {
        val sig = sigFile("hello".toByteArray(), prehashed = true)
        assertThrows(Minisign.VerificationException::class.java) { Minisign.verify("hello".toByteArray(), sig, emptyList()) }
    }

    @Test fun rejectsTamperedTrustedComment() {
        val msg = "hello".toByteArray()
        val tampered = sigFile(msg, prehashed = true).replace("trusted comment: timestamp:1", "trusted comment: timestamp:2")
        assertThrows(Minisign.VerificationException::class.java) { Minisign.verify(msg, tampered, listOf(Minisign.PublicKey.parse(pubFile()))) }
    }
}
