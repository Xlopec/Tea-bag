package io.github.xlopec.tea.time.travel.plugin.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.xlopec.tea.time.travel.plugin.data.ComponentDebugState
import io.github.xlopec.tea.time.travel.plugin.data.NonEmptyComponentDebugState
import io.github.xlopec.tea.time.travel.plugin.data.StartedFromPairs
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotMeta1
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.environment.TestPlatform
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RemoveComponent
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.model.FilterOption
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.updateFilter
import io.github.xlopec.tea.time.travel.plugin.util.invoke
import io.github.xlopec.tea.time.travel.plugin.util.onCloseTabNode
import io.github.xlopec.tea.time.travel.plugin.util.setTestContent
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

class ComponentTabsTests {

    @get:Rule
    val rule = createComposeRule()

    private val platform = TestPlatform()

    @Test
    fun `when user closes a component with snapshots and confirms then the component is removed`() = rule {
        val messages = setPlugin()

        onCloseTabNode(WithSnapshots).performClick()
        awaitIdle()

        assertEquals(listOf(WithSnapshots), platform.removalConfirmations)
        assertEquals(listOf(RemoveComponent(WithSnapshots)), messages.filterIsInstance<RemoveComponent>())
    }

    @Test
    fun `when user closes a component with snapshots and declines then the component stays`() = rule {
        platform.confirmsRemoval = false
        val messages = setPlugin()

        onCloseTabNode(WithSnapshots).performClick()
        awaitIdle()

        assertEquals(emptyList(), messages.filterIsInstance<RemoveComponent>())
    }

    @Test
    fun `when user closes a component without snapshots then it's removed without asking`() = rule {
        val messages = setPlugin()

        onCloseTabNode(WithoutSnapshots).performClick()
        awaitIdle()

        assertEquals(emptyList(), platform.removalConfirmations)
        assertEquals(listOf(RemoveComponent(WithoutSnapshots)), messages.filterIsInstance<RemoveComponent>())
    }

    @Test
    fun `when user switches tabs then the filter shows the selected component's filter`() = rule {
        val first = ComponentDebugState(WithSnapshots).let { (id, component) -> id to component.updateFilter("first", false, FilterOption.SUBSTRING) }
        val second = ComponentDebugState(WithoutSnapshots).let { (id, component) -> id to component.updateFilter("second", false, FilterOption.SUBSTRING) }
        var state by mutableStateOf(StartedFromPairs(ValidTestSettings, listOf(first, second), WithSnapshots))

        setTestContent {
            CompositionLocalProvider(LocalPlatform provides platform) {
                Plugin(state) {}
            }
        }
        state = state.copy(debugger = state.debugger.copy(selectedComponent = WithoutSnapshots))
        awaitIdle()

        onNodeWithText("second").assertIsDisplayed()
    }

    private fun ComposeContentTestRule.setPlugin(): List<Message> {
        val messages = mutableListOf<Message>()
        val state: State = StartedFromPairs(
            ValidTestSettings,
            NonEmptyComponentDebugState(WithSnapshots, TestSnapshotMeta1),
            ComponentDebugState(WithoutSnapshots),
        )

        setTestContent {
            CompositionLocalProvider(LocalPlatform provides platform) {
                Plugin(state, messages::add)
            }
        }

        return messages
    }
}

private val WithSnapshots = ComponentId("with snapshots")
private val WithoutSnapshots = ComponentId("without snapshots")
