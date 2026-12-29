plugins {
    alias(libs.plugins.android.library)
    id("simhato.android")
}

android { namespace = "dev.rin.simhato.source.sms" }

dependencies {
    api(project(":core"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.re2j)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
