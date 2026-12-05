import java.security.MessageDigest
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.mikepenz.aboutlibraries.plugin.android")
}

// Push needs a Firebase config that knows the debug app id (….chamber.dev). Without one the app builds and works,
// with push off. The config is a GitHub secret, never in the repo.
val firebaseConfig = file("google-services.json")
if (firebaseConfig.exists() && firebaseConfig.readText().contains("\"com.ghostporttechnologies.chamber.dev\"")) {
    apply(plugin = "com.google.gms.google-services")
} else {
    logger.warn("No Firebase config for com.ghostporttechnologies.chamber.dev: this build has push off.")
}

android {
    namespace = "com.ghostporttechnologies.chamber"
    compileSdk = 36

    defaultConfig {
        // The same id as the store app, so the native app will replace the Capacitor one when it ships.
        applicationId = "com.ghostporttechnologies.chamber"
        minSdk = 26
        targetSdk = 36
        // CI numbers every build so each test APK installs as an update over the last one.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.2.0-native"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" // emulator tests in CI (T-0528)
    }

    signingConfigs {
        // One stable test key from GitHub secrets (never in the repo). Without it, Gradle's own debug key.
        create("chamberTest") {
            System.getenv("ANDROID_TEST_KEYSTORE_FILE")?.let { path ->
                storeFile = file(path)
                storePassword = System.getenv("ANDROID_TEST_KEYSTORE_PASSWORD")
                keyAlias = "chamber-test"
                keyPassword = System.getenv("ANDROID_TEST_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to the Capacitor stopgap app instead of replacing it while v1 is being built.
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            if (System.getenv("ANDROID_TEST_KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("chamberTest")
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.biometric:biometric:1.1.0")
    // biometric 1.1.0 brings fragment 1.2.5, whose FragmentActivity refuses the request codes activity 1.11's
    // ActivityResultRegistry uses, so every permission request crashed (28 Nov phone test). Fragment 1.3+ accepts them.
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.firebase:firebase-messaging:25.0.1")
    implementation("com.google.android.gms:play-services-location:21.3.0") // activity detection for driving mode (T-0321)
    implementation("org.unifiedpush.android:connector:3.3.6") // alerts without Google, e.g. through ntfy (T-0388)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.work:work-runtime-ktx:2.12.0") // Lock now reaches Chamber even after the app is closed (T-0527)
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    // Emulator tests, run by CI on Android versions the test phone can't run (T-0528).
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core-ktx:1.7.0")
    androidTestImplementation("androidx.test.ext:junit-ktx:1.3.0")
}

// ── Open-source licences (T-0425) ────────────────────────────────────────────────────────────────────────────────────
// Settings > Open-source licences lists what this build ships, from two generated files:
// - aboutlibraries.json: every library and its licence, read from the resolved dependencies by the AboutLibraries plugin
//   (build time only; nothing of it is in the app). It never goes online: the licence texts are in app/licences/licenses,
//   and strict mode fails the build when a library brings any other licence, so nothing shows without its text.
//   app/licences/libraries adds the Material Icons, which are drawings copied into ui/Icons.kt, not a dependency.
// - google_notices.json: Google's Play services and Firebase libraries carry the notices for the open-source code inside
//   them (third_party_licenses.json and .txt in each .aar, which Google's own licences plugin reads). GoogleNotices
//   copies them, each text once, and checks aboutlibraries.json is complete.
aboutLibraries {
    offlineMode = true
    collect {
        configPath = file("licences")
        includePlatform = false // the Compose BOM is a list of versions, not code in the app
    }
    export {
        excludeFields.addAll("developers", "funding", "description", "organization", "scm")
    }
    license {
        strictMode = com.mikepenz.aboutlibraries.plugin.StrictMode.FAIL
        allowedLicenses.addAll("Apache-2.0")
        // Allowed only for the libraries that have them today. The BSD text is protobuf's own, with its copyright line.
        allowedLicensesMap = mapOf(
            "BSD-3-Clause" to listOf("com.google.protobuf:protobuf-java", "androidx.datastore:datastore-preferences-external-protobuf"),
            "ASDKL" to listOf("com.google.android.gms", "com.google.firebase"),
        )
    }
}

abstract class GoogleNotices : DefaultTask() {
    /** The variant's runtime .aar files. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val aars: ConfigurableFileCollection

    /** What the AboutLibraries plugin wrote for this variant, checked here. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val definitions: RegularFileProperty

    /** A generated res folder: raw/google_notices.json goes in it. */
    @get:OutputDirectory
    abstract val resDir: DirectoryProperty

    @TaskAction
    fun write() {
        val libraries = checkDefinitions()
        val texts = sortedMapOf<String, String>() // the first 16 hex of a text's SHA-256 → the text, so each is kept once
        val found = sortedMapOf<String, MutableMap<String, MutableSet<String>>>() // name → text key → libraries it is in
        for (aar in aars.files.sortedBy { it.name }) {
            ZipFile(aar).use { zip ->
                val index = zip.getEntry("third_party_licenses.json") ?: return@use
                val body = zip.getEntry("third_party_licenses.txt")
                    ?: throw GradleException("${aar.name} lists notices in third_party_licenses.json but has no third_party_licenses.txt")
                val bytes = zip.getInputStream(body).use { it.readBytes() }
                @Suppress("UNCHECKED_CAST")
                val places = zip.getInputStream(index).use { groovy.json.JsonSlurper().parse(it) } as Map<String, Map<String, Number>>
                for ((name, place) in places) {
                    // Byte offsets into the .txt file, which is UTF-8.
                    val start = place["start"]?.toInt() ?: -1
                    val length = place["length"]?.toInt() ?: -1
                    if (start < 0 || length <= 0 || start + length > bytes.size) {
                        throw GradleException("${aar.name}: the notice for '$name' points outside third_party_licenses.txt")
                    }
                    val text = String(bytes, start, length, Charsets.UTF_8).trim('\n', '\r')
                    val key = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
                        .joinToString("") { "%02x".format(it) }.take(16)
                    texts[key] = text
                    found.getOrPut(name) { sortedMapOf() }.getOrPut(key) { sortedSetOf() }.add(aar.name.removeSuffix(".aar"))
                }
            }
        }
        val notices = found.flatMap { (name, byText) -> byText.map { (key, from) -> mapOf("name" to name, "text" to key, "from" to from.toList()) } }
        // None found while the app ships Google's libraries means the .aar files or their notice files weren't read (a
        // changed build, files moved): fail, rather than show "(0)" on the screen.
        val google = libraries.mapNotNull { it["uniqueId"] as? String }.filter { it.startsWith("com.google.android.gms:") || it.startsWith("com.google.firebase:") }
        if (google.isNotEmpty() && notices.isEmpty()) {
            throw GradleException("Open-source licences (T-0425): the app ships ${google.size} Google Play services or Firebase libraries, " +
                "but no notice file was read from ${aars.files.size} .aar files")
        }
        val raw = resDir.get().dir("raw").asFile.apply { mkdirs() }
        File(raw, "google_notices.json").writeText(groovy.json.JsonOutput.toJson(mapOf("texts" to texts, "notices" to notices)))
        logger.lifecycle("Open-source licences: ${notices.size} notices from inside Google's libraries, ${texts.size} different texts.")
    }

    /**
     * Every library has a licence, and every licence has its text: the plugin only logs a config file it can't read.
     * Returns the libraries.
     */
    private fun checkDefinitions(): List<Map<String, Any?>> {
        @Suppress("UNCHECKED_CAST")
        val d = groovy.json.JsonSlurper().parse(definitions.get().asFile) as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val libraries = d["libraries"] as? List<Map<String, Any?>> ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val licences = d["licenses"] as? Map<String, Map<String, Any?>> ?: emptyMap()
        val problems = mutableListOf<String>()
        if (libraries.isEmpty()) problems += "no libraries at all"
        for (lib in libraries) {
            val ids = lib["licenses"] as? List<*> ?: emptyList<Any>()
            if (ids.isEmpty()) problems += "${lib["uniqueId"]} has no licence"
            ids.filter { it !in licences }.forEach { problems += "${lib["uniqueId"]}: licence $it is not in the file" }
        }
        licences.filterValues { (it["content"] as? String).isNullOrBlank() }.keys.forEach {
            problems += "licence $it has no text: add it in app/licences/licenses"
        }
        if (problems.isNotEmpty()) throw GradleException("Open-source licences (T-0425): " + problems.joinToString("; "))
        return libraries
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val notices = tasks.register<GoogleNotices>("googleNotices$name") {
            aars.from(variant.runtimeConfiguration.incoming.files.filter { it.name.endsWith(".aar") })
            definitions.set(layout.buildDirectory.file("generated/aboutLibraries/${variant.name}/res/raw/aboutlibraries.json"))
            dependsOn("prepareLibraryDefinitions$name")
        }
        variant.sources.res?.addGeneratedSourceDirectory(notices, GoogleNotices::resDir)
    }
}
