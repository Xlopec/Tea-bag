/*
 * Copyright (C) 2021. Maksym Oliinyk.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.xlopec.tea.time.travel.plugin.feature.server

import io.github.xlopec.tea.time.travel.plugin.model.BooleanWrapper
import io.github.xlopec.tea.time.travel.plugin.model.CharWrapper
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Null
import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Property
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.model.Value
import java.math.BigDecimal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

// objects without a type label are maps, e.g. Map<String, Int>
private val MapType = Type.of("Map")

private const val TypeKey = "@type"

internal fun Value.toJsonElement(): JsonElement =
    when (this) {
        is Null -> JsonNull
        is CollectionWrapper -> toJsonArray()
        is Ref -> toJsonElement()
        is NumberWrapper -> JsonPrimitive(value)
        is CharWrapper -> JsonPrimitive(value.toString())
        is StringWrapper -> JsonPrimitive(value)
        is BooleanWrapper -> JsonPrimitive(value)
    }

internal fun JsonElement.toValue(): Value =
    when (this) {
        // JsonNull is a primitive too
        JsonNull -> Null
        is JsonPrimitive -> toValue()
        is JsonArray -> toCollectionWrapper()
        is JsonObject -> toRef()
    }

internal fun Ref.toJsonElement(): JsonElement = buildJsonObject {
    if (type != MapType) {
        put(TypeKey, JsonPrimitive(type.name))
    }

    for (property in properties) {
        put(property.name, property.v.toJsonElement())
    }
}

internal fun CollectionWrapper.toJsonArray(): JsonArray = JsonArray(items.map(Value::toJsonElement))

internal fun JsonObject.toRef(): Ref {
    val entries = entries.filter { (key, _) -> key != TypeKey }
    // should be sorted to produce idempotent values
    val properties = entries.sortedBy { (key, _) -> key }.mapTo(LinkedHashSet(entries.size)) { (key, value) ->
        Property(key, value.toValue())
    }

    return Ref(this[TypeKey]?.jsonPrimitive?.content?.let(Type::of) ?: MapType, properties)
}

// a number keeps its exact json representation
internal fun JsonPrimitive.toValue(): Value = when {
    isString -> StringWrapper(content)
    else -> booleanOrNull?.let(BooleanWrapper::of) ?: NumberWrapper(BigDecimal(content))
}

internal fun Iterable<JsonElement>.toCollectionWrapper(): CollectionWrapper =
    CollectionWrapper(map { element -> element.toValue() })
