import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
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
    testImplementation(libs.junit)
}
