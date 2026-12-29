import com.android.build.api.dsl.CommonExtension

pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

extensions.configure<CommonExtension> {
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig.minSdk = 35
    compileOptions.apply {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
    buildFeatures.compose = true
}

dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}
