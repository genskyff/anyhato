buildscript { configurations.classpath { resolutionStrategy.activateDependencyLocking() } }

plugins { `kotlin-dsl` }

dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}

dependencies { compileOnly(libs.android.gradle.api) }
