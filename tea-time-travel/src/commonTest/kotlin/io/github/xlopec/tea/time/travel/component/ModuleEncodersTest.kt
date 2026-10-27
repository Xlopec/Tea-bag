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

import kotlin.reflect.KClass
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class ModuleEncodersTest {

    private val encoders = Encoders<Any?, Any?, Any?>(listOf(KnownTypes))

    @Test
    fun `values of known classes and the values they hold are encoded by their encoders`() {
        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "name": "outer",
                  "inner": {"name": "inner", "inner": null, "@type": "Known"},
                  "@type": "Known"
                }
                """,
            ),
            encoders.state(Known("outer", Known("inner", null))),
        )
    }

    @Test
    fun `primitives and enums and collections and maps are encoded the way json represents them`() {
        assertEquals(
            Json.parseToJsonElement("""[1, "a", true, "c", null, "On", {"key": [2.5]}]"""),
            encoders.message(listOf(1, "a", true, 'c', null, Switch.On, mapOf("key" to setOf(2.5)))),
        )
    }

    @Test
    fun `values of unknown classes are encoded as their string representation`() {
        assertEquals(
            Json.parseToJsonElement("""{"@type": "Unknown", "value": "Unknown(id=1)"}"""),
            encoders.command(Unknown(1)),
        )
    }
}

private data class Known(
    val name: String,
    val inner: Known?,
)

private data class Unknown(
    val id: Int,
)

private enum class Switch { On }

private object KnownTypes : ModuleEncoders {
    override val types: Map<KClass<*>, TypeEncoder> = mapOf(
        Known::class to TypeEncoder { value, encode ->
            value as Known
            buildJsonObject {
                put("name", encode(value.name))
                put("inner", encode(value.inner))
                put("@type", JsonPrimitive("Known"))
            }
        },
    )
}
