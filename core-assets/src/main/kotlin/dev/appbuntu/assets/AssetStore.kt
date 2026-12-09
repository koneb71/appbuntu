package dev.appbuntu.assets

import dev.appbuntu.runtime.BackendId
import dev.appbuntu.runtime.ImageStore
import dev.appbuntu.runtime.InstalledImage
import dev.appbuntu.runtime.SettingsStore
import dev.appbuntu.runtime.log.RuntimeLog
import dev.appbuntu.runtime.storage.AppPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File

enum class InstallPhase { Idle, Manifest, Downloading, Verifying, Installing, Done, Failed }

data class InstallProgress(
    val phase: InstallPhase = InstallPhase.Idle,
    val detail: String = "",
    val fraction: Float? = null,
    val manifestUrl: String? = null,
)

/**
 * Finds, downloads, verifies and installs guest images; remembers what is installed.
 *
 * @param allowSkipSignature pass `BuildConfig.DEBUG`: only debug builds may honour the "skip signature check"
 *   setting; release builds verify every index and manifest against the keys bundled from the .pub files in keys/.
 * @param appVersionCode compared with an artifact's `min_app_version`, so an old app never installs an image whose
 *   guest contract it does not speak.
 * @param isMetered asked when "Download over Wi-Fi only" is on; true means the active network is metered.
 */
class AssetStore(
    private val paths: AppPaths,
    private val log: RuntimeLog,
    private val downloader: Downloader = Downloader(),
    allowSkipSignature: Boolean = false,
    private val appVersionCode: Int = Int.MAX_VALUE,
    private val isMetered: () -> Boolean = { false },
) : ImageStore {
    /** One install at a time: two would extract into the same rootfs.tmp. */
    private val installing = Mutex()
    private val _progress = MutableStateFlow(InstallProgress())
    val progress: StateFlow<InstallProgress> = _progress

    /** Checks `latest.json` and per-artifact manifests; replaceable in tests. Keys come from [TrustedKeys]. */
    var verifier: ManifestVerifier = ManifestVerifier(allowSkip = allowSkipSignature)

    override fun installed(backend: BackendId): InstalledImage? {
        val rec = readInstalled().images[backend.name] ?: return null
        // The record is only trusted if the payload is still there.
        val present = when (backend) {
            BackendId.PROOT -> File(paths.prootRootfs, "usr/lib/appbuntu/proot/start.sh").isFile
            BackendId.AVF -> paths.avfRootImg.isFile && paths.avfKernel.isFile
        }
        return if (present) InstalledImage(rec.id, backend, rec.version, rec.sha256, rec.installedAtMs) else null
    }

    suspend fun downloadAndInstall(backend: BackendId, settingsStore: SettingsStore): Boolean = withContext(Dispatchers.IO) {
        if (!installing.tryLock()) { log.append("assets", "install ignored: another one is in progress"); return@withContext false }
        try { downloadAndInstallLocked(backend, settingsStore) } finally { installing.unlock() }
    }

    private suspend fun downloadAndInstallLocked(backend: BackendId, settingsStore: SettingsStore): Boolean {
        val settings = settingsStore.settings.first()
        val manifestUrl = settings.manifestUrl.trim()
        try {
            set(InstallPhase.Manifest, "fetching $manifestUrl", manifestUrl = manifestUrl)
            val indexBytes = downloader.fetchBytes(manifestUrl)
            val skipSig = verifier.skips(settings.skipSignatureCheck)
            if (skipSig) {
                log.append("assets", "WARNING: signature check skipped by setting (debug build)")
            } else {
                if (settings.skipSignatureCheck) log.append("assets", "\"skip signature check\" is set but this is a release build: verifying anyway")
                set(InstallPhase.Manifest, "verifying latest.json signature", manifestUrl = manifestUrl)
                verifier.verify("latest.json", indexBytes, downloader.fetchTextOrNull("$manifestUrl.minisig"))
            }
            val indexText = String(indexBytes, Charsets.UTF_8)
            val index = assetJson.decodeFromString(LatestIndex.serializer(), indexText)
            val channel = index.channels["stable"] ?: error("latest.json has no stable channel")
            val key = backend.name.lowercase()
            val artifact = channel.artifacts[key] ?: error("no $key artifact in channel ${channel.version}")
            val url = resolve(manifestUrl, artifact.url)
            log.append("assets", "image ${channel.version} for $key: $url (${artifact.size} bytes)")
            if (artifact.minAppVersion > appVersionCode) error(
                "image ${channel.version} needs a newer appbuntu (version code ${artifact.minAppVersion}, this is $appVersionCode); update the app first"
            )
            if (!skipSig && artifact.manifestUrl != null) verifyArtifactManifest(manifestUrl, artifact)
            if (settings.wifiOnly && !isLoopback(url) && isMetered()) error(
                "\"Download over Wi-Fi only\" is on and this connection is metered (${artifact.size shr 20} MB). Connect to Wi-Fi or turn the setting off in Settings."
            )

            // Named after the content, so a partial download of an older image can never be resumed into this one.
            paths.downloads.mkdirs()
            val part = File(paths.downloads, artifact.sha256.take(16) + "-" + artifact.fileName + ".part")
            paths.downloads.listFiles()?.filter { it != part }?.forEach { it.delete() }
            // The archive, the unpacked tree (about four times the archive) and, during an update, the old tree
            // exist side by side for a moment. Fail now rather than half-way through extraction.
            val needed = (artifact.size - part.length()).coerceAtLeast(0) + artifact.size * 4
            val free = paths.files.usableSpace
            if (free in 1 until needed) error("not enough free storage: about ${needed shr 20} MB needed, ${free shr 20} MB available")
            set(InstallPhase.Downloading, "0 MB of ${artifact.size shr 20} MB", 0f)
            downloader.download(url, part, artifact.size) { p ->
                set(InstallPhase.Downloading, "${p.bytes shr 20} MB of ${p.total shr 20} MB" + if (p.bytesPerSec > 0) "  (${p.bytesPerSec shr 20} MB/s)" else "",
                    if (p.total > 0) p.bytes.toFloat() / p.total else null)
            }

            set(InstallPhase.Verifying, "sha256", null)
            val sum = Downloader.sha256(part) { done -> set(InstallPhase.Verifying, "sha256 ${done shr 20} MB", done.toFloat() / maxOf(1L, artifact.size)) }
            if (!sum.equals(artifact.sha256, ignoreCase = true)) {
                part.delete()
                error("sha256 mismatch: expected ${artifact.sha256}, got $sum")
            }

            when (backend) {
                BackendId.PROOT -> installProotRootfs(part)
                BackendId.AVF -> error("AVF image install arrives in milestone M4")
            }
            part.delete()
            writeInstalled(backend, InstalledRecord(backend.name, artifact.fileName, channel.version, artifact.sha256, System.currentTimeMillis()))
            set(InstallPhase.Done, "${channel.version} (${artifact.ubuntu.ifEmpty { "Ubuntu" }})", 1f)
            log.append("assets", "installed ${artifact.fileName} version ${channel.version}")
            return true
        } catch (e: CancellationException) {
            set(InstallPhase.Failed, "cancelled", null)
            throw e
        } catch (e: Exception) {
            log.append("assets", "install failed: $e")
            set(InstallPhase.Failed, e.message ?: e.toString(), null)
            return false
        }
    }

    private fun isLoopback(url: String): Boolean =
        runCatching { java.net.URI(url).host }.getOrNull().let { it == "127.0.0.1" || it == "localhost" || it == "[::1]" }

    /** The per-artifact `*.manifest.json` is signed too; its sha256 must agree with the (signed) index. */
    private suspend fun verifyArtifactManifest(indexUrl: String, artifact: Artifact) {
        val mUrl = resolve(indexUrl, artifact.manifestUrl!!)
        val sigUrl = resolve(indexUrl, artifact.manifestSigUrl ?: (artifact.manifestUrl + ".minisig"))
        val name = mUrl.substringAfterLast('/')
        set(InstallPhase.Manifest, "verifying $name signature")
        val text = downloader.fetchText(mUrl)
        verifier.verify(name, text.toByteArray(), downloader.fetchTextOrNull(sigUrl))
        val manifest = assetJson.decodeFromString(ArtifactManifest.serializer(), text)
        val entry = manifest.files.firstOrNull { it.name == artifact.fileName } ?: manifest.files.firstOrNull()
            ?: error("$name lists no files")
        if (!entry.sha256.equals(artifact.sha256, ignoreCase = true)) error("$name sha256 ${entry.sha256} disagrees with latest.json ${artifact.sha256}")
        if (entry.size != artifact.size) error("$name size ${entry.size} disagrees with latest.json ${artifact.size}")
    }

    private fun installProotRootfs(archive: File) {
        val tmp = File(paths.proot, "rootfs.tmp")
        TarExtractor.deleteTree(tmp)
        set(InstallPhase.Installing, "extracting", null)
        val n = TarExtractor.extractTarZst(archive, tmp) { entries, bytes -> set(InstallPhase.Installing, "$entries files, ${bytes shr 20} MB", null) }
        log.append("assets", "extracted $n entries")
        // Swap in atomically; the old rootfs (if any) goes away only after the new one is complete.
        val old = File(paths.proot, "rootfs.old")
        TarExtractor.deleteTree(old)
        if (paths.prootRootfs.exists() && !paths.prootRootfs.renameTo(old)) error("could not move the old rootfs aside")
        if (!tmp.renameTo(paths.prootRootfs)) error("could not move the new rootfs into place")
        TarExtractor.deleteTree(old)
    }

    fun readInstalled(): InstalledFile = runCatching {
        if (paths.installedJson.isFile) assetJson.decodeFromString(InstalledFile.serializer(), paths.installedJson.readText()) else InstalledFile()
    }.getOrDefault(InstalledFile())

    private fun writeInstalled(backend: BackendId, rec: InstalledRecord) {
        val cur = readInstalled()
        paths.installedJson.writeText(assetJson.encodeToString(InstalledFile.serializer(), InstalledFile(cur.images + (backend.name to rec))))
    }

    private fun set(phase: InstallPhase, detail: String, fraction: Float? = _progress.value.fraction, manifestUrl: String? = _progress.value.manifestUrl) {
        _progress.value = InstallProgress(phase, detail, fraction, manifestUrl)
    }

    private fun resolve(base: String, url: String): String =
        if (url.startsWith("http://") || url.startsWith("https://")) url else base.substringBeforeLast('/') + "/" + url

    companion object {
        /** minisign public keys (the base64 line of each the .pub files in keys/), bundled at build time; see [TrustedKeys]. */
        val TRUSTED_PUBLIC_KEYS: List<String> get() = TrustedKeys.lines()
    }
}
