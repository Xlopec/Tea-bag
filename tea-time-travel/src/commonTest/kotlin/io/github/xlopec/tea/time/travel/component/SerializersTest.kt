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

package io.github.xlopec.tea.time.travel.component

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class SerializersTest {

    private val serializers = Serializers(SampleMessage.serializer(), SampleState.serializer(), Int.serializer())

    @Test
    fun `state is encoded with the names of its types`() {
        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "counter": 0,
                  "tags": ["a", "b"],
                  "scores": {"x": 1},
                  "nested": {"value": "n", "@type": "$Package.SampleNested"},
                  "nothing": null,
                  "mode": "On",
                  "last": {"@type": "$Package.SampleReset"},
                  "@type": "$Package.SampleState"
                }
                """,
            ),
            serializers.encodeState(SampleState()),
        )
    }

    @Test
    fun `message of a sealed type is encoded with the names of its actual type and its properties' types`() {
        assertEquals(
            Json.parseToJsonElement(
                """{"nested": {"value": "m", "@type": "$Package.SampleNested"}, "@type": "$Package.SampleSet"}""",
            ),
            serializers.encodeMessage(SampleSet(SampleNested("m"))),
        )
    }

    @Test
    fun `primitive value is encoded as is`() {
        assertEquals(Json.parseToJsonElement("3"), serializers.encodeCommand(3))
    }
}

private const val Package = "io.github.xlopec.tea.time.travel.component"

@Serializable
private data class SampleState(
    val counter: Int = 0,
    val tags: List<String> = listOf("a", "b"),
    val scores: Map<String, Int> = mapOf("x" to 1),
    val nested: SampleNested = SampleNested("n"),
    val nothing: String? = null,
    val mode: SampleMode = SampleMode.On,
    val last: SampleMessage = SampleReset,
)

@Serializable
private data class SampleNested(
    val value: String,
)

@Serializable
private enum class SampleMode { On, }

@Serializable
private sealed interface SampleMessage

@Serializable
private data object SampleReset : SampleMessage

@Serializable
private data class SampleSet(
    val nested: SampleNested,
) : SampleMessage
