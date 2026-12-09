package dev.appbuntu.runtime

/** What core-assets knows about the installed guest image; core-runtime only needs the summary. */
data class InstalledImage(val id: String, val backend: BackendId, val version: String, val sha256: String, val installedAtMs: Long)

interface ImageStore {
    fun installed(backend: BackendId): InstalledImage?
}
