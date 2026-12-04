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

package io.github.xlopec.tea.time.travel.component

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.reflect.KClass

/**
 * Encodes a value of one class, the values it holds, e.g. its properties, are encoded with the function it gets.
 * It's a plain function type, so the modules declaring generated encoders needn't depend on this library.
 */
public typealias TypeEncoder = (value: Any, encode: (Any?) -> JsonElement) -> JsonElement

/**
 * Creates encoders that encode a value depending on its runtime class: [types] encode the classes they know, json
 * represents primitives, enums, collections and maps natively, and values of any other class become their string
 * representation.
 *
 * @param types encoders by the class whose values they encode, e.g. one map per module declaring the classes
 * @param M message type
 * @param S state type
 * @param C command type
 */
public fun <M, S, C> Encoders(
    types: List<Map<KClass<*>, TypeEncoder>>,
): Encoders<M, S, C> = ClassEncoders(types.fold(mapOf()) { all, module -> all + module })

private class ClassEncoders(
    private val types: Map<KClass<*>, TypeEncoder>,
) : Encoders<Any?, Any?, Any?> {

    override fun message(
        message: Any?,
    ): JsonElement = encode(message)

    override fun state(
        state: Any?,
    ): JsonElement = encode(state)

    override fun command(
        command: Any?,
    ): JsonElement = encode(command)

    private fun encode(
        value: Any?,
    ): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Char -> JsonPrimitive(value.toString())
        is Enum<*> -> JsonPrimitive(value.name)
        else -> types[value::class]?.invoke(value, ::encode) ?: encodeStructure(value)
    }

    private fun encodeStructure(
        value: Any,
    ): JsonElement = when (value) {
        // ponytail: keys whose strings collide, e.g. 1 and "1", keep only the last entry; encode such maps as
        // key/value pairs if mixed key types ever show up in app state
        is Map<*, *> -> JsonObject(value.entries.associate { (key, item) -> key.toString() to encode(item) })
        is Iterable<*> -> JsonArray(value.map(::encode))
        is Array<*> -> JsonArray(value.map(::encode))
        else -> buildJsonObject {
            put(TypeKey, JsonPrimitive(value::class.simpleName))
            put("value", JsonPrimitive(value.toString()))
        }
    }
}
