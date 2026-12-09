package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties.StateDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import io.github.xlopec.tea.time.travel.plugin.data.StartedTestServerStub
import io.github.xlopec.tea.time.travel.plugin.data.TestComponentId1
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId1
import io.github.xlopec.tea.time.travel.plugin.data.TestTimestamp1
import io.github.xlopec.tea.time.travel.plugin.data.TestUserValue
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.environment.TestPlatform
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.PreviewSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ReplaySnapshotMessage
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RestartFromSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ResumeLive
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.Debugger
import io.github.xlopec.tea.time.travel.plugin.model.FilteredSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.ui.LocalPlatform
import io.github.xlopec.tea.time.travel.plugin.ui.LocalToolWindowActionData
import io.github.xlopec.tea.time.travel.plugin.ui.ToolWindowActionData
import io.github.xlopec.tea.time.travel.plugin.util.invoke
import io.github.xlopec.tea.time.travel.plugin.util.setTestContent
import kotlin.test.assertEquals
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Rule
import org.junit.Test

class TimeTravelActionsTests {

    @get:Rule
    val rule = createComposeRule()

    private val platform = TestPlatform()

    @Test
    fun `when user previews a snapshot then plugin asks the app to preview it`() = rule {
        val messages = setComponent()

        pick("Preview in app")

        assertEquals(PreviewSnapshot(TestComponentId1, TestSnapshotId1), messages.last())
    }

    @Test
    fun `when user restarts from a snapshot then plugin asks the app to restart without its commands`() = rule {
        val messages = setComponent()

        pick("Restart from here")

        assertEquals(RestartFromSnapshot(TestComponentId1, TestSnapshotId1, rerunCommands = false), messages.last())
    }

    @Test
    fun `when user restarts from a snapshot re-running commands then plugin asks the app to restart with them`() = rule {
        val messages = setComponent()

        pick("Restart from here and re-run commands")

        assertEquals(RestartFromSnapshot(TestComponentId1, TestSnapshotId1, rerunCommands = true), messages.last())
    }

    @Test
    fun `when user replays a snapshot's message then plugin asks the app to apply it`() = rule {
        val messages = setComponent()

        pick("Replay message")

        assertEquals(ReplaySnapshotMessage(TestComponentId1, TestSnapshotId1), messages.last())
    }

    @Test
    fun `when server is stopped then snapshot popup has no time travel actions`() = rule {
        setComponent(state = State(debugger = TestDebugger()))

        onNodeWithTag(Tag(TestMeta)).performMouseInput { rightClick() }

        assertEquals(listOf("Delete all", "Delete"), platform.popups.last().map(PopupItem::text))
    }

    @Test
    fun `when component previews a snapshot then plugin tells that app input is ignored and offers resuming`() = rule {
        val messages = setComponent(state = State(TestDebugger(previewing = TestSnapshotId1), StartedTestServerStub))

        onNodeWithText(PreviewNotice).assertExists()
        onNodeWithText("Resume").performClick()
        awaitIdle()

        assertEquals(ResumeLive(TestComponentId1), messages.last())
    }

    @Test
    fun `when component previews a snapshot then plugin marks that snapshot`() = rule {
        setComponent(state = State(TestDebugger(previewing = TestSnapshotId1), StartedTestServerStub))

        onNodeWithTag(Tag(TestMeta)).assert(SemanticsMatcher.expectValue(StateDescription, "Previewed in app"))
    }

    @Test
    fun `when component shows its live timeline then plugin shows no preview notice`() = rule {
        setComponent()

        onNodeWithText(PreviewNotice).assertDoesNotExist()
        onNodeWithText("Resume").assertDoesNotExist()
        onNodeWithTag(Tag(TestMeta)).assert(SemanticsMatcher.keyNotDefined(StateDescription))
    }

    @Test
    fun `when user opens a snapshot popup then its items show the shortcuts of their actions`() = rule {
        setComponent()

        onNodeWithTag(Tag(TestMeta)).performMouseInput { rightClick() }

        assertEquals(
            listOf(
                "TeaTimeTravel.RemoveAllSnapshots",
                "TeaTimeTravel.RemoveSnapshot",
                "TeaTimeTravel.PreviewSnapshot",
                "TeaTimeTravel.RestartFromSnapshot",
                "TeaTimeTravel.RestartFromSnapshotRerunningCommands",
                "TeaTimeTravel.ReplaySnapshotMessage",
            ),
            platform.popups.last().map(PopupItem::shortcutActionId),
        )
    }

    @Test
    fun `when user clicks a snapshot then tool window actions act on it`() = rule {
        val actionData = ToolWindowActionData()
        setComponent(actionData = actionData)

        onNodeWithTag(Tag(TestMeta)).performClick()
        awaitIdle()

        assertEquals(setOf(TestSnapshotId1), actionData.focusedSnapshots)
    }

    @Test
    fun `when snapshots lose focus then tool window actions have no snapshot to act on`() = rule {
        val actionData = ToolWindowActionData()
        setComponent(actionData = actionData)

        onNodeWithTag(Tag(TestMeta)).performClick()
        onNode(hasSetTextAction()).performClick()
        awaitIdle()

        assertEquals(emptySet(), actionData.focusedSnapshots)
    }

    private suspend fun ComposeContentTestRule.pick(
        action: String,
    ) {
        onNodeWithTag(Tag(TestMeta)).performMouseInput { rightClick() }
        platform.popups.last().single { item -> item.text == action }.onClick()
        awaitIdle()
    }

    private fun ComposeContentTestRule.setComponent(
        state: State = State(TestDebugger(), StartedTestServerStub),
        actionData: ToolWindowActionData = ToolWindowActionData(),
    ): List<Message> {
        val messages = mutableListOf<Message>()

        setTestContent {
            CompositionLocalProvider(LocalPlatform provides platform, LocalToolWindowActionData provides actionData) {
                Component(state, state.debugger.components.getValue(TestComponentId1), messages::add)
            }
        }

        return messages
    }
}

private const val PreviewNotice = "Previewing a snapshot, app input is ignored"
private val TestMeta = SnapshotMeta(TestSnapshotId1, TestTimestamp1)

private fun TestDebugger(
    previewing: SnapshotId? = null,
) = Debugger(
    settings = ValidTestSettings,
    components = persistentMapOf(
        TestComponentId1 to DebuggableComponent(
            id = TestComponentId1,
            state = TestUserValue,
            snapshots = persistentListOf(OriginalSnapshot(TestMeta, StringWrapper("message"), TestUserValue, CollectionWrapper())),
            filteredSnapshots = persistentListOf(FilteredSnapshot(TestMeta, StringWrapper("message"), TestUserValue, CollectionWrapper())),
            previewing = previewing,
        ),
    ),
)
