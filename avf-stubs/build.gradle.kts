// Hand-written signatures of the @SystemApi android.system.virtualmachine classes that backend-avf calls.
// Consumed with compileOnly; never packaged. Bodies throw. backend-avf/src/androidTest/AvfLinkageTest verifies them on a device.
import java.util.Properties

plugins { `java-library` }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

val sdkDir: String = run {
    val lp = rootProject.file("local.properties")
    val fromProps = if (lp.exists()) Properties().also { pr -> lp.inputStream().use { pr.load(it) } }.getProperty("sdk.dir") else null
    fromProps ?: System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: error("Android SDK not found: set sdk.dir in local.properties or ANDROID_HOME")
}
val platform = libs.versions.compileSdk.get() + "." + libs.versions.compileSdkMinor.get()

dependencies {
    compileOnly(files("$sdkDir/platforms/android-$platform/android.jar"))
}
