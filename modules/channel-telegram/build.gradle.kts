plugins {
    alias(libs.plugins.android.library)
    id("simhato.android")
}

android { namespace = "dev.rin.simhato.channel.telegram" }

dependencies {
    api(project(":core"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    testImplementation(libs.junit)
}
