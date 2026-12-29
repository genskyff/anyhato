plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.rin.simhato.source.sms"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig { minSdk = 35 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
    buildFeatures { compose = true }
}

dependencies {
    api(project(":core"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.re2j)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
