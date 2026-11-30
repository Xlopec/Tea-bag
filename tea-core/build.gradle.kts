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

import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("published-multiplatform-library-convention")
}

// see https://youtrack.jetbrains.com/issue/KT-35073
// https://youtrack.jetbrains.com/issue/KT-63142/Add-support-for-Gradle-Test-Fixtures-in-non-JVM-platforms
val prepareTestJar = tasks.register<Jar>("prepareTestJar") {
    from(sourceSets.named("jvmTest").get().output)
    archiveClassifier.set("test")
}

configurations {
    register("testOutput")
}

artifacts {
    add("testOutput", prepareTestJar)
}

// the IntelliJ plugin runs tea-core inside the IDE, so it builds against what the IDE bundles: its coroutines and
// its Kotlin stdlib. Apps resolving newer coroutines still get them, the version is a minimum
kotlin {
    enableAllTargets()

    compilerOptions {
        apiVersion.set(KotlinVersion.KOTLIN_2_2)
        optIn.addAll(
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
            "kotlinx.coroutines.FlowPreview",
            "kotlinx.coroutines.InternalCoroutinesApi",
            "io.github.xlopec.tea.core.InternalTeaApi",
            "io.github.xlopec.tea.core.ExperimentalTeaApi",
        )
    }

    sourceSets {

        commonMain {
            dependencies {
                api(libs.coroutines.core.ide)
            }
        }

        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.coroutines.test.ide)
                implementation(libs.turbine)
            }
        }
    }
}

// tests run on the IDE's coroutines too, test libraries such as turbine would bring newer ones
configurations.matching { configuration -> configuration.name.contains("test", ignoreCase = true) }.configureEach {
    resolutionStrategy.force(libs.coroutines.core.ide, libs.coroutines.test.ide)
}
