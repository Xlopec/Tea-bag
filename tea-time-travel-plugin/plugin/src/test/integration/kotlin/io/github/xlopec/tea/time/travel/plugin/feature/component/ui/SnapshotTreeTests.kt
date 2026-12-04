package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import com.intellij.openapi.util.SystemInfo
import io.github.xlopec.tea.time.travel.plugin.data.RandomSnapshotId
import io.github.xlopec.tea.time.travel.plugin.data.StartedTestServerStub
import io.github.xlopec.tea.time.travel.plugin.data.TestComponentId1
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId1
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId2
import io.github.xlopec.tea.time.travel.plugin.data.TestTimestamp1
import io.github.xlopec.tea.time.travel.plugin.data.TestTimestamp2
import io.github.xlopec.tea.time.travel.plugin.data.TestUserValue
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.environment.TestPlatform
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.Debugger
import io.github.xlopec.tea.time.travel.plugin.model.FilteredSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.ui.LocalPlatform
import io.github.xlopec.tea.time.travel.plugin.ui.LocalToolWindowActionData
import io.github.xlopec.tea.time.travel.plugin.ui.ToolWindowActionData
import io.github.xlopec.tea.time.travel.plugin.util.invoke
import io.github.xlopec.tea.time.travel.plugin.util.setTestContent
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SnapshotTreeTests {

    @get:Rule
    val rule = createComposeRule()

    private val actionData = ToolWindowActionData()
    private val platform = TestPlatform()

    @Test
    fun `when user presses Down on a collapsed snapshot then the next snapshot is selected`() = rule {
        setComponent()
        select(Meta1)

        press(Key.DirectionDown)

        onNodeWithTag(Tag(Meta2)).assertIsSelected()
        onNodeWithTag(Tag(Meta1)).assertIsNotSelected()
        assertEquals(setOf(TestSnapshotId2), actionData.focusedSnapshots)
    }

    @Test
    fun `when user presses Up then the previous snapshot is selected`() = rule {
        setComponent()
        select(Meta2)

        press(Key.DirectionUp)

        onNodeWithTag(Tag(Meta1)).assertIsSelected()
        assertEquals(setOf(TestSnapshotId1), actionData.focusedSnapshots)
    }

    @Test
    fun `when user presses Down on an expanded snapshot then its first child is selected and actions keep acting on the snapshot`() =
        rule {
            setComponent()
            expand(Meta1)

            press(Key.DirectionDown)

            onNodeWithTag(MessageTag1).assertIsSelected()
            assertEquals(setOf(TestSnapshotId1), actionData.focusedSnapshots)
        }

    @Test
    fun `when user presses Up below an expanded snapshot then the last visible row of that snapshot is selected`() = rule {
        setComponent()
        expand(Meta1)
        select(Meta2)

        press(Key.DirectionUp)

        onNodeWithTag(Tag(CollectionWrapper())).assertIsSelected()
        assertEquals(setOf(TestSnapshotId1), actionData.focusedSnapshots)
    }

    @Test
    fun `when user presses Enter on a snapshot then it collapses and expands`() = rule {
        setComponent()
        expand(Meta1)

        press(Key.Enter)
        onNodeWithTag(MessageTag1).assertDoesNotExist()

        press(Key.Enter)
        onNodeWithTag(MessageTag1).assertExists()
    }

    @Test
    fun `when user presses Left on an expanded snapshot then it collapses`() = rule {
        setComponent()
        expand(Meta1)

        press(Key.DirectionLeft)

        onNodeWithTag(MessageTag1).assertDoesNotExist()
        onNodeWithTag(Tag(Meta1)).assertIsSelected()
    }

    @Test
    fun `when user presses Right on a collapsed snapshot then it expands and then its first child is selected`() = rule {
        setComponent()
        select(Meta1)

        press(Key.DirectionRight)
        onNodeWithTag(MessageTag1).assertExists()
        onNodeWithTag(Tag(Meta1)).assertIsSelected()

        press(Key.DirectionRight)
        onNodeWithTag(MessageTag1).assertIsSelected()
    }

    @Test
    fun `when user presses Left on a child then its parent is selected`() = rule {
        setComponent()
        expand(Meta1)
        onNodeWithTag(MessageTag1).performClick()

        press(Key.DirectionLeft)

        onNodeWithTag(Tag(Meta1)).assertIsSelected()
    }

    @Test
    fun `when user clicks a child of a snapshot then actions act on that snapshot`() = rule {
        setComponent()
        expand(Meta1)
        select(Meta2)
        onNodeWithTag(MessageTag1).performClick()
        awaitIdle()

        assertEquals(setOf(TestSnapshotId1), actionData.focusedSnapshots)
    }

    @Test
    fun `when user selects a value then Copy copies it`() = rule {
        setComponent()
        expand(Meta1)
        onNodeWithTag(MessageTag1).performClick()
        awaitIdle()

        assertEquals("message 1", actionData.copyText)
    }

    @Test
    fun `when user selects a snapshot then Copy copies its row`() = rule {
        setComponent()
        select(Meta1)
        awaitIdle()

        assertEquals(toReadableString(FilteredSnapshot(Meta1, StringWrapper("message 1"))), actionData.copyText)
    }

    @Test
    fun `when user selects an object value then Jump to Source can open its type`() = rule {
        setComponent()
        expand(Meta2)

        press(Key.DirectionDown)
        press(Key.DirectionDown)

        assertEquals(TestUserValue.type, actionData.sourceType)
    }

    @Test
    fun `when user selects a primitive value then Jump to Source has no type to open`() = rule {
        setComponent()
        expand(Meta1)
        onNodeWithTag(MessageTag1).performClick()
        awaitIdle()

        assertNull(actionData.sourceType)
    }

    @Test
    fun `when the filter hides the selected snapshot then actions have no snapshot to act on`() = rule {
        val state = setComponent()
        select(Meta2)

        state.value = state.value.withFilteredSnapshots(persistentListOf(FilteredSnapshot(Meta1, StringWrapper("message 1"))))
        awaitIdle()

        assertEquals(emptySet(), actionData.focusedSnapshots)
    }

    @Test
    fun `when user clicks a snapshot then it's selected and expands and collapses`() = rule {
        setComponent()

        onNodeWithTag(Tag(Meta1)).performClick()
        onNodeWithTag(Tag(Meta1)).assertIsSelected()
        onNodeWithTag(MessageTag1).assertExists()

        onNodeWithTag(Tag(Meta1)).performClick()
        onNodeWithTag(MessageTag1).assertDoesNotExist()
    }

    @Test
    fun `when user clicks a snapshot with the platform modifier then it isn't toggled`() = rule {
        setComponent()
        select(Meta2)

        withKeyDown(PlatformModifier) { click(Meta1) }

        onNodeWithTag(MessageTag1).assertDoesNotExist()
    }

    @Test
    fun `when user clicks a snapshot's arrow then it expands`() = rule {
        setComponent()

        onNode(hasContentDescription("Expand") and hasAnyAncestor(hasTestTag(Tag(Meta1)))).performClick()

        onNodeWithTag(MessageTag1).assertExists()
    }

    @Test
    fun `when user opens the context menu of a selected snapshot then it shows the snapshot's actions`() = rule {
        setComponent()
        select(Meta1)
        awaitIdle()

        actionData.showPopup!!()

        assertEquals(listOf("Delete all", "Delete", "Preview in app"), platform.popups.last().map(PopupItem::text).take(3))
    }

    @Test
    fun `when user opens the context menu of a selected value then it shows the value's actions`() = rule {
        setComponent()
        expand(Meta1)
        onNodeWithTag(MessageTag1).performClick()
        awaitIdle()

        actionData.showPopup!!()

        assertEquals(listOf("Copy value"), platform.popups.last().map(PopupItem::text))
    }

    @Test
    fun `when nothing is selected then there's no context menu to open`() = rule {
        setComponent()
        awaitIdle()

        assertNull(actionData.showPopup)
    }

    @Test
    fun `when user presses Home then the first row is selected`() = rule {
        setComponent()
        select(Meta2)

        press(Key.MoveHome)

        onNodeWithTag(Tag(Meta1)).assertIsSelected()
    }

    @Test
    fun `when user presses End then the last row is selected`() = rule {
        setComponent()
        select(Meta1)

        press(Key.MoveEnd)

        onNodeWithTag(Tag(Meta2)).assertIsSelected()
    }

    // both snapshots fit into the tree's page
    @Test
    fun `when user presses Page Down and Page Up then the selection moves by a page`() = rule {
        setComponent()
        select(Meta1)

        press(Key.PageDown)
        onNodeWithTag(Tag(Meta2)).assertIsSelected()

        press(Key.PageUp)
        onNodeWithTag(Tag(Meta1)).assertIsSelected()
    }

    @Test
    fun `when user clicks snapshots with the platform modifier then each joins the selection`() = rule {
        setComponent()
        select(Meta1)

        withKeyDown(PlatformModifier) { click(Meta2) }

        onNodeWithTag(Tag(Meta1)).assertIsSelected()
        onNodeWithTag(Tag(Meta2)).assertIsSelected()
        assertEquals(setOf(TestSnapshotId1, TestSnapshotId2), actionData.focusedSnapshots)
    }

    @Test
    fun `when user clicks a selected snapshot with the platform modifier then it leaves the selection`() = rule {
        setComponent()
        select(Meta1)
        withKeyDown(PlatformModifier) { click(Meta2) }

        withKeyDown(PlatformModifier) { click(Meta1) }

        onNodeWithTag(Tag(Meta1)).assertIsNotSelected()
        assertEquals(setOf(TestSnapshotId2), actionData.focusedSnapshots)
    }

    @Test
    fun `when user clicks with Shift then the rows from the previous click are selected`() = rule {
        setComponent()
        select(Meta1)

        withKeyDown(Key.ShiftLeft) { click(Meta2) }

        onNodeWithTag(Tag(Meta1)).assertIsSelected()
        onNodeWithTag(Tag(Meta2)).assertIsSelected()
    }

    @Test
    fun `when user presses Shift Down then the selection extends to the next row`() = rule {
        setComponent()
        select(Meta1)

        withKeyDown(Key.ShiftLeft) { press(Key.DirectionDown) }

        assertEquals(setOf(TestSnapshotId1, TestSnapshotId2), actionData.focusedSnapshots)
    }

    @Test
    fun `when user opens the context menu of several snapshots then it offers deleting them only`() = rule {
        setComponent()
        select(Meta1)
        withKeyDown(PlatformModifier) { click(Meta2) }
        awaitIdle()

        actionData.showPopup!!()

        assertEquals(listOf("Delete all", "Delete"), platform.popups.last().map(PopupItem::text))
    }

    @Test
    fun `when user types in the tree then the first matching row is selected and the query shows`() = rule {
        setComponent()
        select(Meta1)

        press(Key.Two)

        onNodeWithTag(Tag(Meta2)).assertIsSelected()
        onNodeWithTag(SpeedSearchTag).assertTextEquals("Search for: 2")
    }

    @Test
    fun `when user types a query that matches a row inside a snapshot then that row is selected`() = rule {
        setComponent()
        expand(Meta1)

        // only the state row has "te"
        press(Key.T)
        press(Key.E)

        onNodeWithTag(Tag(StringWrapper("state 1"))).assertIsSelected()
    }

    @Test
    fun `when user presses Backspace then the query loses its last character`() = rule {
        setComponent()
        select(Meta1)
        press(Key.Two)

        press(Key.Backspace)

        onNodeWithTag(SpeedSearchTag).assertDoesNotExist()
    }

    @Test
    fun `when user presses Escape then the search ends and the selection stays`() = rule {
        setComponent()
        select(Meta1)
        press(Key.Two)

        press(Key.Escape)

        onNodeWithTag(SpeedSearchTag).assertDoesNotExist()
        onNodeWithTag(Tag(Meta2)).assertIsSelected()
    }

    @Test
    fun `while user searches then the snapshot actions leave the keys to the search`() = rule {
        setComponent()
        select(Meta1)

        press(Key.Two)

        assertEquals(emptySet(), actionData.focusedSnapshots)
    }

    @Test
    fun `when a snapshot arrives while the tree shows its end then the tree follows it`() = rule {
        val state = setComponent(ManySnapshots)
        select(ManySnapshots.first().meta)
        press(Key.MoveEnd)

        state.value = state.value.withSnapshots(ManySnapshots.add(NewSnapshot))
        awaitIdle()

        onNodeWithTag(Tag(NewSnapshot.meta)).assertIsDisplayed()
    }

    @Test
    fun `when a snapshot arrives while the user looks at older ones then the tree stays`() = rule {
        val state = setComponent(ManySnapshots)
        select(ManySnapshots.first().meta)

        state.value = state.value.withSnapshots(ManySnapshots.add(NewSnapshot))
        awaitIdle()

        onNodeWithTag(Tag(ManySnapshots.first().meta)).assertIsDisplayed()
        onNodeWithTag(Tag(NewSnapshot.meta)).assertIsNotDisplayed()
    }

    @Test
    fun `when user selects values nested in a snapshot's state then Copy and Jump to Source act on them`() = rule {
        setComponent()
        select(Meta2)

        // expand the snapshot, go to its state, expand it and go to its first property
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        assertEquals("Max", actionData.copyText)

        press(Key.DirectionDown)
        press(Key.DirectionDown)
        assertEquals(TestUserValue.property("contacts").type, actionData.sourceType)
    }

    @Test
    fun `when user presses Down and Up while searching then the selection goes round the matches`() = rule {
        setComponent()
        select(Meta1)
        press(Key.M)

        press(Key.DirectionDown)
        onNodeWithTag(Tag(Meta2)).assertIsSelected()

        press(Key.DirectionDown)
        onNodeWithTag(Tag(Meta1)).assertIsSelected()

        press(Key.DirectionUp)
        onNodeWithTag(Tag(Meta2)).assertIsSelected()
    }

    @Test
    fun `when user right clicks one of several selected snapshots then the popup acts on all of them`() = rule {
        setComponent()
        select(Meta1)
        withKeyDown(PlatformModifier) { click(Meta2) }

        onNodeWithTag(Tag(Meta1)).performMouseInput { rightClick() }

        onNodeWithTag(Tag(Meta1)).assertIsSelected()
        onNodeWithTag(Tag(Meta2)).assertIsSelected()
        assertEquals(listOf("Delete all", "Delete"), platform.popups.last().map(PopupItem::text))
    }

    @Test
    fun `when user right clicks a snapshot outside the selection then only that snapshot is selected`() = rule {
        setComponent()
        select(Meta1)

        onNodeWithTag(Tag(Meta2)).performMouseInput { rightClick() }

        onNodeWithTag(Tag(Meta1)).assertIsNotSelected()
        onNodeWithTag(Tag(Meta2)).assertIsSelected()
        assertEquals("Preview in app", platform.popups.last()[2].text)
    }

    private inline fun ComposeContentTestRule.withKeyDown(
        key: Key,
        block: () -> Unit,
    ) {
        onNode(isFocused()).performKeyInput { keyDown(key) }
        block()
        onNode(isFocused()).performKeyInput { keyUp(key) }
    }

    // a click toggles the snapshot too, so the second one leaves it selected and collapsed
    private fun ComposeContentTestRule.select(
        meta: SnapshotMeta,
    ) {
        onNodeWithTag(Tag(meta)).performClick()
        onNodeWithTag(Tag(meta)).performClick()
    }

    private fun ComposeContentTestRule.click(
        meta: SnapshotMeta,
    ) {
        onNodeWithTag(Tag(meta)).performClick()
    }

    private fun ComposeContentTestRule.expand(
        meta: SnapshotMeta,
    ) {
        onNodeWithTag(Tag(meta)).performClick()
    }

    private suspend fun ComposeContentTestRule.press(
        key: Key,
    ) {
        onNode(isFocused()).performKeyInput { pressKey(key) }
        awaitIdle()
    }

    private fun ComposeContentTestRule.setComponent(
        filteredSnapshots: PersistentList<FilteredSnapshot>? = null,
    ): MutableState<State> {
        val initial = State(TestDebugger(), StartedTestServerStub)
        val state = mutableStateOf(filteredSnapshots?.let(initial::withSnapshots) ?: initial)

        setTestContent {
            CompositionLocalProvider(LocalPlatform provides platform, LocalToolWindowActionData provides actionData) {
                Component(state.value, state.value.debugger.components.getValue(TestComponentId1)) {}
            }
        }

        return state
    }
}

private val PlatformModifier = if (SystemInfo.isMac) Key.MetaLeft else Key.CtrlLeft
private val Meta1 = SnapshotMeta(TestSnapshotId1, TestTimestamp1)
private val Meta2 = SnapshotMeta(TestSnapshotId2, TestTimestamp2)

// more snapshots than the tree shows at once
private val ManySnapshots = (1..100).map { index ->
    FilteredSnapshot(SnapshotMeta(RandomSnapshotId(), TestTimestamp1), StringWrapper("message $index"))
}.toPersistentList()
private val NewSnapshot = FilteredSnapshot(SnapshotMeta(RandomSnapshotId(), TestTimestamp2), StringWrapper("new message"))
private val MessageTag1 = Tag(StringWrapper("message 1"))

private fun Ref.property(
    name: String,
) = properties.single { property -> property.name == name }.v as Ref

private fun State.withFilteredSnapshots(
    snapshots: PersistentList<FilteredSnapshot>,
) = copy(
    debugger = debugger.copy(
        components = debugger.components.mutate { components ->
            components[TestComponentId1] = components.getValue(TestComponentId1).copy(filteredSnapshots = snapshots)
        },
    ),
)

private fun State.withSnapshots(
    snapshots: PersistentList<FilteredSnapshot>,
) = copy(
    debugger = debugger.copy(
        components = debugger.components.mutate { components ->
            components[TestComponentId1] = components.getValue(TestComponentId1).copy(
                snapshots = snapshots.map { snapshot -> OriginalSnapshot(snapshot.meta, snapshot.message, StringWrapper("state"), CollectionWrapper()) }
                    .toPersistentList(),
                filteredSnapshots = snapshots,
            )
        },
    ),
)

private fun TestDebugger() = Debugger(
    settings = ValidTestSettings,
    components = persistentMapOf(
        TestComponentId1 to DebuggableComponent(
            id = TestComponentId1,
            state = StringWrapper("live state"),
            snapshots = persistentListOf(
                OriginalSnapshot(Meta1, StringWrapper("message 1"), StringWrapper("state 1"), CollectionWrapper()),
                OriginalSnapshot(Meta2, StringWrapper("message 2"), TestUserValue, CollectionWrapper()),
            ),
            filteredSnapshots = persistentListOf(
                FilteredSnapshot(Meta1, StringWrapper("message 1"), StringWrapper("state 1"), CollectionWrapper()),
                FilteredSnapshot(Meta2, StringWrapper("message 2"), TestUserValue, CollectionWrapper()),
            ),
        ),
    ),
)
