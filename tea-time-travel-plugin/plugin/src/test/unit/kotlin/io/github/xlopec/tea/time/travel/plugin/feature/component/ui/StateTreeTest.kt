package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.xdebugger.impl.ui.XDebuggerUIConstants
import com.intellij.xdebugger.impl.ui.tree.XDebuggerTree
import com.intellij.xdebugger.impl.ui.tree.nodes.XDebuggerTreeNode
import com.intellij.xdebugger.impl.ui.tree.nodes.XValueNodeImpl
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Property
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Type

class StateTreeTest : BasePlatformTestCase() {

    fun `test switching state keeps expansion and highlights changed values only`() {
        val tree = StateTree(project)
        Disposer.register(testRootDisposable, tree)

        tree.show(listOf("state" to Counter(count = 1)))
        tree.expandAllLoaded()

        assertEquals(listOf("state", "count", "label", "items", "[0]"), tree.valueNodes().map { it.name })
        assertEquals("1", tree.node("count").rawValue)
        assertFalse(tree.node("count").isMarkedChanged)

        tree.show(listOf("state" to Counter(count = 2)))
        // no explicit expansion, the restorer must bring back previously expanded nodes
        tree.dispatchEvents()

        assertEquals("2", tree.node("count").rawValue)
        assertTrue(tree.node("count").isMarkedChanged)
        assertFalse(tree.node("label").isMarkedChanged)
    }
}

@Suppress("TestFunctionName")
private fun Counter(
    count: Int,
) = Ref(
    Type.of("com.example.Counter"),
    Property("count", NumberWrapper(count)),
    Property("label", StringWrapper("a")),
    Property("items", CollectionWrapper(StringWrapper("x"))),
)

// only the name fragment is highlighted, values may use the same color, e.g. numbers
private val XValueNodeImpl.isMarkedChanged: Boolean
    get() = text.attributes.first() == XDebuggerUIConstants.CHANGED_VALUE_ATTRIBUTES

private fun XDebuggerTree.node(
    name: String,
) = valueNodes().single { it.name == name }

private fun XDebuggerTree.valueNodes(): List<XValueNodeImpl> =
    root.loadedChildren.flatMap(XDebuggerTreeNode::valueNodes)

private fun XDebuggerTreeNode.valueNodes(): List<XValueNodeImpl> =
    listOfNotNull(this as? XValueNodeImpl) + loadedChildren.flatMap(XDebuggerTreeNode::valueNodes)

private fun XDebuggerTree.expandAllLoaded() {
    // children are added asynchronously on EDT, so expand level by level
    repeat(4) {
        dispatchEvents()
        (0 until rowCount).forEach(::expandRow)
    }
    dispatchEvents()
}

private fun XDebuggerTree.dispatchEvents() = repeat(3) { PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue() }
