// AGP 9 compiles Kotlin itself (built-in Kotlin), so no kotlin-android plugin is applied.
plugins {
    id("com.android.library") version "9.3.1" apply false
    id("com.android.application") version "9.3.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
}

allprojects {
    group = "com.crawlclick"
    version = "0.1.0"
}
