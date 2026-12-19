import kotlinx.validation.KotlinApiBuildTask
import kotlinx.validation.KotlinApiCompareTask

buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.20")
    }
}

// AGP 9 compiles Kotlin itself (built-in Kotlin), so no kotlin-android plugin is applied.
plugins {
    id("com.android.library") version "9.3.1" apply false
    id("com.android.application") version "9.3.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
    id("org.jetbrains.kotlinx.binary-compatibility-validator") version "0.18.1" apply false
}

allprojects {
    group = "com.crawlclick"
    version = "0.1.0"
}

val abiModules = setOf("crawlclick", "crawlclick-compose")

subprojects {
    if (name in abiModules) {
        apply(plugin = "org.jetbrains.kotlinx.binary-compatibility-validator")

        val moduleName = name
        val buildApiDir = layout.buildDirectory.dir("api")
        val generatedDumpFile = buildApiDir.map { it.file("apiBuild.api") }
        val referenceApiFile = layout.projectDirectory.file("api/$moduleName.api")

        val apiBuild = tasks.register<KotlinApiBuildTask>("apiBuild") {
            dependsOn("compileReleaseKotlin", "compileReleaseJavaWithJavac")
            // These are AGP-internal output paths (built-in Kotlin: built_in_kotlinc/.../compileReleaseKotlin).
            // They may move when AGP is upgraded. If they stop existing, apiBuild would dump an
            // empty API, so re-check these paths after every AGP bump.
            inputClassesDirs.from(
                layout.buildDirectory.dir("intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes"),
                layout.buildDirectory.dir("intermediates/javac/release/compileReleaseJavaWithJavac/classes"),
            )
            outputApiFile.set(generatedDumpFile)
        }

        tasks.register("apiDump") {
            group = "verification"
            description = "Generates the public ABI dump file. Run './gradlew apiDump' to update."
            dependsOn(apiBuild)
            inputs.file(generatedDumpFile)
            outputs.file(referenceApiFile)
            doLast {
                val target = referenceApiFile.asFile
                target.parentFile.mkdirs()
                generatedDumpFile.get().asFile.copyTo(target, overwrite = true)
            }
        }

        val apiCheck = tasks.register<KotlinApiCompareTask>("apiCheck") {
            group = "verification"
            description = "Checks public ABI against committed dump. Run './gradlew apiDump' to update."
            dependsOn(apiBuild)
            projectApiFile.set(referenceApiFile)
            generatedApiFile.set(generatedDumpFile)
        }

        tasks.matching { it.name == "check" }.configureEach {
            dependsOn(apiCheck)
        }
    }
}
