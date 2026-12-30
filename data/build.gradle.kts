plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "com.translateme.alvaro.data"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 26
        // No es secreta: sin un token de Firebase, el Worker responde 401.
        buildConfigField("String", "WORKER_URL", "\"https://translateme.psxv89.workers.dev/\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        warningsAsErrors = true
        // Ver el motivo en app/build.gradle.kts.
        informational += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

ktlint {
    version.set(libs.versions.ktlint)
}

// Los tests se ejecutan en el ordenador, que necesita su propia librería nativa de SQLite y no la de Android.
val desktopSqlite = libs.androidx.sqlite.bundled.jvm
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("androidx.sqlite:sqlite-bundled-android")).using(module(desktopSqlite.get().toString()))
    }
}

dependencies {
    implementation(project(":domain"))

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.crashlytics)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.androidx.work.runtime)
    implementation(libs.mlkit.translate)

    // Solo para la prueba de concepto de la vinculación (src/debug).
    debugImplementation(libs.androidx.credentials)
    debugImplementation(libs.androidx.credentials.play.services.auth)
    debugImplementation(libs.firebase.firestore)
    debugImplementation(libs.googleid)

    testImplementation(testFixtures(project(":domain")))
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.mockwebserver3)
    testImplementation(libs.robolectric)
}
