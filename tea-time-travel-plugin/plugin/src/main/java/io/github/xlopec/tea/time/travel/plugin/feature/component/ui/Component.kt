@file:Suppress("FunctionName")

package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ResumeLive
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import com.intellij.openapi.util.Disposer
import com.intellij.ui.ScrollPaneFactory
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.isStarted
import io.github.xlopec.tea.time.travel.plugin.ui.LocalPlatform
import io.github.xlopec.tea.time.travel.plugin.ui.LocalToolWindowActionData
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import org.jetbrains.jewel.foundation.Stroke
import org.jetbrains.jewel.foundation.modifier.border
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.InlineInformationBanner
import org.jetbrains.jewel.ui.component.VerticalSplitLayout
import org.jetbrains.jewel.ui.theme.dividerStyle

private val SplitPaneMinContentHeight = 100.dp

internal fun ComponentTag(
    id: ComponentId,
) = "Component ${id.value}"

internal typealias MessageHandler = (Message) -> Unit

@Composable
internal fun Component(
    state: State,
    component: DebuggableComponent,
    handler: MessageHandler,
) {
    Column(modifier = Modifier.testTag(ComponentTag(component.id))) {

        if (component.previewing != null) {
            InlineInformationBanner(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                text = "Previewing a snapshot, app input is ignored",
                linkActions = { if (state.isStarted) action("Resume") { handler(ResumeLive(component.id)) } },
            )
        }

        FiltersHeader(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            id = component.id,
            filter = component.filter,
            events = handler
        )

        val formatter: TreeFormatter =
            if (state.debugger.settings.isDetailedOutput) ::toReadableStringLong else ::toReadableStringShort
        val clipboardManager = LocalClipboardManager.current
        val platform = LocalPlatform.current
        val treeState = rememberTreeState(component.id)
        // a snapshot the filter hides isn't selected, so nothing acts on it unseen
        val selectedSnapshotId = (treeState.selected?.root as? SnapshotId)
            ?.takeIf { id -> component.filteredSnapshots.any { snapshot -> snapshot.meta.id == id } }
        // while the user types a search, its keys such as Space and Backspace go to the tree
        val focusedSnapshots = component.visibleSnapshotIds(treeState.selection)
            .takeIf { treeState.isFocused && treeState.searchQuery.isEmpty() }
            .orEmpty()
        val focusedKey = treeState.selected?.takeIf { treeState.isFocused }
        val focusedValue = focusedKey?.let(component.filteredSnapshots::valueAt)
        val copyText = if (focusedKey?.path?.isEmpty() == true) {
            component.filteredSnapshots.firstOrNull { snapshot -> snapshot.meta.id == focusedKey.root }?.let(::toReadableString)
        } else {
            focusedValue?.copyText(formatter)
        }
        val sourceType = (focusedValue as? Ref)?.type
        val actionData = LocalToolWindowActionData.current
        val dependencies = remember(formatter, clipboardManager, platform) {
            PopupDependencies(
                formatter = formatter,
                clipboardManager = clipboardManager,
                platform = platform,
            )
        }
        val popupItems: (() -> List<PopupItem>)? = when {
            focusedKey == null -> null
            focusedKey.path.isEmpty() -> focusedSnapshots.takeIf { ids -> ids.isNotEmpty() }
                ?.let { ids -> { snapshotActionItems(component.id, ids, state.isStarted, handler) } }
            else -> focusedValue?.let { value -> { valuePopup(value, dependencies) } }
        }

        DisposableEffect(actionData, focusedSnapshots, copyText, sourceType, popupItems) {
            actionData?.focusedSnapshots = focusedSnapshots
            actionData?.copyText = copyText
            actionData?.sourceType = sourceType
            actionData?.showPopup = popupItems?.let { items -> { platform.showPopup(items(), null) } }
            onDispose {
                actionData?.focusedSnapshots = emptySet()
                actionData?.copyText = null
                actionData?.sourceType = null
                actionData?.showPopup = null
            }
        }

        VerticalSplitLayout(
            first = {
                Tree(
                    // the outline shows the focus, even when no row is selected
                    modifier = Modifier.fillMaxSize().border(
                        Stroke.Alignment.Inside,
                        1.dp,
                        if (treeState.isFocused) JewelTheme.globalColors.outlines.focused else JewelTheme.dividerStyle.color,
                    ),
                    roots = component.filteredSnapshots,
                    formatter = formatter,
                    valuePopupItems = { valuePopup(it, dependencies) },
                    // a press selects the row first, unless it opens the popup of the rows already selected
                    snapshotPopupItems = {
                        snapshotActionItems(component.id, component.visibleSnapshotIds(treeState.selection), state.isStarted, handler)
                    },
                    treeState = treeState,
                    previewing = component.previewing,
                )
            },
            second = {
                val stateTreeFactory = LocalStateTreeFactory.current
                val stateTree = remember(stateTreeFactory, component.id) { stateTreeFactory?.invoke() }

                if (stateTree == null) {
                    Tree(
                        modifier = Modifier.fillMaxSize().border(Stroke.Alignment.Inside, 1.dp, JewelTheme.dividerStyle.color),
                        root = component.state,
                        formatter = formatter,
                        valuePopupItems = { valuePopup(it, dependencies) },
                    )
                } else {
                    // no selection - follow the latest state, so each update highlights what has changed
                    val roots = component.snapshots.firstOrNull { it.meta.id == selectedSnapshotId }?.roots
                        ?: listOf("state" to component.state)

                    DisposableEffect(stateTree) { onDispose { Disposer.dispose(stateTree) } }
                    LaunchedEffect(stateTree, roots) { stateTree.show(roots) }
                    SwingPanel(
                        background = JewelTheme.globalColors.panelBackground,
                        modifier = Modifier.fillMaxSize(),
                        factory = { ScrollPaneFactory.createScrollPane(stateTree) },
                    )
                }
            },
            firstPaneMinWidth = SplitPaneMinContentHeight,
            secondPaneMinWidth = SplitPaneMinContentHeight,
        )
    }
}

// the snapshots of the rows, a row inside a snapshot stands for it, a snapshot the filter hides is left out
private fun DebuggableComponent.visibleSnapshotIds(
    keys: Set<NodeKey>,
): Set<SnapshotId> = keys.mapNotNullTo(LinkedHashSet()) { key ->
    (key.root as? SnapshotId)?.takeIf { id -> filteredSnapshots.any { snapshot -> snapshot.meta.id == id } }
}

private val OriginalSnapshot.roots
    get() = listOfNotNull(message?.let { "message" to it }, "state" to state, "commands" to commands)
