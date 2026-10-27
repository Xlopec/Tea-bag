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

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.getContextualDescriptor
import kotlinx.serialization.descriptors.getPolymorphicDescriptors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.modules.SerializersModule

/**
 * Serializers of the types of a debuggable component. The debugger shows its messages, states and commands
 * encoded with them, along with the names of their types.
 *
 * @param message serializer of messages
 * @param state serializer of states
 * @param command serializer of commands
 * @param module serializers of contextual and polymorphic types the other serializers refer to
 * @param M message type
 * @param S state type
 * @param C command type
 */
public data class Serializers<M, S, C>(
    val message: KSerializer<M>,
    val state: KSerializer<S>,
    val command: KSerializer<C>,
    val module: SerializersModule = EmptySerializersModule(),
) {
    private val json = Json {
        serializersModule = module
        classDiscriminator = TypeKey
        encodeDefaults = true
        allowStructuredMapKeys = true
    }

    internal fun encodeMessage(
        message: M,
    ): JsonElement = encode(this.message, message)

    internal fun encodeState(
        state: S,
    ): JsonElement = encode(this.state, state)

    internal fun encodeCommand(
        command: C,
    ): JsonElement = encode(this.command, command)

    private fun <T> encode(
        serializer: KSerializer<T>,
        value: T,
    ) = json.encodeToJsonElement(serializer, value).withTypeNames(serializer.descriptor, module)
}

// the debugger names types by this key
internal const val TypeKey: String = "@type"

// the debugger shows the type of every object, while kotlinx.serialization names the polymorphic ones only
@OptIn(ExperimentalSerializationApi::class)
private fun JsonElement.withTypeNames(
    descriptor: SerialDescriptor,
    module: SerializersModule,
): JsonElement = when {
    descriptor.isInline -> withTypeNames(descriptor.getElementDescriptor(0), module)
    descriptor.kind == SerialKind.CONTEXTUAL -> module.getContextualDescriptor(descriptor)?.let { withTypeNames(it, module) } ?: this
    this is JsonObject -> withObjectTypeNames(descriptor, module)
    this is JsonArray && descriptor.kind == StructureKind.LIST ->
        JsonArray(map { element -> element.withTypeNames(descriptor.getElementDescriptor(0), module) })
    else -> this
}

private fun JsonObject.withObjectTypeNames(
    descriptor: SerialDescriptor,
    module: SerializersModule,
): JsonObject = when (descriptor.kind) {
    is PolymorphicKind -> actualDescriptor(descriptor, module)?.let { withObjectTypeNames(it, module) } ?: this
    StructureKind.CLASS, StructureKind.OBJECT -> JsonObject(
        mapValues { (name, value) -> descriptor.elementDescriptor(name)?.let { value.withTypeNames(it, module) } ?: value } +
            (TypeKey to JsonPrimitive(descriptor.serialName)),
    )
    StructureKind.MAP -> JsonObject(mapValues { (_, value) -> value.withTypeNames(descriptor.getElementDescriptor(1), module) })
    else -> this
}

// a polymorphic value names its actual type, which tells the descriptor of its properties
@OptIn(ExperimentalSerializationApi::class)
private fun JsonObject.actualDescriptor(
    descriptor: SerialDescriptor,
    module: SerializersModule,
): SerialDescriptor? {
    val name = (this[TypeKey] as? JsonPrimitive)?.content ?: return null
    val candidates = if (descriptor.kind == PolymorphicKind.SEALED) {
        descriptor.getElementDescriptor(1).elementDescriptors
    } else {
        module.getPolymorphicDescriptors(descriptor)
    }

    return candidates.firstOrNull { candidate -> candidate.serialName == name }
}

private fun SerialDescriptor.elementDescriptor(
    name: String,
): SerialDescriptor? = getElementIndex(name).takeIf { index -> index >= 0 }?.let(::getElementDescriptor)
