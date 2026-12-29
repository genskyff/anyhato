plugins {
    alias(libs.plugins.android.library)
    id("anyhato.android")
}

android { namespace = "dev.binwalker.anyhato.channel.telegram" }

dependencies {
    api(project(":core"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    testImplementation(libs.junit)
}
