plugins {
    alias(libs.plugins.android.library)
    id("anyhato.android")
}

android { namespace = "dev.binwalker.anyhato.core" }

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.annotation)
    api(libs.bundles.compose)
    api(libs.kotlinx.serialization.core)
    api(libs.kotlinx.coroutines.core)
    constraints { api(libs.androidx.lifecycle.runtime.compose) }

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.animation.core)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
