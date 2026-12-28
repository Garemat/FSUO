import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.play.publisher)
}

// The release pipeline passes the version in. Local builds are just "dev".
val appVersion = providers.environmentVariable("APP_VERSION").orNull?.removePrefix("v") ?: "0.0.1"
val (major, minor, patch) = appVersion.split(".").map { it.toInt() }
val keystorePath = providers.environmentVariable("KEYSTORE_PATH").orNull?.takeIf { it.isNotBlank() }

android {
    namespace = "io.github.garemat.fsuo"
    compileSdk = 36

    defaultConfig {
        // Permanent once the app is on Google Play. See docs/PUBLISHING.md before changing it.
        applicationId = "io.github.garemat.fsuo"
        minSdk = 24
        targetSdk = 36
        versionCode = major * 1_000_000 + minor * 1_000 + patch
        versionName = appVersion
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Lets a test build sit next to the real app on the same phone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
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
    testOptions.unitTests {
        isIncludeAndroidResources = true
        // Run test classes side by side, using at most half the processor.
        all { it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4) }
    }
    lint {
        // Library updates arrive through Dependabot; do not fail or nag about them here.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

// Uploads to Google Play. Only used by the release pipeline once credentials exist.
play {
    serviceAccountCredentials.set(file(System.getenv("PLAY_SERVICE_ACCOUNT_JSON") ?: "play-service-account.json"))
    track.set("internal")
    defaultToAppBundles.set(true)
}

/**
 * Puts the game content (compendium.json) into the app.
 *
 * The content lives in the FSUO-backend repository. `data.version` names the release to use.
 * To try unreleased content: ./gradlew assembleDebug -PgameData=../FSUO-backend/build/compendium.json
 */
abstract class FetchGameData : DefaultTask() {
    @get:Input
    abstract val dataVersion: Property<String>

    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val localFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val target = outputDir.get().file("compendium.json").asFile
        if (localFile.isPresent) {
            localFile.get().asFile.copyTo(target, overwrite = true)
            return
        }
        val url = "https://github.com/Garemat/FSUO-backend/releases/download/${dataVersion.get()}/compendium.json"
        logger.lifecycle("Downloading game data ${dataVersion.get()}")
        val connection = URI(url).toURL().openConnection().apply {
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        val bytes = connection.getInputStream().use { it.readBytes() }
        target.writeBytes(bytes)
    }
}

val fetchGameData = tasks.register<FetchGameData>("fetchGameData") {
    dataVersion.set(providers.fileContents(rootProject.layout.projectDirectory.file("data.version")).asText.map { it.trim() })
    providers.gradleProperty("gameData").orNull?.let { localFile.set(rootProject.layout.projectDirectory.file(it)) }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(fetchGameData, FetchGameData::outputDir)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
}
