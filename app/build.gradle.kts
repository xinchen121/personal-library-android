import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val privateLocalProperties = Properties().apply {
    val trackedContents = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
    if (!trackedContents.isNullOrBlank()) load(trackedContents.reader())
}
val friendWorkerToken = providers.gradleProperty("FRIEND_APP_AUTH_TOKEN").orNull
    ?: privateLocalProperties.getProperty("FRIEND_APP_AUTH_TOKEN").orEmpty()

configurations.configureEach {
    if (name.contains("AndroidTest", ignoreCase = true)) {
        resolutionStrategy.force(
            "org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1",
            "org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1",
        )
    }
}

android {
    namespace = "com.xinchen.personallibrary"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.xinchen.personallibrary"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "DEFAULT_WORKER_URL", "\"https://xinchen-ai.haiyangwan2026.workers.dev\"")
        buildConfigField("String", "FRIEND_APP_AUTH_TOKEN", "\"${friendWorkerToken.replace("\\", "\\\\").replace("\"", "\\\"")}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Keep the developer build on the historical application id so Android Studio
            // continues to use the user's existing local library data.
        }
        create("sandboxDebug") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".testsandbox"
            matchingFallbacks += listOf("debug")
        }
        release {
            optimization {
                enable = false
            }
        }
    }
    testBuildType = "sandboxDebug"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources { noCompress += listOf("tflite", "model") }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.retrofit)
    implementation(libs.coil.compose)
    implementation(libs.local.agents.rag)
    implementation(libs.protobuf.javalite)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    add("sandboxDebugImplementation", libs.androidx.compose.ui.test.manifest)
    add("sandboxDebugImplementation", libs.androidx.compose.ui.tooling)
}
