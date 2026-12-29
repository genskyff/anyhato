plugins {
    alias(libs.plugins.android.library)
    id("simhato.android")
}

android { namespace = "dev.rin.simhato.channel.fake" }

dependencies {
    implementation(project(":core"))
}
