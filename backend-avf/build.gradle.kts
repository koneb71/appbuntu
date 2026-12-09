plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)

}

android {
    namespace = "dev.appbuntu.backend.avf"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro", "proguard-rules.pro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

dependencies {
    api(project(":core-runtime"))
    compileOnly(project(":avf-stubs"))
    implementation(libs.hiddenapibypass)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Guard: only classes under dev/appbuntu/backend/avf/impl/ may reference the hidden AVF API. Anything else would be
// linked (and crash) on devices without AVF. Scans the compiled classes with javap-free string search.
val verifyAvfIsolation by tasks.registering {
    group = "verification"
    description = "Fails if a class outside backend/avf/impl references android.system.virtualmachine"
    dependsOn("compileDebugKotlin", "compileDebugJavaWithJavac")
    outputs.upToDateWhen { false }
    val buildDir = layout.buildDirectory
    val classRef = Regex("android/system/virtualmachine/[A-Z][A-Za-z0-9$]*")
    doLast {
        val offenders = ArrayList<String>()
        var scanned = 0
        buildDir.get().asFile.walkTopDown()
            .filter { it.isFile && it.extension == "class" && it.path.contains("/debug/") && !it.path.contains("UnitTest") && !it.path.contains("AndroidTest") }
            .forEach { f ->
                scanned++
                val rel = f.path.substringAfter("/dev/appbuntu/", "")
                if (rel.startsWith("backend/avf/impl/")) return@forEach
                // A class reference looks like `android/system/virtualmachine/VirtualMachineManager` in the constant pool.
                // The probe's exemption prefix string ends in "/" and is allowed.
                if (classRef.containsMatchIn(String(f.readBytes(), Charsets.ISO_8859_1))) offenders += f.path.substringAfterLast("/debug/")
            }
        if (scanned == 0) throw GradleException("verifyAvfIsolation scanned no classes; check the build layout")
        if (offenders.isNotEmpty()) throw GradleException("Hidden AVF API referenced outside impl/: $offenders")
        println("verifyAvfIsolation: ok ($scanned classes scanned)")
    }
}
