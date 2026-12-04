package io.github.xlopec.tea.time.travel.plugin.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.intellij.openapi.Disposable
import com.intellij.ide.CopyProvider
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.actionSystem.DataSink
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.actionSystem.UiDataProvider
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.xdebugger.impl.ui.tree.XDebuggerTree
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.SelectComponent
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.MessageHandler
import io.github.xlopec.tea.time.travel.plugin.feature.server.StartServer
import io.github.xlopec.tea.time.travel.plugin.feature.server.StopServer
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.model.canExport
import io.github.xlopec.tea.time.travel.plugin.model.canStart
import io.github.xlopec.tea.time.travel.plugin.model.isStarted
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

private val ToolWindowActionIds = listOf(
    "TeaTimeTravel.PreviewSnapshot",
    "TeaTimeTravel.RestartFromSnapshot",
    "TeaTimeTravel.RestartFromSnapshotRerunningCommands",
    "TeaTimeTravel.ReplaySnapshotMessage",
    "TeaTimeTravel.ResumeLive",
    "TeaTimeTravel.RemoveSnapshot",
    "TeaTimeTravel.RemoveAllSnapshots",
    "TeaTimeTravel.StartServer",
    "TeaTimeTravel.StopServer",
    "TeaTimeTravel.ImportSession",
    "TeaTimeTravel.ExportSession",
    "TeaTimeTravel.OpenSettings",
    "TeaTimeTravel.JumpToStateTypeSource",
    "TeaTimeTravel.ShowTreePopup",
    "TeaTimeTravel.SelectNextComponent",
    "TeaTimeTravel.SelectPreviousComponent",
)

// the IDE looks action data up in the Swing hierarchy, so the composition keeps what the tool window's actions act on here
internal class ToolWindowActionData {
    var state: State? = null
    var handler: MessageHandler = {}
    var focusedSnapshots: Set<SnapshotId> = emptySet()
    var copyText: String? = null
    var sourceType: Type? = null
    var showPopup: (() -> Unit)? = null
    var importSession: () -> Unit = {}
    var exportSession: () -> Unit = {}
    var openSettings: () -> Unit = {}
}

internal val ToolWindowActionDataKey = DataKey.create<ToolWindowActionData>("TeaTimeTravel.ToolWindowActionData")

internal val LocalToolWindowActionData = staticCompositionLocalOf<ToolWindowActionData?> { null }

// shortcuts registered on the panel win over the IDE's global ones while the tool window has focus, e.g. Resume Program's F9
internal class ToolWindowPanel(
    content: JComponent,
    private val actionData: ToolWindowActionData,
    parentDisposable: Disposable,
) : JPanel(BorderLayout()), UiDataProvider {

    init {
        add(content)
        ToolWindowActionIds.forEach { id -> ActionManager.getInstance().getAction(id).registerCustomShortcutSet(this, parentDisposable) }
    }

    override fun uiDataSnapshot(
        sink: DataSink,
    ) {
        sink[ToolWindowActionDataKey] = actionData
        actionData.copyText?.let { text -> sink[PlatformDataKeys.COPY_PROVIDER] = TextCopyProvider(text) }
    }
}

// backs the IDE's Copy action, so it copies in the keymap's Copy keys
private class TextCopyProvider(
    private val text: String,
) : CopyProvider {

    override fun getActionUpdateThread() = ActionUpdateThread.EDT

    override fun performCopy(
        dataContext: DataContext,
    ) = CopyPasteManager.copyTextToClipboard(text)

    // the state tree's own copy action handles the keys pressed in it
    override fun isCopyEnabled(
        dataContext: DataContext,
    ) = XDebuggerTree.getTree(dataContext) == null

    override fun isCopyVisible(
        dataContext: DataContext,
    ) = true
}

internal class ImportSessionAction : ToolWindowAction() {

    override fun operation(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): () -> Unit = data.importSession
}

internal class ExportSessionAction : ToolWindowAction() {

    override fun operation(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): (() -> Unit)? = data.exportSession.takeIf { state.canExport }
}

internal class OpenSettingsAction : ToolWindowAction() {

    override fun operation(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): () -> Unit = data.openSettings
}

internal class ShowTreePopupAction : ToolWindowAction() {

    // the state tree opens its own context menu
    override fun operation(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): (() -> Unit)? = data.showPopup.takeIf { XDebuggerTree.getTree(e) == null }
}

internal class SelectNextComponentAction : SelectAdjacentComponentAction(step = 1)

internal class SelectPreviousComponentAction : SelectAdjacentComponentAction(step = -1)

// goes round the component tabs
internal abstract class SelectAdjacentComponentAction(
    private val step: Int,
) : MessageAction() {

    override fun message(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): Message? {
        val ids = state.debugger.components.keys.toList()
        val index = ids.indexOf(state.debugger.selectedComponent)

        return if (ids.size < 2 || index < 0) null else SelectComponent(ids[(index + step).mod(ids.size)])
    }
}

internal class StartServerAction : MessageAction() {

    override fun message(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): Message? = StartServer.takeIf { state.canStart }
}

internal class StopServerAction : MessageAction() {

    override fun message(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): Message? = StopServer.takeIf { state.isStarted }
}

// the composition updates the data on the EDT, so the actions read it there
internal abstract class ToolWindowAction : DumbAwareAction() {

    override fun getActionUpdateThread() = ActionUpdateThread.EDT

    override fun update(
        e: AnActionEvent,
    ) {
        e.presentation.isEnabled = operation(e) != null
    }

    override fun actionPerformed(
        e: AnActionEvent,
    ) {
        operation(e)?.invoke()
    }

    private fun operation(
        e: AnActionEvent,
    ): (() -> Unit)? {
        val data = e.getData(ToolWindowActionDataKey) ?: return null
        val state = data.state ?: return null
        return operation(e, data, state)
    }

    // null disables the action
    protected abstract fun operation(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): (() -> Unit)?
}

internal abstract class MessageAction : ToolWindowAction() {

    final override fun operation(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): (() -> Unit)? = message(e, data, state)?.let { message -> { data.handler(message) } }

    protected abstract fun message(
        e: AnActionEvent,
        data: ToolWindowActionData,
        state: State,
    ): Message?
}
