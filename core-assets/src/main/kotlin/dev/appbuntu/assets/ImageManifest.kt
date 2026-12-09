package dev.appbuntu.assets

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `latest.json` published with every stable image release. */
@Serializable
data class LatestIndex(val schema: Int = 1, val generated: String = "", val channels: Map<String, Channel> = emptyMap())

@Serializable
data class Channel(val version: String, val artifacts: Map<String, Artifact> = emptyMap())

@Serializable
data class Artifact(
    val ubuntu: String = "",
    val url: String,
    val size: Long,
    val sha256: String,
    @SerialName("manifest_url") val manifestUrl: String? = null,
    @SerialName("manifest_sig_url") val manifestSigUrl: String? = null,
    @SerialName("min_app_version") val minAppVersion: Int = 0,
    val format: String = "tar.zst",
) {
    val fileName: String get() = url.substringAfterLast('/').substringBefore('?')
}

/** `<artifact>.manifest.json`, written by images/scripts/manifest.py and signed next to the artifact. */
@Serializable
data class ArtifactManifest(
    val schema: Int = 1,
    val backend: String = "",
    val version: String = "",
    val ubuntu: String = "",
    val files: List<ManifestFile> = emptyList(),
    val entrypoint: String? = null,
)

@Serializable
data class ManifestFile(val name: String, val size: Long, val sha256: String)

/** `installed.json` in filesDir. */
@Serializable
data class InstalledRecord(val backend: String, val id: String, val version: String, val sha256: String, val installedAtMs: Long)

@Serializable
data class InstalledFile(val images: Map<String, InstalledRecord> = emptyMap())

val assetJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
