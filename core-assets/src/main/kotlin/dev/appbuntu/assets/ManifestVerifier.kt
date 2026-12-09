package dev.appbuntu.assets

/**
 * Decides whether a downloaded `latest.json` or `*.manifest.json` may be trusted: it must come with a minisign
 * signature made by one of [trustedKeys]. Every failure is a [Minisign.VerificationException] whose message is meant
 * for the Download screen, so it says what is wrong and what would fix it.
 *
 * [allowSkip] is true only in debug builds (wired from `BuildConfig.DEBUG` in the app); release builds verify
 * unconditionally, whatever the "skip signature check" setting says.
 */
class ManifestVerifier(val trustedKeys: List<Minisign.PublicKey> = TrustedKeys.load(), val allowSkip: Boolean = false) {

    /** True when verification is to be skipped for this download: requested by the setting and permitted by the build. */
    fun skips(settingSkip: Boolean): Boolean = settingSkip && allowSkip

    /**
     * @param what file name for messages, e.g. "latest.json"
     * @param signature the `.minisig` text, or null when it could not be found next to the file
     */
    fun verify(what: String, message: ByteArray, signature: String?) {
        if (signature.isNullOrBlank()) throw Minisign.VerificationException(
            "$what is not signed: no $what.minisig was published next to it. " +
                "This build only installs images signed with the appbuntu release key."
        )
        if (trustedKeys.isEmpty()) throw Minisign.VerificationException(
            "this build has no trusted signing key (the .pub files in keys/ was missing when it was built), so $what cannot be verified"
        )
        try {
            Minisign.verify(message, signature, trustedKeys)
        } catch (e: Minisign.VerificationException) {
            throw Minisign.VerificationException("$what failed signature verification: ${e.message}")
        } catch (e: IllegalArgumentException) { // malformed base64
            throw Minisign.VerificationException("$what.minisig is not a valid minisign signature: ${e.message}")
        }
    }
}
