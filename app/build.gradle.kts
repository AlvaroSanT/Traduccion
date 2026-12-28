plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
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
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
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
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.navigation.suite)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
