import org.jetbrains.intellij.platform.gradle.TestFrameworkType
plugins {
    java
    id("org.jetbrains.intellij.platform")
}
dependencies {
    testImplementation(libs.junit)
    intellijPlatform {
        intellijIdea("2025.3.6.1")
        bundledPlugin("Git4Idea")
        testFramework(TestFrameworkType.Platform)
    }
}
java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
intellijPlatform {
    pluginConfiguration {
        version = project.version.toString()
        ideaVersion { sinceBuild = "253"; untilBuild = "253.*" }
    }
}
