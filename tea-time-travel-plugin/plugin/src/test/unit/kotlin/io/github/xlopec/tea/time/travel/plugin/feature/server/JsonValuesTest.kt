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

import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import org.junit.Test

class JsonValuesTest {

    @Test
    fun `objects, maps, arrays and primitives become values and back`() {
        val json = Json.parseToJsonElement(
            """
            {
              "id": "1",
              "name": {"first": "John", "@type": "app.Name"},
              "photos": ["a", "b"],
              "age": 30,
              "rating": 4.50,
              "active": true,
              "avatar": null,
              "scores": {"x": 1},
              "@type": "app.User"
            }
            """,
        )

        assertEquals(json, json.toValue().toJsonElement())
    }

    @Test
    fun `numbers keep their json representation`() {
        assertEquals(NumberWrapper(BigDecimal("4.50")), Json.parseToJsonElement("4.50").toValue())
    }
}
