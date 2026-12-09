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

import dev.detekt.gradle.Detekt
import dev.detekt.gradle.DetektCreateBaselineTask

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.detekt)
    alias(libs.plugins.version.check)
}

version = libraryVersion.toVersionName()
group = "io.github.xlopec"

allprojects {
    apply {
        plugin("dev.detekt")
    }

    dependencies {
        detektPlugins(rootProject.libs.detekt.ktlint)
        detektPlugins(rootProject.libs.detekt.libraries)
    }

    tasks.withType<Test>().configureEach {
        configureOutputLocation(htmlTestReportsDir, xmlTestReportsDir)
    }

    detekt {
        parallel = true
        ignoreFailures = false
        buildUponDefaultConfig = true
        config.setFrom(detektConfig)
        baseline = detektBaseline
    }

    tasks.withType<Detekt>().configureEach {
        jvmTarget = "21"
        include("**/*.kt", "**/*.kts")
        exclude("resources/", "**/build/**", "**/test/java/**")
        setSource(files(projectDir))
        reports {
            checkstyle.required.set(false)
            sarif.required.set(false)
            markdown.required.set(false)
            html.required.set(true)
        }
    }

    tasks.register<DetektCreateBaselineTask>("detektProjectBaseline") {
        ignoreFailures.set(true)
        parallel.set(true)
        setSource(files(rootDir))
        config.setFrom(detektConfig)
        baseline.set(detektBaseline)
        include("**/*.kt", "**/*.kts")
        exclude("**/resources/**", "**/build/**")
    }

    tasks.register<Detekt>("detektFormat") {
        parallel = true
        autoCorrect = true
        ignoreFailures = false
        setSource(files(projectDir))
        include("**/*.kt", "**/*.kts")
        exclude("**/resources/**", "**/build/**")
        config.setFrom(detektConfig)
        baseline.set(detektBaseline)
    }
}
