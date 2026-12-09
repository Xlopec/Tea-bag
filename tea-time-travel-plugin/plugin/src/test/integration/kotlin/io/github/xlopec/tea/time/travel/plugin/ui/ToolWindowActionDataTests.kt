package io.github.xlopec.tea.time.travel.plugin.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.environment.TestPlatform
import io.github.xlopec.tea.time.travel.plugin.feature.server.StartServer
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.util.invoke
import io.github.xlopec.tea.time.travel.plugin.util.setTestContent
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.junit.Rule
import org.junit.Test

class ToolWindowActionDataTests {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `when plugin shows a state then tool window actions act on it`() = rule {
        val platform = TestPlatform()
        val actionData = ToolWindowActionData()
        val messages = mutableListOf<Message>()
        val state = State(ValidTestSettings)

        setTestContent {
            CompositionLocalProvider(LocalPlatform provides platform, LocalToolWindowActionData provides actionData) {
                Plugin(state, messages::add)
            }
        }
        awaitIdle()

        assertSame(state, actionData.state)

        actionData.handler(StartServer)
        actionData.openSettings()
        awaitIdle()

        assertEquals(StartServer, messages.last())
        assertEquals(1, platform.settingsOpened)
    }
}
