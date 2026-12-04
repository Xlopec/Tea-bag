package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId1
import io.github.xlopec.tea.time.travel.plugin.data.TestTimestamp1
import io.github.xlopec.tea.time.travel.plugin.model.FilteredSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.model.Value
import kotlin.test.Test
import kotlin.test.assertEquals

class SnapshotLabelTest {

    @Test
    fun `snapshot label shows its time and its message's type`() {
        assertEquals("01:01:00.000 Increment", toReadableString(Snapshot(message = Ref(Type.of("app.Message.Increment"), setOf()))))
    }

    @Test
    fun `snapshot label shows a primitive message's value`() {
        assertEquals("01:01:00.000 \"refresh\":java.lang.String", toReadableString(Snapshot(message = StringWrapper("refresh"))))
    }

    @Test
    fun `snapshot label of a snapshot without a message shows the initial state`() {
        assertEquals("01:01:00.000 Initial state", toReadableString(Snapshot(message = null)))
    }
}

@Suppress("TestFunctionName")
private fun Snapshot(
    message: Value?,
) = FilteredSnapshot(SnapshotMeta(TestSnapshotId1, TestTimestamp1), message, StringWrapper("state"))
