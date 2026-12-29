plugins {
    alias(libs.plugins.android.library)
    id("anyhato.android")
}

android { namespace = "dev.binwalker.anyhato.source.fake" }

dependencies {
    api(project(":core"))
}
