import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}
val productionKey = providers.gradleProperty("THEMEALDB_API_KEY")
    .orElse(providers.environmentVariable("THEMEALDB_API_KEY")).orElse("")
val internalTesting = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.orElse("").map { contents ->
        Properties().apply { load(contents.reader()) }.getProperty("DOTFOOD_INTERNAL_TESTING") == "true"
    }
val releaseKey = internalTesting.zip(productionKey) { enabled, key -> if (enabled) "1" else key }

android {
    namespace = "dev.dotfood"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "dev.dotfood"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "0.1.0-alpha.2"
    }
    buildTypes {
        debug { buildConfigField("String", "MEALDB_KEY", "\"1\"") }
        release {
            val key = releaseKey.get()
            require(key.all { it.isLetterOrDigit() || it in "-_" }) { "Invalid TheMealDB key format" }
            buildConfigField("String", "MEALDB_KEY", "\"$key\"")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    val keyConfigured = internalTesting.zip(productionKey) { enabled, key ->
        enabled || (key.isNotBlank() && key != "1")
    }
    doFirst { check(keyConfigured.get()) { "Set a production THEMEALDB_API_KEY for public release builds" } }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:3.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.navigation:navigation-compose:2.10.2")
}
