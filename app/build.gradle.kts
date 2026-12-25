import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.util.Collections
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21"
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}

val versionPropertiesFile = rootProject.file("version.properties")
require(versionPropertiesFile.isFile) { "version.properties wajib ada di root repository" }
val versionProperties = Properties().apply {
    versionPropertiesFile.inputStream().use { load(it) }
}
val appVersionCode = versionProperties.getProperty("VERSION_CODE")?.trim()?.toIntOrNull()
    ?: error("VERSION_CODE di version.properties wajib berupa bilangan bulat positif")
require(appVersionCode > 0) { "VERSION_CODE harus lebih besar dari 0" }
val appVersionName = versionProperties.getProperty("VERSION_NAME")?.trim()
    ?: error("VERSION_NAME wajib diisi di version.properties")
require(Regex("^\\d+\\.\\d+\\.\\d+$").matches(appVersionName)) {
    "VERSION_NAME di version.properties wajib memakai format SemVer X.Y.Z (ditemukan: '$appVersionName')"
}

fun detectHostLanIp(): String? {
    return try {
        val interfacesEnumeration = NetworkInterface.getNetworkInterfaces() ?: return null
        val interfaces = Collections.list(interfacesEnumeration)
        val candidateIps = mutableListOf<String>()

        for (iface in interfaces) {
            if (iface.isLoopback || !iface.isUp || iface.isVirtual) continue
            val ifaceName = iface.name?.lowercase().orEmpty()
            if (ifaceName.startsWith("docker") ||
                ifaceName.startsWith("br-") ||
                ifaceName.startsWith("veth") ||
                ifaceName.startsWith("virbr")
            ) {
                continue
            }
            val addresses = Collections.list(iface.inetAddresses)
            for (addr in addresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ip = addr.hostAddress
                    if (!ip.isNullOrBlank()) {
                        candidateIps.add(ip)
                    }
                }
            }
        }

        candidateIps.firstOrNull { it.startsWith("192.168.") }
            ?: candidateIps.firstOrNull { it.startsWith("10.") }
            ?: candidateIps.firstOrNull { it.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*")) }
            ?: candidateIps.firstOrNull()
    } catch (_: Throwable) {
        null
    }
}

fun resolveDevelopmentBaseUrl(configured: String?): String {
    val trimmed = configured?.trim().orEmpty()
    if (trimmed.isNotEmpty() && !trimmed.equals("auto", ignoreCase = true)) {
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }
    return "http://10.0.2.2:8081/"
}

fun isValidReleaseApiBaseUrl(rawUrl: String?): Boolean {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    val parsedUrl = runCatching { URI(trimmed) }.getOrNull() ?: return false
    if (!parsedUrl.scheme.equals("https", ignoreCase = true)) return false
    if (parsedUrl.userInfo != null) return false
    val host = parsedUrl.host?.lowercase()?.trim('[', ']') ?: return false
    if (host.isBlank()) return false
    if (host == "localhost" ||
        host == "127.0.0.1" ||
        host == "::1" ||
        host == "0.0.0.0" ||
        host == "10.0.2.2" ||
        host == "10.0.3.2" ||
        host.startsWith("127.") ||
        host.startsWith("10.") ||
        host.startsWith("192.168.") ||
        host.startsWith("169.254.") ||
        host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*")) ||
        host.endsWith(".localhost") ||
        host.endsWith(".local") ||
        host.endsWith(".invalid")
    ) {
        return false
    }
    return true
}

val rawDevBaseUrl = localProperties.getProperty("DAGARA_DEV_BASE_URL")
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: providers.gradleProperty("DAGARA_DEV_BASE_URL").orNull
val resolvedDevelopmentBaseUrl = resolveDevelopmentBaseUrl(rawDevBaseUrl)
val resolvedDevLanBaseUrl = if (rawDevBaseUrl.isNullOrBlank() || rawDevBaseUrl.equals("auto", ignoreCase = true)) {
    detectHostLanIp()?.let { ip -> "http://$ip:8081/" }.orEmpty()
} else {
    ""
}

val productionBaseUrl = providers.gradleProperty("DAGARA_API_BASE_URL")
    .orElse(providers.environmentVariable("DAGARA_API_BASE_URL"))
    .orNull
    ?.trim()
val sentryDsn = providers.gradleProperty("DAGARA_SENTRY_DSN")
    .orElse(providers.environmentVariable("DAGARA_SENTRY_DSN"))
    .orNull
    ?.trim()
    .orEmpty()
val sentryEnvironment = providers.gradleProperty("DAGARA_SENTRY_ENV")
    .orElse(providers.environmentVariable("DAGARA_SENTRY_ENV"))
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: "production"

/** Kontak di halaman Bantuan; kosong = tombolnya tidak tampil. */
val supportWhatsApp = providers.gradleProperty("DAGARA_SUPPORT_WHATSAPP")
    .orElse(providers.environmentVariable("DAGARA_SUPPORT_WHATSAPP"))
    .orNull
    ?.trim()
    .orEmpty()
val supportEmail = providers.gradleProperty("DAGARA_SUPPORT_EMAIL")
    .orElse(providers.environmentVariable("DAGARA_SUPPORT_EMAIL"))
    .orNull
    ?.trim()
    .orEmpty()

fun escapeBuildConfigString(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val releaseRequested = gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }
fun isInsideDirectory(candidate: File, directory: File): Boolean {
    val candidatePath = candidate.canonicalPath
    val dirPath = directory.canonicalPath
    return candidatePath == dirPath || candidatePath.startsWith(dirPath + File.separator)
}

/**
 * Pemeriksaan isi APK rilis tanpa rahasia: `-PDAGARA_RELEASE_CHECK=true` menghasilkan APK TANPA tanda tangan
 * (tidak bisa dipasang) sehingga keystore tidak dibutuhkan. Lihat docs/RELEASE.md.
 */
val releaseCheckOnly = providers.gradleProperty("DAGARA_RELEASE_CHECK").orNull.equals("true", ignoreCase = true)
val keystorePropertiesPath = providers.gradleProperty("DAGARA_KEYSTORE_PROPERTIES")
    .orElse(providers.environmentVariable("DAGARA_KEYSTORE_PROPERTIES"))
    .orNull
    ?.trim()
    ?.takeUnless { releaseCheckOnly }

val keystorePropsFile = keystorePropertiesPath?.takeIf { it.isNotEmpty() }?.let { file(it).canonicalFile }
val keystoreProperties = Properties().apply {
    if (keystorePropsFile != null && keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
val releaseStorePathRaw = keystoreProperties.getProperty("storeFile")?.trim()
val releaseStorePassword = keystoreProperties.getProperty("storePassword")?.trim()
val releaseKeyAlias = keystoreProperties.getProperty("keyAlias")?.trim()
val releaseKeyPassword = keystoreProperties.getProperty("keyPassword")?.trim()
val resolvedReleaseStoreFile = releaseStorePathRaw?.takeIf { it.isNotEmpty() }?.let { rawPath ->
    val candidate = File(rawPath)
    if (candidate.isAbsolute) candidate.canonicalFile
    else File(keystorePropsFile?.parentFile ?: rootDir, rawPath).canonicalFile
}
val releaseSigningReady = keystorePropsFile != null &&
    keystorePropsFile.isFile &&
    !isInsideDirectory(keystorePropsFile, rootDir) &&
    resolvedReleaseStoreFile != null &&
    resolvedReleaseStoreFile.isFile &&
    !isInsideDirectory(resolvedReleaseStoreFile, rootDir) &&
    listOf(releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }

if (releaseRequested) {
    require(isValidReleaseApiBaseUrl(productionBaseUrl)) {
        "DAGARA_API_BASE_URL wajib diisi dengan URL HTTPS publik non-lokal untuk build release (contoh: -PDAGARA_API_BASE_URL=https://api.dagara.id/)"
    }
}
if (releaseRequested && !releaseCheckOnly) {
    require(!keystorePropertiesPath.isNullOrBlank() && keystorePropsFile != null) {
        "DAGARA_KEYSTORE_PROPERTIES wajib diisi path ke keystore.properties di LUAR repository"
    }
    require(!isInsideDirectory(keystorePropsFile, rootDir)) {
        "keystore.properties wajib disimpan di LUAR repository!"
    }
    require(keystorePropsFile.isFile) {
        "File keystore.properties tidak ditemukan di: ${keystorePropsFile.path}"
    }
    require(!releaseStorePathRaw.isNullOrBlank() && !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()) {
        "keystore.properties wajib berisi storeFile, storePassword, keyAlias, dan keyPassword yang tidak kosong"
    }
    require(resolvedReleaseStoreFile != null && !isInsideDirectory(resolvedReleaseStoreFile, rootDir)) {
        "File keystore wajib disimpan di LUAR repository!"
    }
    require(resolvedReleaseStoreFile.isFile) {
        "File keystore tidak ditemukan di: ${resolvedReleaseStoreFile.path}"
    }
}

android {
    namespace = "id.dagara.app"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "id.dagara.app"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPPORT_WHATSAPP", "\"${escapeBuildConfigString(supportWhatsApp)}\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"${escapeBuildConfigString(supportEmail)}\"")
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = resolvedReleaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            buildConfigField("String", "BASE_URL", "\"${resolvedDevelopmentBaseUrl}\"")
            buildConfigField("String", "DEV_LAN_BASE_URL", "\"${resolvedDevLanBaseUrl}\"")
            buildConfigField("String", "SENTRY_DSN", "\"\"")
            buildConfigField("String", "SENTRY_ENV", "\"debug\"")
        }
        release {
            val releaseUrl = productionBaseUrl
                ?.takeIf { it.isNotEmpty() }
                ?.let { if (it.endsWith("/")) it else "$it/" }
                ?: "https://production-url-required.invalid/"
            buildConfigField("String", "BASE_URL", "\"$releaseUrl\"")
            buildConfigField("String", "SENTRY_DSN", "\"${escapeBuildConfigString(sentryDsn)}\"")
            buildConfigField("String", "SENTRY_ENV", "\"${escapeBuildConfigString(sentryEnvironment)}\"")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseSigningReady) signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.39.0")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    debugImplementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.camera:camera-camera2:1.4.0")
    implementation("androidx.camera:camera-lifecycle:1.4.0")
    implementation("androidx.camera:camera-view:1.4.0")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.sentry:sentry-android-core:7.22.0")
}
