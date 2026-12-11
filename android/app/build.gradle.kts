plugins {
    id("com.android.application") version "9.0.1"
}

abstract class CatalogAsset : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val catalog: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copyCatalog() {
        catalog.get().asFile.copyTo(output.file("catalog.json").get().asFile, overwrite = true)
    }
}

android {
    namespace = "app.dailymovement"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.dailymovement"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "1.3"
        manifestPlaceholders["routineScheme"] = "daily-movement"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".test"
            manifestPlaceholders["routineScheme"] = "daily-movement-test"
        }
    }

    sourceSets.getByName("test").resources.directories.add("../../test/fixtures")
}

val catalogAsset by tasks.registering(CatalogAsset::class) {
    catalog.set(rootProject.layout.projectDirectory.file("../dist/catalog.json"))
    output.set(layout.buildDirectory.dir("generated/catalog"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(catalogAsset, CatalogAsset::output)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
