plugins {
    alias(libs.plugins.android.library)
    id("simhato.android")
}

android { namespace = "dev.rin.simhato.source.fake" }

dependencies {
    api(project(":core"))
}
