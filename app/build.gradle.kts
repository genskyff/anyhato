plugins {
    alias(libs.plugins.android.application)
    id("anyhato.android")
}

val releaseVersion = providers.gradleProperty("anyhato.version").get()

require(releaseVersion.matches(Regex("""(0|[1-9][0-9]{0,2})(\.(0|[1-9][0-9]{0,2})){2}""")))

require(releaseVersion != "0.0.0")

android {
    namespace = "dev.binwalker.anyhato"
    buildFeatures.buildConfig = true

    defaultConfig {
        applicationId = "dev.binwalker.anyhato"
        targetSdk = 37
        versionCode = releaseVersion.split('.').fold(0) { code, part -> code * 1000 + part.toInt() }
        versionName = releaseVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

abstract class CopyNotices @Inject constructor(private val fs: FileSystemOperations) :
    DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val notices: ConfigurableFileCollection
    @get:OutputDirectory abstract val assetsDir: DirectoryProperty

    @TaskAction
    fun copy() {
        fs.sync {
            from(notices)
            into(assetsDir.dir("licenses"))
        }
    }
}

androidComponents.onVariants { variant ->
    val notices =
        tasks.register<CopyNotices>(
            "copy${variant.name.replaceFirstChar { it.uppercase() }}Notices",
        ) {
            this.notices.from(
                rootProject.file("LICENSE"),
                rootProject.file("NOTICE"),
                rootProject.fileTree("docs/licenses") { include("*.txt") },
            )
        }
    variant.sources.assets?.addGeneratedSourceDirectory(notices, CopyNotices::assetsDir)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":source-sms"))
    implementation(project(":channel-telegram"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.bundles.compose)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    androidTestImplementation(project(":source-fake"))
    androidTestImplementation(project(":channel-fake"))
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
