@file:Suppress("FunctionName")

package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.xdebugger.evaluation.XDebuggerEditorsProvider
import com.intellij.xdebugger.frame.XCompositeNode
import com.intellij.xdebugger.frame.XValue
import com.intellij.xdebugger.frame.XValueChildrenList
import com.intellij.xdebugger.frame.XValueNode
import com.intellij.xdebugger.frame.XValuePlace
import com.intellij.xdebugger.frame.presentation.XKeywordValuePresentation
import com.intellij.xdebugger.frame.presentation.XNumericValuePresentation
import com.intellij.xdebugger.frame.presentation.XRegularValuePresentation
import com.intellij.xdebugger.frame.presentation.XStringValuePresentation
import com.intellij.xdebugger.impl.ui.tree.XDebuggerTree
import com.intellij.xdebugger.impl.ui.tree.XDebuggerTreeState
import com.intellij.xdebugger.impl.ui.tree.nodes.XValueNodeImpl
import io.github.xlopec.tea.time.travel.plugin.integration.Platform
import io.github.xlopec.tea.time.travel.plugin.integration.PluginLogger
import io.github.xlopec.tea.time.travel.plugin.model.BooleanWrapper
import io.github.xlopec.tea.time.travel.plugin.model.CharWrapper
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Null
import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.model.Value
import io.github.xlopec.tea.time.travel.plugin.ui.ToolWindowActionDataKey

private const val PopupGroupId = "TeaTimeTravel.StateTreePopup"

// null when the IDE debugger UI isn't available, e.g. in UI tests
internal val LocalStateTreeFactory = staticCompositionLocalOf<(() -> XDebuggerTree)?> { null }

internal fun StateTree(
    project: Project,
): XDebuggerTree = XDebuggerTree(project, PlainTextEditorsProvider, null, PopupGroupId, null)

// swaps content like the debugger's Variables view does on step: expansion, selection and scroll are kept,
// values that differ from the previous content get highlighted
internal fun XDebuggerTree.show(
    roots: List<Pair<String, Value>>,
) {
    val state = XDebuggerTreeState.saveState(this)
    setRoot(XValueNodeImpl(this, null, "", RootXValue(roots)), false)
    state.restoreState(this)
}

internal class StateXValue(
    val value: Value,
) : XValue() {

    override fun computePresentation(
        node: XValueNode,
        place: XValuePlace,
    ) = when (value) {
        is StringWrapper -> node.setPresentation(AllIcons.Debugger.Db_primitive, XStringValuePresentation(value.value), false)
        is NumberWrapper -> node.setPresentation(AllIcons.Debugger.Db_primitive, XNumericValuePresentation(value.value.toString()), false)
        is BooleanWrapper -> node.setPresentation(AllIcons.Debugger.Db_primitive, XKeywordValuePresentation(value.value.toString()), false)
        is CharWrapper -> node.setPresentation(AllIcons.Debugger.Db_primitive, XRegularValuePresentation("'${value.value}'", "Char"), false)
        Null -> node.setPresentation(AllIcons.Debugger.Db_primitive, XKeywordValuePresentation("null"), false)
        is Ref -> node.setPresentation(
            AllIcons.Debugger.Value,
            XRegularValuePresentation("", value.type.name.substringAfterLast('.')),
            value.properties.isNotEmpty(),
        )

        is CollectionWrapper -> node.setPresentation(
            AllIcons.Debugger.Db_array,
            XRegularValuePresentation("size = ${value.items.size}", null),
            value.items.isNotEmpty(),
        )
    }

    override fun computeChildren(
        node: XCompositeNode,
    ) {
        val children = XValueChildrenList()

        when (value) {
            is Ref -> value.properties.forEach { children.add(it.name, StateXValue(it.v)) }
            is CollectionWrapper -> value.items.forEachIndexed { i, item -> children.add("[$i]", StateXValue(item)) }
            is StringWrapper, is NumberWrapper, is BooleanWrapper, is CharWrapper, Null -> Unit
        }

        node.addChildren(children, true)
    }
}

// the platform's Jump To Type Source requires a debug session, so we provide our own
internal class JumpToStateTypeSourceAction : DumbAwareAction() {

    override fun getActionUpdateThread() = ActionUpdateThread.EDT

    override fun update(
        e: AnActionEvent,
    ) {
        e.presentation.isEnabled = e.sourceType != null
    }

    override fun actionPerformed(
        e: AnActionEvent,
    ) {
        val project = e.project ?: return
        val type = e.sourceType ?: return
        Platform(project, PluginLogger).navigateToSources(type)
    }
}

private class RootXValue(
    private val roots: List<Pair<String, Value>>,
) : XValue() {

    override fun computePresentation(
        node: XValueNode,
        place: XValuePlace,
    ) = node.setPresentation(null, XRegularValuePresentation("", null), true)

    override fun computeChildren(
        node: XCompositeNode,
    ) {
        val children = XValueChildrenList()
        roots.forEach { (name, value) -> children.add(name, StateXValue(value)) }
        node.addChildren(children, true)
    }
}

private object PlainTextEditorsProvider : XDebuggerEditorsProvider() {
    override fun getFileType(): FileType = PlainTextFileType.INSTANCE
}

// the state tree's selection while it has focus, else the snapshot tree's
private val AnActionEvent.sourceType: Type?
    get() = if (XDebuggerTree.getTree(this) == null) getData(ToolWindowActionDataKey)?.sourceType else selectedRef?.type

private val AnActionEvent.selectedRef: Ref?
    get() = ((XDebuggerTree.getTree(this)?.selectionPath?.lastPathComponent as? XValueNodeImpl)?.valueContainer as? StateXValue)
        ?.value as? Ref
