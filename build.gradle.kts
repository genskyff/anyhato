plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target(
            "app/src/**/*.kt",
            "core/src/**/*.kt",
            "source/*/src/**/*.kt",
            "channel/*/src/**/*.kt",
        )
        ktfmt(libs.versions.ktfmt.get()).kotlinlangStyle()
    }
    kotlinGradle {
        target(
            "*.gradle.kts",
            "app/*.gradle.kts",
            "core/*.gradle.kts",
            "source/*/*.gradle.kts",
            "channel/*/*.gradle.kts",
        )
        ktfmt(libs.versions.ktfmt.get()).kotlinlangStyle()
    }
}
