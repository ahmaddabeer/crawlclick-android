plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.crawlclick.sample"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.crawlclick.sample"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        // Your own backend, never CrawlClick. 10.0.2.2 is the host machine from the emulator,
        // where examples/partner-chat serves the app-backend routes.
        buildConfigField("String", "BACKEND_BASE_URL", "\"http://10.0.2.2:8787\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":crawlclick-compose"))
    implementation("androidx.activity:activity-compose:1.10.1")
}
