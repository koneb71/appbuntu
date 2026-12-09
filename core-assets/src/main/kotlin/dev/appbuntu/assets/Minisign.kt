package dev.appbuntu.assets

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.util.Base64

/**
 * Verifies minisign signatures (https://jedisct1.github.io/minisign/).
 * Public key: base64("Ed" + 8-byte key id + 32-byte Ed25519 key). Signature file: line 2 = base64(alg + key id + 64-byte
 * signature) where alg "ED" means the signature is over BLAKE2b-512(message); line 4 signs (signature + trusted comment).
 */
object Minisign {
    class VerificationException(msg: String) : Exception(msg)

    data class PublicKey(val keyId: ByteArray, val key: ByteArray) {
        companion object {
            fun parse(text: String): PublicKey {
                val line = text.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("untrusted comment") }
                    ?: throw VerificationException("empty public key")
                val raw = Base64.getDecoder().decode(line)
                if (raw.size != 42 || raw[0] != 'E'.code.toByte() || raw[1] != 'd'.code.toByte()) throw VerificationException("not a minisign Ed25519 public key")
                return PublicKey(raw.copyOfRange(2, 10), raw.copyOfRange(10, 42))
            }
        }
    }

    fun verify(message: ByteArray, signatureFile: String, trusted: List<PublicKey>) {
        val lines = signatureFile.lines().map { it.trim() }
        if (lines.size < 4) throw VerificationException("truncated signature file")
        val sig = Base64.getDecoder().decode(lines[1])
        if (sig.size != 74) throw VerificationException("bad signature length")
        val alg = String(sig, 0, 2, Charsets.US_ASCII)
        val keyId = sig.copyOfRange(2, 10)
        val signature = sig.copyOfRange(10, 74)
        val trustedComment = lines[2].removePrefix("trusted comment:").trim()
        val globalSig = Base64.getDecoder().decode(lines[3])
        val pk = trusted.firstOrNull { it.keyId.contentEquals(keyId) } ?: throw VerificationException("signature made with an unknown key")

        val signed = when (alg) {
            "ED" -> blake2b512(message)
            "Ed" -> message
            else -> throw VerificationException("unknown signature algorithm $alg")
        }
        if (!ed25519Verify(pk.key, signed, signature)) throw VerificationException("signature does not match")
        if (!ed25519Verify(pk.key, signature + trustedComment.toByteArray(), globalSig)) throw VerificationException("trusted comment signature does not match")
    }

    fun blake2b512(data: ByteArray): ByteArray {
        val d = Blake2bDigest(512); d.update(data, 0, data.size)
        return ByteArray(64).also { d.doFinal(it, 0) }
    }

    private fun ed25519Verify(pub: ByteArray, msg: ByteArray, sig: ByteArray): Boolean {
        val s = Ed25519Signer(); s.init(false, Ed25519PublicKeyParameters(pub, 0)); s.update(msg, 0, msg.size)
        return s.verifySignature(sig)
    }
}
