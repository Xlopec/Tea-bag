/*
 * MIT License
 *
 * Copyright (c) 2021. Maksym Oliinyk.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

/**
 * This custom tree view implementation is a temp solution, it'll be removed
 * when officially supported composable tree view implementation is released
 */
@file:OptIn(ExperimentalFoundationApi::class) @file:Suppress("FunctionName")

package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.intellij.openapi.util.SystemInfo
import com.intellij.util.ui.JBUI
import io.github.xlopec.tea.time.travel.plugin.model.BooleanWrapper
import io.github.xlopec.tea.time.travel.plugin.model.CharWrapper
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.FilteredSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Null
import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Value
import io.github.xlopec.tea.time.travel.plugin.model.stringValue
import io.github.xlopec.tea.time.travel.plugin.ui.LocalPlatform
import io.github.xlopec.tea.time.travel.plugin.util.clickable
import java.awt.event.KeyEvent as AwtKeyEvent
import org.jetbrains.jewel.bridge.toComposeColor
import org.jetbrains.jewel.foundation.Stroke
import org.jetbrains.jewel.foundation.modifier.border
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icon.IconKey
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import org.jetbrains.jewel.ui.theme.treeStyle

typealias TreeFormatter = (Value) -> String

internal fun Tag(
    value: Value,
) = "value: ${value.stringValue}"

internal fun Tag(
    meta: SnapshotMeta,
) = "filtered snapshot: ${meta.id}/${meta.timestamp}"

internal const val SpeedSearchTag = "speed search"

internal val LocalInitialExpandState = compositionLocalOf { false }
private val LocalTreeFormatter = compositionLocalOf<TreeFormatter> { error("TreeFormatter wasn't provided") }

// a node's place in a tree, its root followed by the child indices
internal data class NodeKey(
    val root: Any,
    val path: List<Int> = emptyList(),
) {
    val parent: NodeKey?
        get() = if (path.isEmpty()) null else NodeKey(root, path.dropLast(1))

    fun child(
        index: Int,
    ) = NodeKey(root, path + index)
}

internal class TreeState(
    private val initiallyExpanded: Boolean,
) {
    // the row selected last, keys move from it
    var selected by mutableStateOf<NodeKey?>(null)
        private set
    var selection by mutableStateOf(emptySet<NodeKey>())
        private set
    var isFocused by mutableStateOf(false)
    var searchQuery by mutableStateOf("")

    // the rows the tree shows, Shift selects the ones between the anchor and the row
    var roots: List<FilteredSnapshot> = emptyList()
    var formatter: TreeFormatter = ::toReadableStringShort
    private var anchor: NodeKey? = null

    // Page Up and Page Down move by the rows that fit into the tree
    var viewportHeight = 0
    var rowHeight = 0
    private val expanded = mutableStateMapOf<NodeKey, Boolean>()

    fun isExpanded(
        key: NodeKey,
    ) = expanded[key] ?: initiallyExpanded

    fun setExpanded(
        key: NodeKey,
        isExpanded: Boolean,
    ) {
        expanded[key] = isExpanded
    }

    fun select(
        key: NodeKey,
    ) {
        selection = setOf(key)
        selected = key
        anchor = key
    }

    fun toggleSelection(
        key: NodeKey,
    ) {
        selection = if (key in selection) selection - key else selection + key
        selected = key
        anchor = key
    }

    fun selectRange(
        key: NodeKey,
    ) {
        val keys = visibleRows().map { row -> row.key }
        val to = keys.indexOf(key)
        val from = keys.indexOf(anchor).takeIf { index -> index >= 0 } ?: to

        selection = keys.subList(minOf(from, to), maxOf(from, to) + 1).toSet()
        selected = key
    }
}

@Composable
internal fun rememberTreeState(
    key: Any? = null,
): TreeState {
    val initiallyExpanded = LocalInitialExpandState.current
    return remember(key) { TreeState(initiallyExpanded) }
}

@Composable
internal fun Tree(
    modifier: Modifier = Modifier,
    root: Value,
    formatter: TreeFormatter,
    valuePopupItems: (Value) -> List<PopupItem>,
) {
    Box(
        modifier = modifier
    ) {
        val state = rememberScrollState()
        val treeState = rememberTreeState()

        Column(modifier = Modifier.fillMaxSize().verticalScroll(state)) {
            CompositionLocalProvider(LocalTreeFormatter provides formatter) {
                Text(
                    modifier = Modifier.padding(all = 4.dp),
                    style = JewelTheme.defaultTextStyle.copy(fontWeight = FontWeight.SemiBold),
                    text = "State"
                )
                SubTree(root, NodeKey(StateTreeRoot), 0, formatter(root), treeState, valuePopupItems)
            }
        }

        VerticalScrollbar(
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            adapter = rememberScrollbarAdapter(scrollState = state)
        )
    }
}

private const val StateTreeRoot = "state"

@Composable
internal fun Tree(
    modifier: Modifier = Modifier,
    roots: List<FilteredSnapshot>,
    formatter: TreeFormatter,
    valuePopupItems: (Value) -> List<PopupItem>,
    snapshotPopupItems: (FilteredSnapshot) -> List<PopupItem>,
    treeState: TreeState,
    previewing: SnapshotId? = null,
) {
    val focusRequester = remember { FocusRequester() }

    SideEffect {
        treeState.roots = roots
        treeState.formatter = formatter
    }

    // the tool window's snapshot actions need the tree focused, so pressing anywhere in it takes the focus
    Box(
        modifier = modifier
            .onKeyEvent { event ->
                event.type == KeyEventType.KeyDown && (treeState.search(event) || treeState.navigate(event.key, event.isShiftPressed))
            }
            .onFocusChanged { focus ->
                treeState.isFocused = focus.hasFocus
                if (!focus.hasFocus) treeState.searchQuery = ""
            }
            .onSizeChanged { size -> treeState.viewportHeight = size.height }
            .focusRequester(focusRequester)
            .focusable()
            .pointerInput(focusRequester) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    focusRequester.requestFocus()
                }
            },
    ) {
        val state = rememberScrollState()

        // like a log, the tree follows new snapshots while it shows its end
        LaunchedEffect(state) {
            var previousMaxValue = state.maxValue

            snapshotFlow { state.maxValue }.collect { maxValue ->
                if (maxValue > previousMaxValue && state.value >= previousMaxValue) state.scrollTo(maxValue)
                previousMaxValue = maxValue
            }
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(state)) {
            CompositionLocalProvider(LocalTreeFormatter provides formatter) {
                Text(
                    modifier = Modifier.padding(all = 4.dp),
                    style = JewelTheme.defaultTextStyle.copy(fontWeight = FontWeight.SemiBold),
                    text = "Snapshots"
                )

                roots.forEach { root ->
                    SnapshotSubTree(
                        root,
                        root.meta.id == previewing,
                        treeState,
                        valuePopupItems,
                        snapshotPopupItems,
                    )
                }
            }
        }

        VerticalScrollbar(
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            adapter = rememberScrollbarAdapter(
                scrollState = state
            )
        )

        if (treeState.searchQuery.isNotEmpty()) {
            Text(
                modifier = Modifier.align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(JewelTheme.globalColors.panelBackground)
                    .border(Stroke.Alignment.Inside, 1.dp, JewelTheme.globalColors.outlines.focused)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .testTag(SpeedSearchTag),
                text = "Search for: ${treeState.searchQuery}",
            )
        }
    }
}

private class VisibleRow(
    val key: NodeKey,
    val label: String,
    val isExpandable: Boolean,
)

private fun TreeState.visibleRows(): List<VisibleRow> = buildList {
    fun addRows(
        key: NodeKey,
        label: String,
        children: List<Pair<String, Value>>,
    ) {
        add(VisibleRow(key, label, children.isNotEmpty()))

        if (children.isNotEmpty() && isExpanded(key)) {
            children.forEachIndexed { index, (childLabel, child) ->
                addRows(key.child(index), childLabel, child.labeledChildren(formatter))
            }
        }
    }

    roots.forEach { root ->
        addRows(NodeKey(root.meta.id), toReadableString(root), root.sections.map { (_, value) -> formatter(value) to value })
    }
}

// type to find a row like the IDE's speed search does, Up and Down go to the other matches, other keys end it
private fun TreeState.search(
    event: KeyEvent,
): Boolean {
    val char = event.utf16CodePoint.toChar()
    val isSearching = searchQuery.isNotEmpty()

    return when {
        event.isCtrlPressed || event.isMetaPressed || event.isAltPressed -> false
        isTyped(char, isSearching) -> find(searchQuery + char, step = 0)
        !isSearching -> false
        event.key == Key.Backspace -> true.also { searchQuery = searchQuery.dropLast(1) }
        event.key == Key.DirectionDown -> find(searchQuery, step = 1)
        event.key == Key.DirectionUp -> find(searchQuery, step = -1)
        else -> {
            searchQuery = ""
            event.key == Key.Escape
        }
    }
}

// a search doesn't start with a space, Space previews the selected snapshot
private fun isTyped(
    char: Char,
    isSearching: Boolean,
) = char != AwtKeyEvent.CHAR_UNDEFINED && !char.isISOControl() && (char != ' ' || isSearching)

// goes through the rows from the selected one, it's the first candidate for a step of 0
private fun TreeState.find(
    query: String,
    step: Int,
): Boolean {
    val rows = visibleRows()
    val start = rows.indexOfFirst { row -> row.key == selected }.coerceAtLeast(0)
    val direction = if (step < 0) -1 else 1

    searchQuery = query
    rows.indices
        .map { offset -> rows[(start + step + offset * direction).mod(rows.size)] }
        .firstOrNull { row -> row.label.contains(query, ignoreCase = true) }
        ?.let { row -> select(row.key) }

    return true
}

// the IDE's tree keys: arrows move, Right and Left also expand and collapse, Enter toggles
// Shift extends the selection while moving
private fun TreeState.navigate(
    key: Key,
    isShiftPressed: Boolean,
): Boolean {
    val rows = visibleRows()
    val index = rows.indexOfFirst { row -> row.key == selected }
    val row = rows.getOrNull(index)

    return when (key) {
        in MoveKeys -> select(rows.getOrNull(moveTarget(key, index, rows.lastIndex)), isShiftPressed)
        Key.DirectionRight -> row != null && expandOrSelectChild(row, rows.getOrNull(index + 1))
        Key.DirectionLeft -> row != null && collapseOrSelectParent(row, rows)
        Key.Enter -> row != null && row.isExpandable && true.also { setExpanded(row.key, !isExpanded(row.key)) }
        else -> false
    }
}

private val MoveKeys = setOf(Key.DirectionDown, Key.DirectionUp, Key.MoveHome, Key.MoveEnd, Key.PageDown, Key.PageUp)

private fun TreeState.moveTarget(
    key: Key,
    index: Int,
    lastIndex: Int,
): Int {
    val page = if (rowHeight > 0) maxOf(viewportHeight / rowHeight, 1) else 1

    return when (key) {
        Key.DirectionDown -> index + 1
        Key.DirectionUp -> maxOf(index - 1, 0)
        Key.MoveHome -> 0
        Key.MoveEnd -> lastIndex
        Key.PageDown -> minOf(index + page, lastIndex)
        else -> maxOf(index - page, 0)
    }
}

private fun TreeState.expandOrSelectChild(
    row: VisibleRow,
    next: VisibleRow?,
): Boolean = when {
    !row.isExpandable -> false
    isExpanded(row.key) -> select(next)
    else -> true.also { setExpanded(row.key, true) }
}

private fun TreeState.collapseOrSelectParent(
    row: VisibleRow,
    rows: List<VisibleRow>,
): Boolean = if (row.isExpandable && isExpanded(row.key)) {
    true.also { setExpanded(row.key, false) }
} else {
    select(rows.firstOrNull { parent -> parent.key == row.key.parent })
}

private fun TreeState.select(
    row: VisibleRow?,
    isExtending: Boolean = false,
): Boolean {
    val key = row?.key ?: return false
    if (isExtending) selectRange(key) else select(key)
    return true
}

// like the IDE's trees: Shift selects a range, the platform modifier adds or removes a row,
// true for a plain click, which toggles the row too
private fun TreeState.click(
    key: NodeKey,
    down: PointerEvent,
): Boolean {
    when {
        down.isPopupTrigger -> if (key !in selection) select(key)
        down.keyboardModifiers.isShiftPressed -> selectRange(key)
        if (SystemInfo.isMac) down.keyboardModifiers.isMetaPressed else down.keyboardModifiers.isCtrlPressed -> toggleSelection(key)
        else -> return true.also { select(key) }
    }
    return false
}

internal fun List<FilteredSnapshot>.valueAt(
    key: NodeKey,
): Value? {
    val snapshot = firstOrNull { snapshot -> snapshot.meta.id == key.root } ?: return null
    val section = key.path.firstOrNull()?.let(snapshot.sections::getOrNull) ?: return null

    return key.path.drop(1).fold<Int, Value?>(section.second) { value, index -> value?.children?.getOrNull(index) }
}

private val FilteredSnapshot.sections: List<Pair<String, Value>>
    get() = if (message == null && state == null) {
        emptyList()
    } else {
        listOfNotNull(message?.let { "Message" to it }, state?.let { "State" to it }, commands?.let { "Commands" to it })
    }

private fun Value.labeledChildren(
    formatter: TreeFormatter,
): List<Pair<String, Value>> = when (this) {
    is Ref -> properties.map { property -> "${property.name}=${formatter(property.v)}" to property.v }
    is CollectionWrapper -> items.mapIndexed { index, value -> "[$index] = ${formatter(value)}" to value }
    is StringWrapper, is CharWrapper, is NumberWrapper, is BooleanWrapper, Null -> emptyList()
}

private val Value.children: List<Value>
    get() = when (this) {
        is Ref -> properties.map { property -> property.v }
        is CollectionWrapper -> items
        is StringWrapper, is CharWrapper, is NumberWrapper, is BooleanWrapper, Null -> emptyList()
    }

@Composable
private fun SubTree(
    value: Value,
    key: NodeKey,
    level: Int,
    text: String,
    state: TreeState,
    valuePopupItems: (Value) -> List<PopupItem>,
) = when (value) {
    is StringWrapper, is CharWrapper, is NumberWrapper, is BooleanWrapper, Null -> LeafNode(
        modifier = Modifier.fillMaxWidth().testTag(Tag(value)),
        key = key,
        level = level,
        text = text,
        icon = AllIconsKeys.Nodes.Property,
        state = state,
        popupItems = { valuePopupItems(value) },
    )

    is CollectionWrapper -> CollectionSubTree(value, key, level, text, state, valuePopupItems)
    is Ref -> ReferenceSubTree(key, level, text, value, state, valuePopupItems)
}

@Composable
private fun SnapshotSubTree(
    snapshot: FilteredSnapshot,
    isPreviewed: Boolean,
    state: TreeState,
    valuePopupItems: (Value) -> List<PopupItem>,
    snapshotPopupItems: (FilteredSnapshot) -> List<PopupItem>,
) {
    val key = NodeKey(snapshot.meta.id)
    val sections = snapshot.sections
    val text = toReadableString(snapshot)
    val modifier = Modifier.fillMaxWidth().testTag(Tag(snapshot.meta))
        .then(if (isPreviewed) Modifier.semantics { stateDescription = "Previewed in app" } else Modifier)
    val icon = if (isPreviewed) AllIconsKeys.Actions.Preview else AllIconsKeys.FileTypes.Any_type

    if (sections.isEmpty()) {
        LeafNode(
            modifier = modifier,
            key = key,
            level = 0,
            text = text,
            icon = icon,
            state = state,
            popupItems = { snapshotPopupItems(snapshot) },
        )
    } else {
        ExpandableNode(
            modifier = modifier,
            key = key,
            level = 0,
            text = text,
            icon = icon,
            state = state,
            popupItems = { snapshotPopupItems(snapshot) },
        )
    }

    if (sections.isNotEmpty() && state.isExpanded(key)) {
        val formatter = LocalTreeFormatter.current

        sections.forEachIndexed { index, (title, value) ->
            Text(
                style = JewelTheme.defaultTextStyle.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.fillMaxWidth().indentLevel(1),
                text = title,
            )

            SubTree(value, key.child(index), 1, formatter(value), state, valuePopupItems)
        }
    }
}

@Composable
private fun ReferenceSubTree(
    key: NodeKey,
    level: Int,
    text: String,
    ref: Ref,
    state: TreeState,
    valuePopupItems: (Value) -> List<PopupItem>,
) {
    if (ref.properties.isEmpty()) {
        LeafNode(
            modifier = Modifier.fillMaxWidth().testTag(Tag(ref)),
            key = key,
            level = level,
            text = text,
            icon = AllIconsKeys.Nodes.Class,
            state = state,
            popupItems = { valuePopupItems(ref) },
        )
    } else {
        ExpandableNode(
            modifier = Modifier.fillMaxWidth().testTag(Tag(ref)),
            key = key,
            level = level,
            text = text,
            icon = AllIconsKeys.Nodes.Class,
            state = state,
            popupItems = { valuePopupItems(ref) },
        )

        if (state.isExpanded(key)) {
            val formatter = LocalTreeFormatter.current

            ref.labeledChildren(formatter).forEachIndexed { index, (label, value) ->
                SubTree(value, key.child(index), level + 1, label, state, valuePopupItems)
            }
        }
    }
}

@Composable
private fun CollectionSubTree(
    collection: CollectionWrapper,
    key: NodeKey,
    level: Int,
    text: String,
    state: TreeState,
    valuePopupItems: (Value) -> List<PopupItem>,
) {
    if (collection.items.isEmpty()) {
        LeafNode(
            modifier = Modifier.fillMaxWidth().testTag(Tag(collection)),
            key = key,
            level = level,
            text = text,
            icon = AllIconsKeys.Nodes.Property,
            state = state,
            popupItems = { valuePopupItems(collection) },
        )
    } else {
        ExpandableNode(
            modifier = Modifier.fillMaxWidth().testTag(Tag(collection)),
            key = key,
            level = level,
            text = text,
            icon = AllIconsKeys.Nodes.Property,
            state = state,
            popupItems = { valuePopupItems(collection) },
        )

        if (state.isExpanded(key)) {
            val formatter = LocalTreeFormatter.current

            collection.labeledChildren(formatter).forEachIndexed { index, (label, value) ->
                SubTree(value, key.child(index), level + 1, label, state, valuePopupItems)
            }
        }
    }
}

@Composable
private fun LeafNode(
    key: NodeKey,
    level: Int,
    text: String,
    icon: IconKey,
    state: TreeState,
    popupItems: () -> List<PopupItem>,
    modifier: Modifier = Modifier,
) {
    val platform = LocalPlatform.current

    TreeRow(
        modifier = modifier
            .onSizeChanged { size -> state.rowHeight = size.height }
            .selected(key in state.selection, state.isFocused)
            .indentLevel(level)
            .clickable { down, event ->
                state.click(key, down)

                if (down.isPopupTrigger) {
                    platform.showPopup(popupItems(), event)
                }
            },
        text = text,
        icon = icon,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpandableNode(
    key: NodeKey,
    level: Int,
    text: String,
    icon: IconKey,
    state: TreeState,
    popupItems: () -> List<PopupItem>,
    modifier: Modifier = Modifier,
) {
    val platform = LocalPlatform.current
    val isExpanded = state.isExpanded(key)

    TreeRow(
        modifier = modifier
            .onSizeChanged { size -> state.rowHeight = size.height }
            .selected(key in state.selection, state.isFocused)
            .indentLevel(level)
            .clickable { down, event ->
                val isPlainClick = state.click(key, down)

                if (down.isPopupTrigger) {
                    platform.showPopup(popupItems(), event)
                } else if (isPlainClick) {
                    state.setExpanded(key, !isExpanded)
                }
            },
        text = text,
        icon = icon,
        leadingIcon = {
            Icon(
                key = if (isExpanded) AllIconsKeys.General.ChevronDown else AllIconsKeys.General.ChevronRight,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
            )
        },
    )
}

@Composable
private fun TreeRow(
    modifier: Modifier,
    text: String,
    icon: IconKey,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier,
    ) {

        Icon(
            modifier = Modifier.size(16.dp),
            key = icon,
            contentDescription = null
        )

        Spacer(Modifier.width(4.dp))

        Row {
            leadingIcon?.invoke()
            Text(text = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// keys move the selection, so the selected row scrolls into view
@Composable
private fun Modifier.selected(
    isSelected: Boolean,
    isFocused: Boolean,
): Modifier {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    LaunchedEffect(isSelected) { if (isSelected) bringIntoViewRequester.bringIntoView() }

    return bringIntoViewRequester(bringIntoViewRequester)
        .hoverable(interactionSource)
        .semantics { selected = isSelected }
        .background(
            when {
                isSelected && isFocused -> JewelTheme.treeStyle.colors.backgroundSelectedActive
                isSelected -> JewelTheme.treeStyle.colors.backgroundSelected
                // Jewel's tree style has no hover color
                isHovered -> JBUI.CurrentTheme.Tree.Hover.background(isFocused).toComposeColor()
                else -> Color.Unspecified
            },
        )
}

// macOS opens context menus on a control click too
private val PointerEvent.isPopupTrigger: Boolean
    get() = buttons.isSecondaryPressed || (SystemInfo.isMac && buttons.isPrimaryPressed && keyboardModifiers.isCtrlPressed)

private fun Modifier.indentLevel(
    level: Int,
) = composed {
    val indentSize = JewelTheme.treeStyle.metrics.indentSize
    padding(
        start = (indentSize * level) + 4.dp,
        top = 2.dp,
        end = 4.dp,
        bottom = 2.dp
    )
}
