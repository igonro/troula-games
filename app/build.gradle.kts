plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// El workflow de publicación pasa -PappVersion=X.Y.Z. En local basta con el valor por defecto.
val appVersion = providers.gradleProperty("appVersion").getOrElse("0.0.1")
val (major, minor, patch) = appVersion.split(".").map(String::toInt)
require(minor < 100 && patch < 100) { "minor y patch deben ser menores que 100: $appVersion" }

val releaseKeystore = providers.environmentVariable("KEYSTORE_FILE").orNull
val releaseKeystorePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull
val testForks = providers.gradleProperty("testForks").map(String::toInt).orNull
val robolectricSdk = providers.gradleProperty("robolectricSdk").orNull
val testShard = providers.gradleProperty("testShard").orNull
val capturing = providers.environmentVariable("CAPTURAS").isPresent

// El historial del APK empieza en la primera versión publicada.
val changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG.md")).asText.get()
val latest = Regex("""(?m)^## \[(\d+\.\d+\.\d+)] - """).find(changelog)!!
val published = changelog.substring(latest.range.first)

/** El historial y nuestra licencia, que se leen también dentro de la aplicación. */
abstract class WriteDocuments : DefaultTask() {
    @get:Input abstract val history: Property<String>
    @get:Input abstract val license: Property<String>
    @get:OutputDirectory abstract val directory: DirectoryProperty

    @TaskAction fun write() {
        directory.file("changelog.md").get().asFile.writeText(history.get())
        directory.file("licencias/gpl.txt").get().asFile.apply { parentFile.mkdirs() }.writeText(license.get())
    }
}

androidComponents.onVariants { variant ->
    val task = tasks.register<WriteDocuments>("write${variant.name.replaceFirstChar { it.uppercase() }}Documents") {
        history.set(published)
        license.set(providers.fileContents(rootProject.layout.projectDirectory.file("LICENSE")).asText)
    }
    variant.sources.assets!!.addGeneratedSourceDirectory(task, WriteDocuments::directory)
}

android {
    namespace = "io.github.igonro.troulagames"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.igonro.troulagames"
        minSdk = 29
        targetSdk = 37
        versionCode = major * 10_000 + minor * 100 + patch
        versionName = appVersion
        buildConfigField("String", "LATEST_NEWS", "\"${latest.groupValues[1]}\"")
    }

    androidResources {
        // Descarta las traducciones de las bibliotecas a idiomas que la app no usa.
        localeFilters += "es"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = releaseKeystorePassword
                keyAlias = "troula"
                keyPassword = releaseKeystorePassword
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

    lint {
        // CI ejecuta lintRelease y Release ejecuta lintVitalRelease en su propio job; evita repetir lintVital al empaquetar.
        checkReleaseBuilds = providers.gradleProperty("lintVital").isPresent
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { task ->
            task.maxParallelForks = testForks ?: (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
            if (robolectricSdk != null) {
                task.systemProperty("robolectric.enabledSdks", robolectricSdk)
            }
            // Las capturas para las propuestas visuales no son pruebas: solo se sacan al pedirlas.
            if (!capturing) task.exclude("**/Capturas*")
            if (testShard != null) {
                val (index, total) = testShard.split("/").map(String::toInt)
                task.include { element ->
                    element.isDirectory || Math.floorMod(element.name.substringBefore('$').substringBefore('.').hashCode(), total) == index
                }
            }
        }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    // Paraleliza la generación de bytecode en todos los núcleos disponibles.
    compilerOptions.freeCompilerArgs.add("-Xbackend-threads=0")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    implementation(libs.zxing.core)
}
