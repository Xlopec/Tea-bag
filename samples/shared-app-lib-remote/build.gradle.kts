/*
 * MIT License
 *
 * Copyright (c) 2026. Maksym Oliinyk.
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

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("multiplatform-convention")
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

kotlin {
    explicitApi()

    compilerOptions {
        optIn.addAll(
            "kotlinx.serialization.ExperimentalSerializationApi",
            "io.github.xlopec.tea.core.ExperimentalTeaApi",
        )
    }

    android {
        compileSdk = 37
        minSdk = 23
        namespace = "io.github.xlopec.shared.remote"
        enableCoreLibraryDesugaring = true

        withHostTest {}

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }

        optimization {
            consumerKeepRules.apply {
                publish = true
                file("proguard-rules.pro")
            }
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        // replaces shared-app-lib's framework in the app's Remote configuration, Swift imports the same module
        iosTarget.binaries.framework {
            baseName = "SharedAppLib"
            isStatic = true
            binaryOption("bundleId", "io.github.xlopec.shared")
            export(projects.samples.sharedAppLib)
        }
    }

    sourceSets {
        commonMain {
            dependencies {
                api(projects.teaTimeTravel)
                api(projects.samples.sharedAppLib)
                implementation(libs.ktor.http)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
        androidMain {
            dependencies {
                implementation(libs.compose.activity)
                implementation(libs.compose.material)
            }
        }
    }
}

tasks.named<TestReport>("allTests").configure {
    configureOutputLocation(testReportsDir("multiplatform"))
}

tasks.withType<Test>().configureEach {
    configureOutputLocation(testReportsDir(name, "html"), testReportsDir(name, "xml"))
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk)
    add("kspAndroid", projects.teaTimeTravelEncodersProcessor)
    add("kspIosArm64", projects.teaTimeTravelEncodersProcessor)
    add("kspIosSimulatorArm64", projects.teaTimeTravelEncodersProcessor)
}
