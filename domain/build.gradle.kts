import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `java-test-fixtures`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.ktlint)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

lint {
    warningsAsErrors = true
    // Ver el motivo en app/build.gradle.kts.
    informational += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
}

ktlint {
    version.set(libs.versions.ktlint)
}

dependencies {
    // Los repositorios devuelven Flow.
    api(libs.kotlinx.coroutines.core)
    // El `@Inject` de los casos de uso.
    implementation(libs.javax.inject)

    testFixturesApi(libs.junit)
    testFixturesApi(libs.kotlinx.coroutines.test)

    testImplementation(libs.junit)
}
