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
package io.github.xlopec.tea.time.travel.encoders

// comma separated patterns of qualified class names, * stands for anything within one segment, ** for any segments
internal class NamePatterns(
    patterns: String,
) {
    private val regexes = patterns.split(',').map(String::trim).filter(String::isNotEmpty).map(::toRegex)

    // every segment is matched with the dot after it, so a whole ** segment can stand for no segments at all
    fun matches(
        name: String,
    ): Boolean = regexes.any { regex -> regex.matches("$name.") }
}

private fun toRegex(
    pattern: String,
): Regex = Regex(
    pattern.split('.').joinToString("") { segment ->
        if (segment == "**") {
            "(?:.*\\.)?"
        } else {
            segment.split("**").joinToString(".*") { part ->
                part.split('*').joinToString("[^.]*") { literal -> Regex.escape(literal).takeUnless { literal.isEmpty() }.orEmpty() }
            } + "\\."
        }
    },
)
