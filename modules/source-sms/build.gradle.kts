plugins {
    alias(libs.plugins.android.library)
    id("simhato.android")
}

android { namespace = "dev.rin.simhato.source.sms" }

dependencies {
    api(project(":core"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.animation.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.re2j)
    testImplementation(libs.junit)
}
