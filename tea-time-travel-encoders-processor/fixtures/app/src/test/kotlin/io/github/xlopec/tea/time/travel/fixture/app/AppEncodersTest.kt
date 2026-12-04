package io.github.xlopec.tea.time.travel.fixture.app

import io.github.xlopec.tea.time.travel.fixture.feature.Details
import io.github.xlopec.tea.time.travel.fixture.feature.Rename
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonPrimitive

class AppEncodersTest {

    private val encoders = AppEncoders()

    @Test
    fun `values of classes another module declares are encoded with their properties and type names`() {
        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "title": "fixture",
                  "last": {
                    "name": "renamed",
                    "details": {"tags": ["a"], "@type": "$Feature.Details"},
                    "@type": "$Feature.Rename"
                  },
                  "@type": "$App.AppState"
                }
                """,
            ),
            encoders.state(AppState("fixture", Rename("renamed", Details(listOf("a"))))),
        )
    }

    @Test
    fun `hand written encoders override generated ones`() {
        val encoders = AppEncoders(mapOf(Count::class to { value, _ -> JsonPrimitive("count ${(value as Count).value}") }))

        assertEquals(JsonPrimitive("count 1"), encoders.message(Count(1)))
        assertEquals(Json.parseToJsonElement("""{"@type": "$App.Refresh"}"""), encoders.command(Refresh))
    }

    @Test
    fun `values of classes the app module declares are encoded with their properties and type names`() {
        assertEquals(Json.parseToJsonElement("""{"value": 1, "@type": "$App.Count"}"""), encoders.message(Count(1)))
        assertEquals(Json.parseToJsonElement("""{"@type": "$App.Refresh"}"""), encoders.command(Refresh))
    }
}

private const val App = "io.github.xlopec.tea.time.travel.fixture.app"
private const val Feature = "io.github.xlopec.tea.time.travel.fixture.feature"
