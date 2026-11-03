package io.github.xlopec.tea.time.travel.fixture.common

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class CommonEncodersTest {

    @Test
    fun `common code encodes values of classes another multiplatform module declares`() {
        assertEquals(
            Json.parseToJsonElement(
                """{"last": {"query": "q", "@type": "$Package.Search"}, "@type": "$Package.CommonState"}""",
            ),
            commonEncoders().state(CommonState(Search("q"))),
        )
    }
}

private const val Package = "io.github.xlopec.tea.time.travel.fixture.common"
