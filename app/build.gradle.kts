import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
    // En release, sube a Crashlytics lo necesario para leer las trazas ofuscadas por R8.
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.aboutlibraries)
}

android {
    namespace = "com.translateme.alvaro"
    compileSdk {
        // 37.1 lo exige Compose 1.13.1 (ADR 0001).
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.translateme.alvaro"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }

    lint {
        warningsAsErrors = true
        // "Hay una versión más nueva" solo informa: las versiones las fija el ADR 0002
        // y, como error, cada publicación ajena rompería la compilación.
        informational += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}

// El test de arquitectura lee el código fuente. Sin declararlo como entrada, un import
// sin usar no cambia las clases compiladas y Gradle daría el test por ya ejecutado.
tasks.withType<Test>().configureEach {
    inputs
        .files(fileTree("src") { include("main/**/*.kt", "debug/**/*.kt", "release/**/*.kt") })
        .withPropertyName("fuentesDeArquitectura")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // El test del arranque lee los colores y el tema de la ventana.
    inputs
        .files(fileTree("src/main/res") { include("values*/*.xml") })
        .withPropertyName("recursosDelTema")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // Sin esto, la CI diría qué test falla, pero no qué captura ha cambiado.
    testLogging { exceptionFormat = TestExceptionFormat.FULL }
}

// Una captura por cada preview. Los tests las comparan (gradle.properties) y
// recordRoborazziDebug guarda las nuevas referencias.
roborazzi {
    outputDir.set(file("src/test/screenshots"))
    compare {
        outputDir.set(layout.buildDirectory.dir("outputs/roborazzi"))
    }
    @OptIn(ExperimentalRoborazziApi::class)
    generateComposePreviewRobolectricTests {
        enable.set(true)
        packages.set(listOf("com.translateme.alvaro"))
        includePrivatePreviews.set(true)
        // Lo mismo que src/test/resources/robolectric.properties: el plugin pone otros valores si faltan.
        robolectricConfig.set(mapOf("sdk" to "[35]", "qualifiers" to "\"w411dp-h891dp-hdpi\""))
    }
}

// Genera R.raw.aboutlibraries con las dependencias de cada variante. Sin red, para que la compilación no
// dependa de spdx.org: el texto de cada licencia está en aboutlibraries/, junto a la de la tipografía.
aboutLibraries {
    offlineMode.set(true)
    collect {
        configPath.set(file("aboutlibraries"))
    }
}

ktlint {
    version.set(libs.versions.ktlint)
}

dependencies {
    implementation(project(":domain"))
    // Solo para que Hilt construya el grafo: el código de :app no importa :data.
    implementation(project(":data"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.navigation.suite)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.credentials)
    // Sin esta, Credential Manager no funciona por debajo de Android 14.
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.googleid)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.kotlinx.serialization.core)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Los trabajos están en :data. Aquí solo se le dice a WorkManager que los crea Hilt.
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(testFixtures(project(":domain")))
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi.compose.preview.scanner.support)
    testImplementation(libs.composable.preview.scanner)
}
