/*
 * Copyright (C) 2021. Maksym Oliinyk.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:Suppress("TestFunctionName")

package io.github.xlopec.tea.time.travel.plugin.feature.component.integration

import arrow.core.Either
import io.github.xlopec.tea.time.travel.plugin.data.ComponentDebugState
import io.github.xlopec.tea.time.travel.plugin.data.ComponentDebugStates
import io.github.xlopec.tea.time.travel.plugin.data.EmptyFilteredSnapshot
import io.github.xlopec.tea.time.travel.plugin.data.EmptyOriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.data.NonEmptyComponentDebugState
import io.github.xlopec.tea.time.travel.plugin.data.RandomSnapshotId
import io.github.xlopec.tea.time.travel.plugin.data.StartedFromPairs
import io.github.xlopec.tea.time.travel.plugin.data.StartedTestServerStub
import io.github.xlopec.tea.time.travel.plugin.data.TestComponentId1
import io.github.xlopec.tea.time.travel.plugin.data.TestSnapshotId1
import io.github.xlopec.tea.time.travel.plugin.data.TestTimestamp1
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.data.times
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoPreview
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoReplayMessage
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoRestart
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoResume
import io.github.xlopec.tea.time.travel.plugin.feature.storage.DoStoreSettings
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.FilterOption
import io.github.xlopec.tea.time.travel.plugin.model.FilteredSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Null
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Server
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.brokenComponents
import io.github.xlopec.tea.time.travel.plugin.model.componentOrThrow
import io.github.xlopec.tea.time.travel.plugin.model.toFiltered
import io.github.xlopec.tea.time.travel.plugin.model.toInt
import io.github.xlopec.tea.time.travel.plugin.model.toPInt
import io.github.xlopec.tea.time.travel.plugin.util.map
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
internal class UpdateForComponentMessageTest {

    @Test
    fun `when remove snapshot by id and plugin state is Started then snapshot gets removed`() {

        val snapshotId = RandomSnapshotId()
        val meta = SnapshotMeta(snapshotId, TestTimestamp1)
        val id = ComponentId("a")

        val otherStates = ComponentDebugStates { strId -> NonEmptyComponentDebugState(ComponentId(strId), meta) }
        val pluginState =
            StartedFromPairs(settings = ValidTestSettings, states = otherStates + NonEmptyComponentDebugState(id, meta))

        RemoveSnapshots(id, snapshotId)
        val (state, commands) = pluginState.onUpdateForComponentMessage(RemoveSnapshots(id, snapshotId))

        assertTrue(commands.isEmpty())
        assertEquals(StartedFromPairs(settings = ValidTestSettings, states = otherStates + (id to DebuggableComponent(id, Null))), state)
    }

    @Test
    fun `when remove snapshot by ids and plugin state is Started then snapshot gets removed`() {

        val iterations = 100
        val hi = 50
        val meta = iterations.times { RandomSnapshotId() }.map { id -> SnapshotMeta(id, TestTimestamp1) }

        val resultingOriginalSnapshots = meta.takeLast(iterations - hi).map(::EmptyOriginalSnapshot)
        val resultingFilteredSnapshots = meta.takeLast(iterations - hi).map(::EmptyFilteredSnapshot)
        val id = ComponentId("a")

        val otherStates = ComponentDebugStates { strId ->
            NonEmptyComponentDebugState(ComponentId(strId), SnapshotMeta(RandomSnapshotId(), TestTimestamp1))
        }

        val pluginState = StartedFromPairs(
            ValidTestSettings,
            otherStates + ComponentDebugState(
                id,
                (meta.take(hi).map(::EmptyOriginalSnapshot) + resultingOriginalSnapshots).toPersistentList(),
                (meta.take(hi).map(::EmptyFilteredSnapshot) + resultingFilteredSnapshots).toPersistentList()
            )
        )

        RemoveSnapshots(id, meta.take(hi).map { (id, _) -> id }.toSet())
        val (state, commands) = pluginState.onUpdateForComponentMessage(
            RemoveSnapshots(id, meta.take(hi).map { (id, _) -> id }.toSet())
        )

        assertTrue(commands.isEmpty())
        assertEquals(
            StartedFromPairs(
                ValidTestSettings,
                otherStates + ComponentDebugState(
                    id,
                    resultingOriginalSnapshots.toPersistentList(),
                    resultingFilteredSnapshots.toPersistentList()
                )
            ),
            state
        )
    }

    @Test
    fun `when remove all snapshots and plugin state is Started then all snapshots for the component are removed`() {

        val snapshotId = RandomSnapshotId()
        val meta = SnapshotMeta(snapshotId, TestTimestamp1)
        val id = ComponentId("a")

        val otherStates = ComponentDebugStates { strId -> NonEmptyComponentDebugState(ComponentId(strId), meta) }
        val pluginState =
            StartedFromPairs(settings = ValidTestSettings, states = otherStates + NonEmptyComponentDebugState(id, meta))

        val (state, commands) = pluginState.onUpdateForComponentMessage(RemoveAllSnapshots(id))

        assertTrue(commands.isEmpty())
        assertEquals(StartedFromPairs(settings = ValidTestSettings, states = otherStates + (id to DebuggableComponent(id, Null))), state)
    }

    @Test
    fun `when remove component and plugin state is Started then that component is removed`() {

        val removalComponentId = ComponentId("a")
        val otherStates = ComponentDebugStates()

        val initialState = StartedFromPairs(
            ValidTestSettings,
            otherStates + NonEmptyComponentDebugState(
                removalComponentId,
                SnapshotMeta(RandomSnapshotId(), TestTimestamp1)
            )
        )

        RemoveComponent(removalComponentId)
        val (state, commands) = initialState.onUpdateForComponentMessage(RemoveComponent(removalComponentId))

        assertTrue(commands.isEmpty())
        assertEquals(StartedFromPairs(settings = ValidTestSettings, states = otherStates), state)
    }

    @Test
    fun `when preview a snapshot and plugin state is Started then preview command is returned`() {
        val initialState = StartedFromPairs(ValidTestSettings, ComponentDebugState(TestComponentId1))

        val (state, commands) = initialState.onUpdateForComponentMessage(PreviewSnapshot(TestComponentId1, TestSnapshotId1))

        assertSame(initialState, state)
        assertEquals(setOf(DoPreview(TestComponentId1, TestSnapshotId1, StartedTestServerStub)), commands)
    }

    @Test
    fun `when resume and plugin state is Started then resume command is returned`() {
        val initialState = StartedFromPairs(ValidTestSettings, ComponentDebugState(TestComponentId1))

        val (state, commands) = initialState.onUpdateForComponentMessage(ResumeLive(TestComponentId1))

        assertSame(initialState, state)
        assertEquals(setOf(DoResume(TestComponentId1, StartedTestServerStub)), commands)
    }

    @Test
    fun `when restart from a snapshot and plugin state is Started then restart command is returned`() {
        val initialState = StartedFromPairs(ValidTestSettings, ComponentDebugState(TestComponentId1))

        val (state, commands) = initialState.onUpdateForComponentMessage(
            RestartFromSnapshot(TestComponentId1, TestSnapshotId1, rerunCommands = true),
        )

        assertSame(initialState, state)
        assertEquals(setOf(DoRestart(TestComponentId1, TestSnapshotId1, rerunCommands = true, StartedTestServerStub)), commands)
    }

    @Test
    fun `when replay a snapshot message and plugin state is Started then plugin asks to replay that snapshot message`() {

        val componentId = ComponentId("a")
        val snapshotId = RandomSnapshotId()
        val value = StringWrapper("some value")
        val meta = SnapshotMeta(snapshotId, TestTimestamp1)

        val initialState = StartedFromPairs(
            ValidTestSettings,
            ComponentDebugState(
                componentId,
                persistentListOf(OriginalSnapshot(meta, value, Null, CollectionWrapper(listOf()))),
                persistentListOf(FilteredSnapshot(meta, Null))
            )
        )

        ReplaySnapshotMessage(componentId, snapshotId)
        val (state, commands) = initialState.onUpdateForComponentMessage(ReplaySnapshotMessage(componentId, snapshotId))

        assertSame(initialState, state)
        assertEquals(setOf(DoReplayMessage(componentId, snapshotId, StartedTestServerStub)), commands)
    }

    @Test
    fun `when update filter with empty substring and SUBSTRING option and plugin state is Started then it's updated properly`() {

        val componentId = ComponentId("a")
        val initialState = StartedFromPairs(
            ValidTestSettings,
            NonEmptyComponentDebugState(componentId, SnapshotMeta(RandomSnapshotId(), TestTimestamp1))
        )

        UpdateFilter(
            ComponentId("a"),
            "",
            ignoreCase = false,
            option = FilterOption.SUBSTRING
        )
        val (state, commands) = initialState.onUpdateForComponentMessage(
            UpdateFilter(
                ComponentId("a"),
                "",
                ignoreCase = false,
                option = FilterOption.SUBSTRING
            )
        )

        assertTrue(commands.isEmpty())
        assertIs<Server>(state.server)

        with(state.debugger.componentOrThrow(componentId)) {
            assertFalse(filter.ignoreCase)
            assertSame(FilterOption.SUBSTRING, filter.option)
            assertIs<Either.Right<String>>(filter.predicate.value)
            assertEquals("", filter.predicate.input)

            assertEquals(snapshots.size, filteredSnapshots.size)

            snapshots.indices.forEach { i ->
                val s = snapshots[i]
                val fs = filteredSnapshots[i]

                assertEquals(s.state, fs.state)
                assertEquals(s.message, fs.message)
                assertEquals(s.meta, fs.meta)
            }
        }
    }

    @Test
    fun `when update filter with non empty substring and SUBSTRING option and plugin state is Started then it's updated properly`() {

        val componentId = ComponentId("a")
        val input = "abc"
        val initialState =
            StartedFromPairs(ValidTestSettings, NonEmptyComponentDebugState(componentId, SnapshotMeta(RandomSnapshotId(), TestTimestamp1)))

        UpdateFilter(
            ComponentId("a"),
            input,
            ignoreCase = false,
            option = FilterOption.SUBSTRING
        )
        val (state, commands) = initialState.onUpdateForComponentMessage(
            UpdateFilter(
                ComponentId("a"),
                input,
                ignoreCase = false,
                option = FilterOption.SUBSTRING
            )
        )

        assertTrue(commands.isEmpty())
        assertIs<Server>(state.server)

        val component = state.debugger.componentOrThrow(componentId)

        assertFalse(component.filter.ignoreCase)
        assertSame(FilterOption.SUBSTRING, component.filter.option)

        assertNotNull(component.filter.predicate)
        assertIs<Either.Right<String>>(component.filter.predicate.value)
    }

    @Test
    fun `when change max retained number setting and snapshots number that number, then extra snapshots are removed`() {
        val maxSnapshots = 1.toPInt()
        val metas = (0..100).map { SnapshotMeta(RandomSnapshotId(), TestTimestamp1) }
        val originalSnapshots =
            metas.map { OriginalSnapshot(meta = it, message = null, state = Null, commands = CollectionWrapper()) }.toPersistentList()
        val filteredSnapshots = originalSnapshots.map { it.toFiltered() }.take(originalSnapshots.size / 2).toPersistentList()
        val id = ComponentId("a")

        val (nextState, commands) = StartedFromPairs(
            ValidTestSettings,
            ComponentDebugState(id, snapshots = originalSnapshots, filteredSnapshots = filteredSnapshots, state = Null),
        )
            .onUpdateForComponentMessage(
                UpdateDebugSettings(
                    isDetailedToStringEnabled = true,
                    clearSnapshotsOnComponentAttach = true,
                    maxSnapshots = maxSnapshots
                )
            )

        assertTrue(
            nextState.debugger.components.all { it.value.snapshots.size.toPInt() <= maxSnapshots },
            "Constraints failed for ${nextState.debugger.components.brokenComponents(maxSnapshots)}"
        )

        val expectedDebugState = DebuggableComponent(
            id = id,
            state = Null,
            snapshots = originalSnapshots.drop(originalSnapshots.size - maxSnapshots.toInt()).toPersistentList(),
            filteredSnapshots = persistentListOf()
        )
        val expectedSettings =
            ValidTestSettings.copy(isDetailedOutput = true, clearSnapshotsOnAttach = true, maxSnapshots = maxSnapshots)

        assertEquals(
            StartedFromPairs(expectedSettings, id to expectedDebugState),
            nextState
        )

        assertEquals(setOf(DoStoreSettings(expectedSettings)), commands)
    }
}
