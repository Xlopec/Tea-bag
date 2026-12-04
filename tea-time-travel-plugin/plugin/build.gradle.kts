/*
 * MIT License
 *
 * Copyright (c) 2022. Maksym Oliinyk.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    id("org.jetbrains.intellij.platform")
}

// The oldest supported IDE, the plugin is compiled against it. When bumping, also update compose and jewel versions
// in libs.versions.toml so that they match the ones bundled with the IDE
val platformVersion = "2025.3.6.1"
val platformSinceBuild = "253"

kotlin {
    jvmToolchain(21)

    compilerOptions {
        // must not exceed the Kotlin stdlib version bundled with the oldest supported IDE
        apiVersion = KotlinVersion.KOTLIN_2_2
        optIn.addAll(
            "kotlin.RequiresOptIn",
            "kotlin.ExperimentalStdlibApi",
            "kotlin.contracts.ExperimentalContracts",
            "kotlin.uuid.ExperimentalUuidApi",
            "io.github.xlopec.tea.core.ExperimentalTeaApi",
        )

        if (project.findProperty("enableComposeCompilerLogs").toString().toBoolean()) {
            freeCompilerArgs.addAll(
                "-P",
                "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination=${project.metricsDir.get().asFile.absolutePath}",
                "-P",
                "plugin:androidx.compose.compiler.plugins.kotlin:metricsDestination=${project.metricsDir.get().asFile.absolutePath}",
            )
        }
    }
}

sourceSets {
    main {
        resources {
            srcDir("resources")
        }
    }

    test {
        kotlin {
            setSrcDirs(listOf("src/test/integration/kotlin", "src/test/unit/kotlin"))
        }
    }
}

tasks.register<Copy>("copyArtifacts") {
    from(libsDir, distributionsDir)
    into(artifactsDir)

    mustRunAfter("publishPlugin")

    group = "release"
    description = "Copies artifacts to the 'artifacts' from project's 'libs' dir for CI"
}

intellijPlatform {
    pluginConfiguration {
        id = "com.github.Xlopec.elm.time.travel"
        name = "Time Travel Debugger"
        version = libraryVersion.toVersionName()
        vendor {
            name = "Maksym Oliinyk"
            email = "maksimolejn720@gmail.com"
        }
        ideaVersion {
            sinceBuild = platformSinceBuild
            untilBuild = provider { null }
        }
    }

    publishing {
        token = ciVariable("PUBLISH_PLUGIN_TOKEN")
        channels = pluginReleaseChannels
    }

    pluginVerification {
        ides {
            recommended()
        }
    }
}

dependencies {
    intellijPlatform {
        val idePath = getenvSafe("IJ_PATH") ?: findProperty("ijPath")?.toString()

        if (isCiEnv || idePath == null) {
            intellijIdea(platformVersion)
        } else {
            local(idePath)
        }

        bundledPlugin("com.intellij.java")
        composeUI()
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
    }

    implementation(libs.tea.core)
    implementation(libs.tea.time.travel.protocol)
    compileOnly(libs.serialization.json)
    implementation(libs.arrow.core)
    implementation(libs.collections.immutable)
    implementation(libs.bundles.ktor.server)

    // the IDE provides it at runtime
    testCompileOnly(libs.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.jewel.int.ui.standalone)
    testImplementation(libs.compose.ui.test)
}

// these libraries are provided by the IDE, bundling another copy breaks the plugin at runtime
configurations.named { it in setOf("compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath") }.configureEach {
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-reflect")
    exclude(group = "org.slf4j", module = "slf4j-api")
}

// the IDE embeds kotlinx.serialization in its core, the plugin compiles against it but uses the IDE's copy
configurations.named { it in setOf("runtimeClasspath", "testRuntimeClasspath") }.configureEach {
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-serialization-core")
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-serialization-core-jvm")
}

// other coroutines modules, e.g. kotlinx-coroutines-test, must be binary compatible with the IDE's coroutines
configurations.named { it == "testRuntimeClasspath" || it == "testCompileClasspath" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlinx" && requested.name.startsWith("kotlinx-coroutines")) {
            useVersion(libs.versions.coroutines.get())
        }
    }
}
