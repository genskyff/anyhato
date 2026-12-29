plugins {
    alias(libs.plugins.android.library)
    id("anyhato.android")
}

android { namespace = "dev.binwalker.anyhato.channel.fake" }

dependencies {
    api(project(":core"))
}
