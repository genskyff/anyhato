plugins {
    alias(libs.plugins.android.library)
    id("simhato.android")
}

android { namespace = "dev.rin.simhato.core" }

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    constraints { api(libs.androidx.lifecycle.runtime.compose) }
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.kotlinx.serialization.core)
    api(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
