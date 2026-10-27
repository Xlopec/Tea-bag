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
 * Encodes the instances of one class, see [ModuleEncoders]
 */
public fun interface TypeEncoder {

    /**
     * Encodes [value], the values it holds, e.g. its properties, are encoded with [encode]
     */
    public fun encode(
        value: Any,
        encode: (Any?) -> JsonElement,
    ): JsonElement
}

/**
 * Encoders of the classes a module declares, usually generated
 */
public interface ModuleEncoders {

    /**
     * Encoders by the class whose instances they encode
     */
    public val types: Map<KClass<*>, TypeEncoder>
}

/**
 * Creates encoders that encode a value depending on its runtime class: [modules] encode the classes they know, json
 * represents primitives, enums, collections and maps natively, and values of any other class become their string
 * representation.
 *
 * @param modules encoders of the classes modules declare
 * @param M message type
 * @param S state type
 * @param C command type
 */
public fun <M, S, C> Encoders(
    modules: List<ModuleEncoders>,
): Encoders<M, S, C> = ClassEncoders(modules.fold(mapOf()) { types, module -> types + module.types })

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
        else -> types[value::class]?.encode(value, ::encode) ?: encodeStructure(value)
    }

    private fun encodeStructure(
        value: Any,
    ): JsonElement = when (value) {
        is Map<*, *> -> JsonObject(value.entries.associate { (key, item) -> key.toString() to encode(item) })
        is Iterable<*> -> JsonArray(value.map(::encode))
        is Array<*> -> JsonArray(value.map(::encode))
        else -> buildJsonObject {
            put(TypeKey, JsonPrimitive(value::class.simpleName))
            put("value", JsonPrimitive(value.toString()))
        }
    }
}
