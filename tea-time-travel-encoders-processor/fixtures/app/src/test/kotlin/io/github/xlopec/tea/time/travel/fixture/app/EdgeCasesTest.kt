package io.github.xlopec.tea.time.travel.fixture.app

import io.github.xlopec.tea.time.travel.fixture.feature.Details
import io.github.xlopec.tea.time.travel.fixture.feature.service.FeatureService
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class EdgeCasesTest {

    private val encoders = AnyEncoders()

    @Test
    fun `generic, nested and value classes are encoded with their properties`() {
        assertEncoded("""{"value": {"name": "n", "@type": "$App.Outer.Inner"}, "@type": "$App.Box"}""", Box(Outer.Inner("n")))
        assertEncoded("""{"raw": "id", "@type": "$App.Id"}""", Id("id"))
    }

    @Test
    fun `inherited properties are encoded, private, computed and delegated ones aren't`() {
        assertEncoded("""{"own": 2, "base": 1, "@type": "$App.Derived"}""", Derived(1, 2))
        assertEncoded("""{"shown": 1, "@type": "$App.Hidden"}""", Hidden(1, 2))
    }

    @Test
    fun `properties named after keywords are encoded`() {
        assertEncoded("""{"in": 1, "object": "o", "@type": "$App.Keywords"}""", Keywords(1, "o"))
    }

    @OptIn(ExperimentalFixture::class)
    @Test
    fun `values of types requiring an opt in are encoded`() {
        assertEncoded(
            """{"experimental": {"note": "n", "@type": "$App.Experimental"}, "@type": "$App.Holder"}""",
            Holder(Experimental("n")),
        )
    }

    @Test
    fun `properties deprecated with an error aren't encoded`() {
        assertEncoded("""{"kept": 1, "@type": "$App.Legacy"}""", @Suppress("DEPRECATION_ERROR") Legacy(1, 2))
    }

    @Test
    fun `classes a module excludes are encoded as their string representation`() {
        assertEncoded("""{"@type": "FeatureService", "value": "FeatureService(url)"}""", FeatureService("url"))
        assertEncoded("""{"tags": [], "@type": "io.github.xlopec.tea.time.travel.fixture.feature.Details"}""", Details(listOf()))
    }

    private fun assertEncoded(
        expected: String,
        value: Any,
    ) = assertEquals(Json.parseToJsonElement(expected), encoders.state(value))
}

private const val App = "io.github.xlopec.tea.time.travel.fixture.app"
