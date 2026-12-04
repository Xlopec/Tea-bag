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

import java.io.File
import java.nio.file.Paths
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider

const val CommitHashLength = 6

private const val RefTag = "refs/tags/"

val isCiEnv: Boolean
    get() = getenvSafe("CI")?.toBoolean() == true

val pluginReleaseChannels: Collection<String>
    get() = when (libraryVersion) {
        is Snapshot -> listOf("dev")
        is Alpha -> listOf("eap")
        is ReleaseCandidate -> listOf("rc")
        is Stable -> listOf()
    }

val tag: String?
    get() = getenvSafe("GITHUB_REF")
        ?.takeIf { tag -> tag.startsWith(RefTag) }
        ?.removePrefix(RefTag)

val commitSha: String?
    get() = getenvSafe("GITHUB_SHA")

val libraryVersion: Version
    get() = Version(tag, commitSha)

val Project.libsDir: Provider<out Directory>
    get() = layout.buildDirectory.map { it.dir("libs") }

val Project.distributionsDir: Provider<out Directory>
    get() = layout.buildDirectory.map { it.dir("distributions") }

val Project.artifactsDir: Provider<out Directory>
    get() = rootProject.layout.buildDirectory.map { it.dir("artifacts").dir(name) }

val Project.detektConfig: File
    get() = Paths.get(rootDir.path, "detekt", "detekt-config.yml").toFile()

val Project.detektBaseline: File
    get() = Paths.get(rootDir.path, "detekt", "detekt-baseline.xml").toFile()

val Project.metricsDir: Provider<out Directory>
    get() = layout.buildDirectory.map { it.dir("compose_metrics") }

val Project.testReportsDir: Provider<out Directory>
    get() = rootProject.layout.buildDirectory.map { it.dir("junit-reports").dir(project.name) }

val Project.htmlTestReportsDir: Provider<out Directory>
    get() = testReportsDir.map { it.dir("html") }

val Project.xmlTestReportsDir: Provider<out Directory>
    get() = testReportsDir.map { it.dir("xml") }

fun Project.ciVariable(
    name: String,
): String? = getenvSafe(name) ?: getPropertySafe(name)

fun getenvSafe(
    name: String,
): String? =
    System.getenv(name).takeUnless(CharSequence?::isNullOrEmpty)

private fun Project.getPropertySafe(
    name: String,
): String? =
    findProperty(name)?.toString().takeUnless(CharSequence?::isNullOrEmpty)
