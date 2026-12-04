package io.github.xlopec.tea.time.travel.fixture.app

import io.github.xlopec.tea.time.travel.fixture.feature.Details
import io.github.xlopec.tea.time.travel.fixture.feature.service.FeatureService
import io.github.xlopec.tea.time.travel.fixture.library.Plain
import io.github.xlopec.tea.time.travel.fixture.library.Point
import io.github.xlopec.tea.time.travel.fixture.library.Shape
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

    @Test
    fun `value classes of a library without the processor are encoded, its other classes as their string representation`() {
        assertEncoded(
            """
            {
              "shapes": [{"radius": 1, "@type": "$Library.Shape.Circle"}, {"@type": "$Library.Shape.Empty"}],
              "points": [{"x": 2, "@type": "$Library.Point"}],
              "plain": {"@type": "Plain", "value": "Plain(3)"},
              "pair": {"@type": "Pair", "value": "(4, 5)"},
              "@type": "$App.Drawing"
            }
            """,
            Drawing(listOf(Shape.Circle(1), Shape.Empty), listOf(Point(2, hidden = 9)), Plain(3), 4 to 5),
        )
    }

    @Test
    fun `classes generated code can't read are encoded by the runtime`() {
        assertEncoded("\"Red\"", Color.Red)
        assertEncoded("""{"name": "n", "@type": "$App.Owner"}""", Owner("n"))
        assertEncoded("""{"@type": "Local", "value": "Local(value=1)"}""", local())
    }

    private fun assertEncoded(
        expected: String,
        value: Any,
    ) = assertEquals(Json.parseToJsonElement(expected), encoders.state(value))
}

private const val App = "io.github.xlopec.tea.time.travel.fixture.app"
private const val Library = "io.github.xlopec.tea.time.travel.fixture.library"
