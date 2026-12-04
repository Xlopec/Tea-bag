package io.github.xlopec.tea.time.travel.plugin.ui

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CustomizedDataContext
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.KeyboardShortcut
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.xdebugger.impl.ui.tree.XDebuggerTree
import io.github.xlopec.tea.time.travel.plugin.data.InvalidTestSettings
import io.github.xlopec.tea.time.travel.plugin.data.NonEmptyComponentDebugState
import io.github.xlopec.tea.time.travel.plugin.data.StartedFromPairs
import io.github.xlopec.tea.time.travel.plugin.data.TestComponentId1
import io.github.xlopec.tea.time.travel.plugin.data.TestComponentId2
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId1
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId2
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotMeta1
import io.github.xlopec.tea.time.travel.plugin.data.TestTimestamp2
import io.github.xlopec.tea.time.travel.plugin.data.TestUserValue
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.PreviewSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RemoveAllSnapshots
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RemoveSnapshots
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ReplaySnapshotMessage
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RestartFromSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ResumeLive
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.SelectComponent
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.StateTree
import io.github.xlopec.tea.time.travel.plugin.feature.server.StartServer
import io.github.xlopec.tea.time.travel.plugin.feature.server.StopServer
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.awt.datatransfer.DataFlavor
import javax.swing.JPanel
import javax.swing.KeyStroke
import kotlin.test.assertTrue

class ToolWindowActionsTest : BasePlatformTestCase() {

    fun `test preview in app is bound to Space`() {
        assertEquals(listOf(Shortcut("SPACE")), shortcuts(DefaultKeymap, "TeaTimeTravel.PreviewSnapshot"))
        assertEquals(listOf(Shortcut("SPACE")), shortcuts(MacKeymap, "TeaTimeTravel.PreviewSnapshot"))
    }

    fun `test preview in app asks the app to preview the focused snapshot`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.PreviewSnapshot", ActionData(StartedState, messages, TestSnapshotId1))

        assertEquals(listOf<Message>(PreviewSnapshot(TestComponentId1, TestSnapshotId1)), messages)
    }

    fun `test preview in app is disabled without a focused snapshot`() {
        assertFalse(isEnabled("TeaTimeTravel.PreviewSnapshot", ActionData(StartedState, focusedSnapshot = null)))
    }

    fun `test time travel actions are disabled while the server is stopped`() {
        val stopped = ActionData(State(PreviewingState.debugger), focusedSnapshot = TestSnapshotId1)

        TimeTravelActionIds.forEach { id -> assertFalse(id, isEnabled(id, stopped)) }
    }

    fun `test restart from here is bound to the rerun keys`() {
        assertEquals(listOf(Shortcut("control F5")), shortcuts(DefaultKeymap, "TeaTimeTravel.RestartFromSnapshot"))
        assertEquals(listOf(Shortcut("meta R")), shortcuts(MacKeymap, "TeaTimeTravel.RestartFromSnapshot"))
    }

    fun `test restart from here asks the app to restart from the focused snapshot without its commands`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.RestartFromSnapshot", ActionData(StartedState, messages, TestSnapshotId1))

        assertEquals(listOf<Message>(RestartFromSnapshot(TestComponentId1, TestSnapshotId1, rerunCommands = false)), messages)
    }

    fun `test restart re-running commands is bound to the rerun keys with Shift`() {
        assertEquals(listOf(Shortcut("control shift F5")), shortcuts(DefaultKeymap, "TeaTimeTravel.RestartFromSnapshotRerunningCommands"))
        assertEquals(listOf(Shortcut("meta shift R")), shortcuts(MacKeymap, "TeaTimeTravel.RestartFromSnapshotRerunningCommands"))
    }

    fun `test restart re-running commands asks the app to restart from the focused snapshot with its commands`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.RestartFromSnapshotRerunningCommands", ActionData(StartedState, messages, TestSnapshotId1))

        assertEquals(listOf<Message>(RestartFromSnapshot(TestComponentId1, TestSnapshotId1, rerunCommands = true)), messages)
    }

    fun `test replay message is bound to Alt+R`() {
        assertEquals(listOf(Shortcut("alt R")), shortcuts(DefaultKeymap, "TeaTimeTravel.ReplaySnapshotMessage"))
        assertEquals(listOf(Shortcut("alt R")), shortcuts(MacKeymap, "TeaTimeTravel.ReplaySnapshotMessage"))
    }

    fun `test replay message asks the app to apply the focused snapshot's message`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.ReplaySnapshotMessage", ActionData(StartedState, messages, TestSnapshotId1))

        assertEquals(listOf<Message>(ReplaySnapshotMessage(TestComponentId1, TestSnapshotId1)), messages)
    }

    fun `test resume is bound to the resume program keys`() {
        assertEquals(listOf(Shortcut("F9")), shortcuts(DefaultKeymap, "TeaTimeTravel.ResumeLive"))
        assertEquals(setOf(Shortcut("F9"), Shortcut("meta alt R")), shortcuts(MacKeymap, "TeaTimeTravel.ResumeLive").toSet())
    }

    fun `test resume asks the previewing app to resume its live timeline`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.ResumeLive", ActionData(PreviewingState, messages, focusedSnapshot = null))

        assertEquals(listOf<Message>(ResumeLive(TestComponentId1)), messages)
    }

    fun `test resume is disabled while the app shows its live timeline`() {
        assertFalse(isEnabled("TeaTimeTravel.ResumeLive", ActionData(StartedState, focusedSnapshot = null)))
    }

    fun `test delete is bound to Delete and to Backspace on macOS`() {
        assertEquals(listOf(Shortcut("DELETE")), shortcuts(DefaultKeymap, "TeaTimeTravel.RemoveSnapshot"))
        assertEquals(setOf(Shortcut("DELETE"), Shortcut("BACK_SPACE")), shortcuts(MacKeymap, "TeaTimeTravel.RemoveSnapshot").toSet())
    }

    fun `test delete removes the focused snapshot even while the server is stopped`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.RemoveSnapshot", ActionData(State(StartedState.debugger), messages, TestSnapshotId1))

        assertEquals(listOf<Message>(RemoveSnapshots(TestComponentId1, TestSnapshotId1)), messages)
    }

    fun `test delete removes all the focused snapshots`() {
        val messages = mutableListOf<Message>()
        val data = ActionData(TwoSnapshotsState, messages, focusedSnapshot = null).apply { focusedSnapshots = setOf(TestSnapshotId1, TestSnapshotId2) }

        perform("TeaTimeTravel.RemoveSnapshot", data)

        assertEquals(listOf<Message>(RemoveSnapshots(TestComponentId1, setOf(TestSnapshotId1, TestSnapshotId2))), messages)
    }

    fun `test time travel actions are disabled for several focused snapshots`() {
        val data = ActionData(TwoSnapshotsState, focusedSnapshot = null).apply { focusedSnapshots = setOf(TestSnapshotId1, TestSnapshotId2) }

        TimeTravelActionIds.filter { id -> id != "TeaTimeTravel.ResumeLive" }.forEach { id -> assertFalse(id, isEnabled(id, data)) }
    }

    fun `test delete all is bound to Delete with the platform modifier`() {
        assertEquals(listOf(Shortcut("control DELETE")), shortcuts(DefaultKeymap, "TeaTimeTravel.RemoveAllSnapshots"))
        assertEquals(listOf(Shortcut("meta BACK_SPACE")), shortcuts(MacKeymap, "TeaTimeTravel.RemoveAllSnapshots"))
    }

    fun `test delete all removes the snapshots of the focused tree even while the server is stopped`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.RemoveAllSnapshots", ActionData(State(StartedState.debugger), messages, TestSnapshotId1))

        assertEquals(listOf<Message>(RemoveAllSnapshots(TestComponentId1)), messages)
    }

    fun `test start server is bound to the run keys`() {
        assertEquals(listOf(Shortcut("shift F10")), shortcuts(DefaultKeymap, "TeaTimeTravel.StartServer"))
        assertEquals(listOf(Shortcut("control R")), shortcuts(MacKeymap, "TeaTimeTravel.StartServer"))
    }

    fun `test start server starts the stopped server`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.StartServer", ActionData(State(StartedState.debugger), messages, focusedSnapshot = null))

        assertEquals(listOf<Message>(StartServer), messages)
    }

    fun `test start server is disabled while the server runs or its settings are invalid`() {
        assertFalse(isEnabled("TeaTimeTravel.StartServer", ActionData(StartedState, focusedSnapshot = null)))
        assertFalse(isEnabled("TeaTimeTravel.StartServer", ActionData(State(InvalidTestSettings), focusedSnapshot = null)))
    }

    fun `test stop server is bound to the stop keys`() {
        assertEquals(listOf(Shortcut("control F2")), shortcuts(DefaultKeymap, "TeaTimeTravel.StopServer"))
        assertEquals(listOf(Shortcut("meta F2")), shortcuts(MacKeymap, "TeaTimeTravel.StopServer"))
    }

    fun `test stop server stops the running server`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.StopServer", ActionData(StartedState, messages, focusedSnapshot = null))

        assertEquals(listOf<Message>(StopServer), messages)
    }

    fun `test stop server is disabled while the server is stopped`() {
        assertFalse(isEnabled("TeaTimeTravel.StopServer", ActionData(State(StartedState.debugger), focusedSnapshot = null)))
    }

    fun `test session and settings actions have no default shortcuts`() {
        listOf("TeaTimeTravel.ImportSession", "TeaTimeTravel.ExportSession", "TeaTimeTravel.OpenSettings").forEach { id ->
            assertEquals(id, listOf<KeyboardShortcut>(), shortcuts(DefaultKeymap, id))
            assertEquals(id, listOf<KeyboardShortcut>(), shortcuts(MacKeymap, id))
        }
    }

    fun `test import session asks the tool window to import a session`() {
        var imports = 0

        perform("TeaTimeTravel.ImportSession", ActionData(State(ValidTestSettings), focusedSnapshot = null).apply { importSession = { imports++ } })

        assertEquals(1, imports)
    }

    fun `test export session asks the tool window to export the sessions`() {
        var exports = 0

        perform("TeaTimeTravel.ExportSession", ActionData(StartedState, focusedSnapshot = null).apply { exportSession = { exports++ } })

        assertEquals(1, exports)
    }

    fun `test export session is disabled without components`() {
        assertFalse(isEnabled("TeaTimeTravel.ExportSession", ActionData(State(ValidTestSettings), focusedSnapshot = null)))
    }

    fun `test open settings asks the tool window to open the plugin settings`() {
        var opened = 0

        perform("TeaTimeTravel.OpenSettings", ActionData(State(ValidTestSettings), focusedSnapshot = null).apply { openSettings = { opened++ } })

        assertEquals(1, opened)
    }

    fun `test copy copies the value selected in the focused snapshot tree`() {
        val panel = ToolWindowPanel(JPanel(), ToolWindowActionData().apply { copyText = "value" }, testRootDisposable)
        val context = context(panel)

        PlatformDataKeys.COPY_PROVIDER.getData(context)!!.performCopy(context)

        assertEquals("value", CopyPasteManager.getInstance().getContents<String>(DataFlavor.stringFlavor))
    }

    fun `test copy leaves the state tree to its own copy action`() {
        val panel = ToolWindowPanel(JPanel(), ToolWindowActionData().apply { copyText = "value" }, testRootDisposable)
        val provider = PlatformDataKeys.COPY_PROVIDER.getData(context(panel))!!
        val stateTree = StateTree(project)
        Disposer.register(testRootDisposable, stateTree)

        assertFalse(provider.isCopyEnabled(SimpleDataContext.builder().add(XDebuggerTree.XDEBUGGER_TREE_KEY, stateTree).build()))
    }

    fun `test copy is unavailable without a selected value`() {
        val panel = ToolWindowPanel(JPanel(), ToolWindowActionData(), testRootDisposable)

        assertNull(PlatformDataKeys.COPY_PROVIDER.getData(context(panel)))
    }

    fun `test jump to type source is bound to the debugger's jump to type source keys`() {
        assertEquals(shortcuts(DefaultKeymap, "XDebugger.JumpToTypeSource"), shortcuts(DefaultKeymap, "TeaTimeTravel.JumpToStateTypeSource"))
        assertEquals(listOf(Shortcut("shift F4")), shortcuts(DefaultKeymap, "TeaTimeTravel.JumpToStateTypeSource"))
    }

    fun `test jump to type source is enabled for an object selected in the snapshot tree`() {
        val data = ActionData(StartedState, focusedSnapshot = TestSnapshotId1).apply { sourceType = TestUserValue.type }

        assertTrue(isEnabled("TeaTimeTravel.JumpToStateTypeSource", data))
    }

    fun `test jump to type source is disabled without a selected object`() {
        assertFalse(isEnabled("TeaTimeTravel.JumpToStateTypeSource", ActionData(StartedState, focusedSnapshot = TestSnapshotId1)))
    }

    fun `test show context menu is bound to the context menu key and to Shift F10 on macOS`() {
        assertEquals(listOf(Shortcut("CONTEXT_MENU")), shortcuts(DefaultKeymap, "TeaTimeTravel.ShowTreePopup"))
        assertEquals(listOf(Shortcut("CONTEXT_MENU"), Shortcut("shift F10")), shortcuts(MacKeymap, "TeaTimeTravel.ShowTreePopup"))
    }

    fun `test show context menu opens the snapshot tree's context menu`() {
        var shown = 0

        perform("TeaTimeTravel.ShowTreePopup", ActionData(StartedState, focusedSnapshot = TestSnapshotId1).apply { showPopup = { shown++ } })

        assertEquals(1, shown)
    }

    fun `test show context menu leaves the state tree to its own context menu`() {
        val data = ActionData(StartedState, focusedSnapshot = TestSnapshotId1).apply { showPopup = {} }
        val stateTree = StateTree(project)
        Disposer.register(testRootDisposable, stateTree)

        assertFalse(isEnabled("TeaTimeTravel.ShowTreePopup", data, stateTree))
    }

    fun `test next and previous component are bound to the IDE's next and previous tab keys`() {
        assertEquals(shortcuts(DefaultKeymap, "NextTab"), shortcuts(DefaultKeymap, "TeaTimeTravel.SelectNextComponent"))
        assertEquals(shortcuts(MacKeymap, "PreviousTab"), shortcuts(MacKeymap, "TeaTimeTravel.SelectPreviousComponent"))
    }

    fun `test next component selects the following component and wraps around`() {
        val messages = mutableListOf<Message>()
        val state = TwoComponentsState

        perform("TeaTimeTravel.SelectNextComponent", ActionData(state, messages, focusedSnapshot = null))
        perform("TeaTimeTravel.SelectNextComponent", ActionData(state.selecting(TestComponentId2), messages, focusedSnapshot = null))

        assertEquals(listOf<Message>(SelectComponent(TestComponentId2), SelectComponent(TestComponentId1)), messages)
    }

    fun `test previous component selects the preceding component and wraps around`() {
        val messages = mutableListOf<Message>()

        perform("TeaTimeTravel.SelectPreviousComponent", ActionData(TwoComponentsState, messages, focusedSnapshot = null))

        assertEquals(listOf<Message>(SelectComponent(TestComponentId2)), messages)
    }

    fun `test next and previous component are disabled with a single component`() {
        assertFalse(isEnabled("TeaTimeTravel.SelectNextComponent", ActionData(StartedState, focusedSnapshot = null)))
        assertFalse(isEnabled("TeaTimeTravel.SelectPreviousComponent", ActionData(StartedState, focusedSnapshot = null)))
    }

    fun `test deleting is disabled without a focused snapshot`() {
        listOf("TeaTimeTravel.RemoveSnapshot", "TeaTimeTravel.RemoveAllSnapshots").forEach { id ->
            assertFalse(id, isEnabled(id, ActionData(StartedState, focusedSnapshot = null)))
        }
    }

    fun `test preview in app leaves keys pressed in the state tree to it`() {
        val stateTree = StateTree(project)
        Disposer.register(testRootDisposable, stateTree)

        assertFalse(isEnabled("TeaTimeTravel.PreviewSnapshot", ActionData(StartedState, focusedSnapshot = TestSnapshotId1), stateTree))
    }
}

private const val DefaultKeymap = "\$default"
private const val MacKeymap = "Mac OS X 10.5+"

private val TimeTravelActionIds = listOf(
    "TeaTimeTravel.PreviewSnapshot",
    "TeaTimeTravel.RestartFromSnapshot",
    "TeaTimeTravel.RestartFromSnapshotRerunningCommands",
    "TeaTimeTravel.ReplaySnapshotMessage",
    "TeaTimeTravel.ResumeLive",
)

private val TestComponent = NonEmptyComponentDebugState(TestComponentId1, TestSnapshotMeta1).second
private val StartedState = StartedFromPairs(ValidTestSettings, TestComponentId1 to TestComponent)
private val TwoSnapshotsState = StartedFromPairs(
    ValidTestSettings,
    TestComponentId1 to TestComponent.copy(
        snapshots = TestComponent.snapshots.add(TestComponent.snapshots.first().copy(meta = SnapshotMeta(TestSnapshotId2, TestTimestamp2))),
    ),
)
private val TwoComponentsState = StartedFromPairs(
    ValidTestSettings,
    TestComponentId1 to TestComponent,
    TestComponentId2 to TestComponent.copy(id = TestComponentId2),
)

private fun State.selecting(
    id: ComponentId,
) = copy(debugger = debugger.copy(selectedComponent = id))

private val PreviewingState = StartedFromPairs(ValidTestSettings, TestComponentId1 to TestComponent.copy(previewing = TestSnapshotId1))

@Suppress("TestFunctionName")
private fun ActionData(
    state: State,
    messages: MutableList<Message> = mutableListOf(),
    focusedSnapshot: SnapshotId?,
) = ToolWindowActionData().apply {
    this.state = state
    this.handler = { message -> messages += message }
    this.focusedSnapshots = setOfNotNull(focusedSnapshot)
}

@Suppress("TestFunctionName")
private fun Shortcut(
    keyStroke: String,
) = KeyboardShortcut(KeyStroke.getKeyStroke(keyStroke), null)

private fun shortcuts(
    keymap: String,
    actionId: String,
) = KeymapManager.getInstance().getKeymap(keymap)!!.getShortcuts(actionId).toList()

private fun context(
    panel: ToolWindowPanel,
) = CustomizedDataContext.withSnapshot(DataContext.EMPTY_CONTEXT) { sink -> panel.uiDataSnapshot(sink) }

private fun event(
    actionId: String,
    data: ToolWindowActionData,
    focusedStateTree: XDebuggerTree? = null,
) = TestActionEvent.createTestEvent(
    ActionManager.getInstance().getAction(actionId),
    SimpleDataContext.builder()
        .add(ToolWindowActionDataKey, data)
        .add(XDebuggerTree.XDEBUGGER_TREE_KEY, focusedStateTree)
        .build(),
)

private fun isEnabled(
    actionId: String,
    data: ToolWindowActionData,
    focusedStateTree: XDebuggerTree? = null,
): Boolean {
    val event = event(actionId, data, focusedStateTree)
    ActionManager.getInstance().getAction(actionId).update(event)
    return event.presentation.isEnabled
}

private fun perform(
    actionId: String,
    data: ToolWindowActionData,
) {
    val event = event(actionId, data)
    val action = ActionManager.getInstance().getAction(actionId)
    action.update(event)
    assertTrue(event.presentation.isEnabled)
    action.actionPerformed(event)
}
