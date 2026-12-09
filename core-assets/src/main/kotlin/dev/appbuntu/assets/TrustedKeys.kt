package dev.appbuntu.assets

/**
 * The minisign public keys this build trusts. They come from `the .pub files in keys/` in the repository, bundled at build time by
 * the `generate<Variant>TrustedKeys` task in core-assets into the Java resource `dev/appbuntu/assets/trusted-keys.txt`
 * (one base64 key line per `.pub`, `#` comments). See keys/README.md for generation, backup and rotation.
 */
object TrustedKeys {
    const val RESOURCE = "/dev/appbuntu/assets/trusted-keys.txt"

    /** Raw base64 key lines, in file-name order. Empty when the repository had no `the .pub files in keys/` at build time. */
    fun lines(): List<String> {
        val text = TrustedKeys::class.java.getResourceAsStream(RESOURCE)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return emptyList()
        return text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    }

    fun load(): List<Minisign.PublicKey> = lines().map { Minisign.PublicKey.parse(it) }
}
