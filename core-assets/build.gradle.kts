import com.android.build.api.variant.LibraryAndroidComponentsExtension
import java.util.Base64

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.appbuntu.assets"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

/**
 * Bundles every `the .pub files in keys/` (minisign public keys, see keys/README.md) into the library's Java resources as
 * `dev/appbuntu/assets/trusted-keys.txt`, which `TrustedKeys.load()` reads at runtime. Adding or rotating a key is
 * therefore a one-file change in keys/. A build with no key prints a warning: such an APK rejects every image.
 */
abstract class GenerateTrustedKeys : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val keyFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile.resolve("dev/appbuntu/assets/trusted-keys.txt")
        out.parentFile.mkdirs()
        val keys = keyFiles.files.filter { it.isFile && it.name.endsWith(".pub") }.sortedBy { it.name }
        val sb = StringBuilder("# generated from the .pub files in keys/ by :core-assets:generateTrustedKeys; do not edit\n")
        for (f in keys) {
            val line = f.readLines().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("untrusted comment") }
                ?: throw GradleException("${f.name}: no key line found")
            val raw = Base64.getDecoder().decode(line)
            if (raw.size != 42 || raw[0] != 'E'.code.toByte() || raw[1] != 'd'.code.toByte())
                throw GradleException("${f.name} is not an Ed25519 minisign public key (generate with: minisign -G -E; see keys/README.md)")
            sb.append("# ").append(f.name).append('\n').append(line).append('\n')
        }
        out.writeText(sb.toString())
        if (keys.isEmpty()) logger.warn("WARNING: no the .pub files in keys/ found; this build has no trusted image-signing key and will reject every image (keys/README.md)")
        else logger.lifecycle("trusted image-signing keys: ${keys.joinToString { it.name }}")
    }
}

val keysDir = rootProject.layout.projectDirectory.dir("keys")

extensions.configure<LibraryAndroidComponentsExtension>("androidComponents") {
    onVariants { variant ->
        val task = tasks.register<GenerateTrustedKeys>("generate${variant.name.replaceFirstChar { it.uppercase() }}TrustedKeys") {
            keyFiles.from(keysDir.asFileTree.matching { include("*.pub") })
            outputDir.set(layout.buildDirectory.dir("generated/trustedKeys/${variant.name}"))
        }
        variant.sources.resources?.addGeneratedSourceDirectory(task, GenerateTrustedKeys::outputDir)
    }
}

dependencies {
    api(project(":core-runtime"))
    implementation(libs.okhttp)
    implementation(libs.commons.compress)
    implementation(libs.zstd.jni) { artifact { type = "aar" } } // the plain .aar is the Android build
    implementation(libs.bcprov)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
