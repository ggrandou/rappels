import java.time.LocalDate
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

// Short SHA-1 of the commit being built ("-dirty" if the working tree has changes); "unknown" outside a git checkout.
fun git(vararg args: String): String? = try {
    providers.exec { commandLine("git", *args); isIgnoreExitValue = true }.standardOutput.asText.get().trim().ifEmpty { null }
} catch (e: Exception) { null }
val gitSha: String = git("rev-parse", "--short=7", "HEAD")?.let { it + if (git("status", "--porcelain") != null) "-dirty" else "" } ?: "unknown"

// Builds of any branch but main get their own id, label and icon background, to be installed next to the main version.
// A detached HEAD (tag, F-Droid) or no git gives the real id: the published one must never carry the suffix.
val devBuild: Boolean = git("branch", "--show-current").let { it != null && it != "main" }

// Recognition engines are optional: -Prappels.barcode=false, -Prappels.vision=false, -Prappels.ocr=false (or the
// same lines in gradle.properties) leave one out with its libraries and data. All are built by default.
fun engine(name: String): Boolean = when (val v = providers.gradleProperty("rappels.$name").orNull) {
    null, "true" -> true
    "false" -> false
    else -> throw GradleException("rappels.$name must be true or false, not \"$v\"")
}
val barcodeEngine = engine("barcode")
val visionEngine = engine("vision")
val ocrEngine = engine("ocr")
val bdpmEngine = engine("bdpm")
val listsEngine = engine("lists")
// -Prappels.bdpm.update=true: download the drug database again even if it is recent
val bdpmUpdate = providers.gradleProperty("rappels.bdpm.update").orNull == "true"

// Versions of the engines' libraries, also shown in "Plus" > "Avancé"
val zxingVersion = "3.5.4"
val onnxRuntimeVersion = "1.28.0" // do not upgrade without reading the note on the dependency
val tesseractVersion = "4.9.0"

// Release signing: android/keystore.properties (never committed) points to the maintainer's key. Without it, as in a
// fresh clone or on F-Droid, the release is left unsigned.
val keystore: Properties? = rootProject.file("keystore.properties").takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.reader().use { load(it) } } }

android {
    namespace = "net.grandou.rappels"
    compileSdk = 36

    defaultConfig {
        applicationId = "net.grandou.rappels"
        if (devBuild) applicationIdSuffix = ".dev"
        manifestPlaceholders["appLabel"] = if (devBuild) "[dev] T'as pensé à ?" else "@string/app_name"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.9.10"
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        // Phones only: the OCR and recognition native libraries weigh tens of MB per ABI
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    // R8: Play requires the release to be shrunk, optimized and obfuscated. proguard-rules.pro lists what native code needs.
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    keystore?.let { keys ->
        val release = signingConfigs.create("release") {
            storeFile = rootProject.file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = release
    }
    // Each engine has its sources (and versioned data) in its own folder, replaced by an empty one when left out
    sourceSets.getByName("main") {
        java.srcDir(if (barcodeEngine) "src/barcode/kotlin" else "src/noBarcode/kotlin")
        java.srcDir(if (visionEngine) "src/vision/kotlin" else "src/noVision/kotlin")
        java.srcDir(if (ocrEngine) "src/ocr/kotlin" else "src/noOcr/kotlin")
        java.srcDir(if (bdpmEngine) "src/bdpm/kotlin" else "src/noBdpm/kotlin")
        java.srcDir(if (listsEngine) "src/lists/kotlin" else "src/noLists/kotlin")
        // Generated or downloaded data lives under build/, so that `clean` removes it
        if (bdpmEngine) assets.srcDir(layout.buildDirectory.dir("generated/bdpm/assets"))
        if (visionEngine) assets.srcDir(layout.buildDirectory.dir("generated/vision/assets"))
        if (ocrEngine) assets.srcDir("src/ocr/assets")
        // The notices of what an engine brings (assets/licenses, shown in "À propos") come and go with it
        if (barcodeEngine) assets.srcDir("src/barcode/assets")
        if (visionEngine) assets.srcDir("src/vision/assets")
    }
    defaultConfig {
        buildConfigField("boolean", "ENGINE_BARCODE", "$barcodeEngine")
        buildConfigField("boolean", "ENGINE_BDPM", "$bdpmEngine")
        buildConfigField("boolean", "ENGINE_VISION", "$visionEngine")
        buildConfigField("boolean", "ENGINE_OCR", "$ocrEngine")
        buildConfigField("boolean", "ENGINE_LISTS", "$listsEngine")
        buildConfigField("String", "ZXING_VERSION", "\"$zxingVersion\"")
        buildConfigField("String", "ONNXRUNTIME_VERSION", "\"$onnxRuntimeVersion\"")
        buildConfigField("String", "TESSERACT4ANDROID_VERSION", "\"$tesseractVersion\"")
    }
    if (barcodeEngine) sourceSets.getByName("test").java.srcDir("src/testBarcode/kotlin") // they need ZXing
    if (devBuild) listOf("debug", "release").forEach { sourceSets.getByName(it).res.srcDir("src/devBranch/res") }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Stored uncompressed so the OCR engine can read the asset's size cheaply (openFd) and it is not deflated for nothing
    androidResources { noCompress += "traineddata" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// "No data leaves the phone": fail the build if the merged manifest ever asks for the network
androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        val check = tasks.register("check${name}Offline") {
            inputs.file(manifest)
            doLast {
                val found = Regex("android\\.permission\\.(INTERNET|ACCESS_NETWORK_STATE)|[Tt]elemetry")
                    .find(manifest.get().asFile.readText())
                if (found != null) throw GradleException("The app must stay offline: ${found.value} in the merged manifest")
            }
        }
        tasks.matching { it.name == "assemble$name" || it.name == "install$name" || it.name == "bundle$name" }
            .configureEach { dependsOn(check) }
    }
}

// The image recognition model is generated, not committed. Like a makefile target, this task runs again when one of
// its inputs or generated files has changed (compared by content), so that a commit always gets its own model.
val visionModel = tasks.register<Exec>("visionModel") {
    description = "Generates the image recognition model (needs uv, and the network for what is not cached)"
    val scripts = rootProject.file("../scripts")
    inputs.files(
        listOf("build_vision_model.py", "build_vision_model.py.lock", "vision_model.json", "vision_prompts.json")
            .map { scripts.resolve(it) },
    )
    outputs.dir(layout.buildDirectory.dir("generated/vision/assets"))
    workingDir = scripts.parentFile
    commandLine("uv", "run", "--locked", "scripts/build_vision_model.py")
}
if (visionEngine) tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(visionModel) }

// The drug database is generated, not committed: downloaded when missing, more than a week old, when its script has
// changed, or on request. A failed refresh keeps the existing one, except when it was asked for.
val drugDatabase = tasks.register<Exec>("drugDatabase") {
    description = "Downloads the public drug database (needs python3 and the network)"
    val script = rootProject.file("../scripts/build_bdpm.py")
    val folder = layout.buildDirectory.dir("generated/bdpm/assets/bdpm").get()
    val version = folder.file("version.json").asFile
    val data = folder.file("presentations.tsv").asFile
    val update = bdpmUpdate
    inputs.file(script)
    // No declared output: freshness is the date of the data, not what Gradle remembers of it
    outputs.upToDateWhen {
        val date = version.takeIf { data.exists() && it.exists() }
            ?.let { Regex("\\d{4}-\\d{2}-\\d{2}").find(it.readText())?.value }
        !update && date != null && !LocalDate.parse(date).isBefore(LocalDate.now().minusDays(7))
    }
    workingDir = script.parentFile.parentFile
    commandLine("python3", "-I", script.path)
    // Added when running: as part of the command line, Gradle would take a change of option for a change of input
    doFirst { if (!update) args("--keep-on-failure") }
}
if (bdpmEngine) tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(drugDatabase) }

// What is generated outside this module's build folder: Gradle's reports and the cache of the script tests
tasks.named<Delete>("clean") { delete(rootProject.layout.buildDirectory, rootProject.file("../scripts/__pycache__")) }

room {
    // Exported, versioned schemas: basis of future Room migrations.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // Pinned BOM: recent Compose versions require platform 37 (not installed)
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    // OCR engine (Apache 2.0, fully offline); language data is in src/ocr/assets/tessdata
    if (ocrEngine) implementation("cz.adaptech.tesseract4android:tesseract4android:$tesseractVersion")

    // Photo of the item: camera preview (CameraX), barcodes and QR codes (ZXing), image recognition
    // (ONNX Runtime, MIT; model in assets/vision). All Apache 2.0 or MIT, fully offline.
    // ONNX Runtime stays on 1.28.0: from 1.29.0 its Android package ships telemetry and asks for INTERNET.
    implementation("androidx.camera:camera-core:1.6.0")
    implementation("androidx.camera:camera-camera2:1.6.0")
    implementation("androidx.camera:camera-lifecycle:1.6.0")
    implementation("androidx.camera:camera-view:1.6.0")
    // Not used directly: camera-view brings the 1.1.0 of 2019 through appcompat, which Play reports as outdated
    constraints { implementation("androidx.fragment:fragment:1.8.9") }
    // The ListenableFuture CameraX exposes (needed to switch the torch)
    implementation("com.google.guava:guava:33.4.8-android")
    if (barcodeEngine) implementation("com.google.zxing:core:$zxingVersion")
    if (visionEngine) implementation("com.microsoft.onnxruntime:onnxruntime-android:$onnxRuntimeVersion")

    testImplementation("junit:junit:4.13.2")
    // The SDK's org.json is a non-executable stub in local JVM tests
    testImplementation("org.json:json:20240303")
}
