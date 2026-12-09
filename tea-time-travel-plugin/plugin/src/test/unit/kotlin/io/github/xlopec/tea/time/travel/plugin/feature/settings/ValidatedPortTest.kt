package io.github.xlopec.tea.time.travel.plugin.feature.settings

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ValidatedPortTest {

    @Test
    fun `ports outside the socket range are invalid input`() {
        listOf("0", "-1", "65536").forEach { input ->
            assertTrue(ValidatedPort(input).value.isLeft(), "$input passed validation")
        }
    }

    @Test
    fun `ports inside the socket range are valid`() {
        assertEquals(listOf(1, 65535), listOf("1", "65535").map { input -> ValidatedPort(input).value.getOrNull()?.value })
    }
}
