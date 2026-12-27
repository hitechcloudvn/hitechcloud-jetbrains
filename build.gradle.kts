import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.4.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = providers.gradleProperty("pluginGroup").get()
val pluginVersion = providers.fileContents(layout.projectDirectory.file("VERSION")).asText.get().trim()
version = pluginVersion

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        // Stay within the Kotlin stdlib bundled by the oldest supported IDE (2024.3 ships Kotlin 2.0).
        apiVersion.set(KotlinVersion.KOTLIN_2_0)
        languageVersion.set(KotlinVersion.KOTLIN_2_0)
        freeCompilerArgs.add("-Xsuppress-version-warnings")
        // Do not generate stubs for platform interface default methods (some are @Internal in 2024.3).
        jvmDefault.set(org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode.NO_COMPATIBILITY)
    }
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")

    intellijPlatform {
        intellijIdeaCommunity(providers.gradleProperty("platformVersion"))
        testFramework(TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        version = pluginVersion
        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            untilBuild = provider { null }
        }
        changeNotes = run {
            val section = Regex("""## \[${Regex.escape(pluginVersion)}][^\n]*\n(.*?)(?=\n## \[|\n\[|${'$'})""", RegexOption.DOT_MATCHES_ALL)
            providers.fileContents(layout.projectDirectory.file("CHANGELOG.md")).asText.map { changelog ->
                val notes = section.find(changelog)?.groupValues?.get(1)?.trim().orEmpty()
                "<pre>" + notes.replace("&", "&amp;").replace("<", "&lt;") + "</pre>"
            }
        }
    }

    pluginVerification {
        ides {
            create(IntelliJPlatformType.IntellijIdeaCommunity, providers.gradleProperty("platformVersion"))
            providers.gradleProperty("verifierIdeVersions").get().split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { v ->
                create(IntelliJPlatformType.IntellijIdea, v)
            }
        }
    }

    publishing {
        token = providers.environmentVariable("JETBRAINS_MARKETPLACE_TOKEN")
    }
}

tasks {
    test {
        useJUnit()
    }
    processResources {
        val version = pluginVersion
        inputs.property("version", version)
        filesMatching("hitechcloud-plugin.properties") {
            expand("version" to version)
        }
    }
}
