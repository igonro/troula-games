plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// El workflow de publicación pasa -PappVersion=X.Y.Z. En local basta con el valor por defecto.
val appVersion = providers.gradleProperty("appVersion").getOrElse("0.0.1")
val (major, minor, patch) = appVersion.split(".").map(String::toInt)
require(minor < 100 && patch < 100) { "minor y patch deben ser menores que 100: $appVersion" }

val releaseKeystore = providers.environmentVariable("KEYSTORE_FILE").orNull

// El historial del APK empieza en la primera versión publicada.
val changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG.md")).asText.get()
val latest = Regex("""(?m)^## \[(\d+\.\d+\.\d+)] - """).find(changelog)!!
val published = changelog.substring(latest.range.first)

abstract class WriteChangelog : DefaultTask() {
    @get:Input abstract val history: Property<String>
    @get:OutputDirectory abstract val directory: DirectoryProperty

    @TaskAction fun write() {
        directory.file("changelog.md").get().asFile.writeText(history.get())
    }
}

androidComponents.onVariants { variant ->
    val task = tasks.register<WriteChangelog>("write${variant.name.replaceFirstChar { it.uppercase() }}Changelog") {
        history.set(published)
    }
    variant.sources.assets!!.addGeneratedSourceDirectory(task, WriteChangelog::directory)
    // Otro número de versión, para que en una sala no se mezcle con la app normal.
    if (variant.buildType == "experimental") variant.outputs.forEach {
        it.versionCode.set(383011)
        it.versionName.set("0.38.3-opus-2")
    }
}

android {
    namespace = "io.github.igonro.troulagames"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.igonro.troulagames"
        minSdk = 24
        targetSdk = 37
        versionCode = major * 10_000 + minor * 100 + patch
        versionName = appVersion
        buildConfigField("String", "LATEST_NEWS", "\"${latest.groupValues[1]}\"")
        buildConfigField("boolean", "UPDATES", "true")
    }

    androidResources {
        // Descarta las traducciones de las bibliotecas a idiomas que la app no usa.
        localeFilters += "es"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "troula"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Permite tener instaladas a la vez la versión de desarrollo y la publicada.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
        // Rediseño experimental para comparar en el móvil: se instala junto a la app normal y no busca actualizaciones.
        create("experimental") {
            initWith(getByName("release"))
            applicationIdSuffix = ".opus"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            buildConfigField("boolean", "UPDATES", "false")
        }
    }

    // El mismo código que usa la página de los invitados para conectarse por internet.
    sourceSets["main"].assets.directories += "../online/public/js"

    buildFeatures {
        compose = true
        buildConfig = true
    }

    dependenciesInfo {
        includeInApk = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1) }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.zxing.core)
}
