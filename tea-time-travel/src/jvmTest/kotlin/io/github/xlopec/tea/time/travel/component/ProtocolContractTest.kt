/*
 * MIT License
 *
 * Copyright (c) 2022. Maksym Oliinyk.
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

package io.github.xlopec.tea.time.travel.component

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.command
import io.github.xlopec.tea.core.invoke
import io.github.xlopec.tea.time.travel.gson.GsonApplyMessage
import io.github.xlopec.tea.time.travel.gson.GsonApplyState
import io.github.xlopec.tea.time.travel.misc.TestComponentId
import io.github.xlopec.tea.time.travel.misc.TestDebugEnv
import io.github.xlopec.tea.time.travel.misc.TestDebugSession
import io.github.xlopec.tea.time.travel.misc.TestSerializer
import io.github.xlopec.tea.time.travel.misc.TestSettings
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyClient
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.SyncedSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

// The plugin decodes exactly this format, see the same fixtures in the plugin's tests
class ProtocolContractTest {

    @Test
    fun `client encodes attached and snapshot packets in the agreed wire format`() = runTest {
        val session = TestDebugSession<ContractMessage, ContractState>()
        val component = Component(
            TestDebugEnv(
                env = Env<ContractMessage, ContractState, ContractCommand>(
                    initializer = { Initial(ContractState(), setOf(ContractCommand("init"))) },
                    resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect() } },
                    updater = { m, s ->
                        val amount = (m as? Add)?.amount ?: -s.counter
                        s.copy(counter = s.counter + amount, last = m) command ContractCommand("update")
                    },
                    scope = backgroundScope,
                ),
                settings = TestSettings(sessionFactory = { _, block -> session.apply { block() } }),
            ),
        )

        component(Add(2)).take(2).collect()

        assertEquals(2, session.packets.size)
        assertEquals(encodedFixture("attached.json"), session.packets[0].toWireJson())
        assertEquals(encodedFixture("snapshot.json"), session.packets[1].toWireJson())
    }

    @Test
    fun `synced packet has the agreed wire format`() {
        val first = SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000a"))
        val packet = NotifyServer(
            Uuid.random(),
            TestComponentId,
            NotifyComponentSynced(
                ProtocolVersion,
                listOf(
                    SyncedSnapshot(first, null, TestSerializer.toJsonTree(ContractState()), setOf(TestSerializer.toJsonTree(ContractCommand("init")))),
                    SyncedSnapshot(
                        SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000b")),
                        TestSerializer.toJsonTree(Add(2)),
                        TestSerializer.toJsonTree(ContractState(counter = 2, last = Add(2))),
                        setOf(TestSerializer.toJsonTree(ContractCommand("update"))),
                    ),
                ),
                previewing = first,
            ),
        )

        assertEquals(fixture("synced.json"), JsonParser.parseString(TestSerializer.toJson(packet)).asJsonObject.apply { remove("messageId") })
    }

    @Test
    fun `cursor moved packet has the agreed wire format`() {
        val packet = NotifyServer(Uuid.random(), TestComponentId, NotifyCursorMoved(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000c"))))

        assertEquals(fixture("cursor-moved.json"), JsonParser.parseString(TestSerializer.toJson(packet)).asJsonObject.apply { remove("messageId") })
    }

    @Test
    fun `resumed and restarted packets have the agreed wire format`() {
        val resumed = NotifyServer(Uuid.random(), TestComponentId, NotifyResumed(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000d"))))
        val restarted = NotifyServer(Uuid.random(), TestComponentId, NotifyRestarted(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000e"))))

        assertEquals(fixture("resumed.json"), JsonParser.parseString(TestSerializer.toJson(resumed)).asJsonObject.apply { remove("messageId") })
        assertEquals(fixture("restarted.json"), JsonParser.parseString(TestSerializer.toJson(restarted)).asJsonObject.apply { remove("messageId") })
    }

    @Test
    fun `client decodes resume and restart from packets in the agreed wire format`() {
        assertEquals(Resume, decodeNotifyClient("resume.json").message)
        assertEquals(
            RestartFrom(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000a")), rerunCommands = true),
            decodeNotifyClient("restart-from.json").message,
        )
    }

    @Test
    fun `client decodes replay message packet in the agreed wire format`() {
        assertEquals(
            ReplayMessage(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000b"))),
            decodeNotifyClient("replay-message.json").message,
        )
    }

    @Test
    fun `client decodes jump to packet in the agreed wire format`() {
        val packet = decodeNotifyClient("jump-to.json")

        assertEquals(TestComponentId, packet.component)
        assertEquals(JumpTo(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000a"))), packet.message)
    }

    @Test
    fun `client decodes apply message packet in the agreed wire format`() {
        val packet = decodeNotifyClient("apply-message.json")

        assertEquals(TestComponentId, packet.component)
        assertEquals(
            Add(amount = 3),
            TestSerializer.fromJsonTree((packet.message as GsonApplyMessage).message, ContractMessage::class),
        )
    }

    @Test
    fun `client decodes apply state packet in the agreed wire format`() {
        val packet = decodeNotifyClient("apply-state.json")

        assertEquals(TestComponentId, packet.component)
        assertEquals(
            ContractState(counter = 5, last = Reset),
            TestSerializer.fromJsonTree((packet.message as GsonApplyState).state, ContractState::class),
        )
    }
}

internal data class ContractState(
    val counter: Int = 0,
    val tags: List<String> = listOf("a", "b"),
    val scores: Map<String, Int> = mapOf("x" to 1),
    val nested: Nested = Nested("n"),
    val nothing: String? = null,
    val mode: Mode = Mode.On,
    val last: ContractMessage = Reset,
)

internal data class Nested(
    val value: String,
)

internal enum class Mode { On }

internal sealed interface ContractMessage

internal data object Reset : ContractMessage

internal data class Add(
    val amount: Int,
) : ContractMessage

internal data class ContractCommand(
    val name: String,
)

// message and snapshot ids are random, so only their format is part of the contract
private fun Any.toWireJson(): JsonElement =
    JsonParser.parseString(TestSerializer.toJson(this)).asJsonObject.apply {
        remove("messageId")
        Uuid.parse(getAsJsonObject("payload").remove("id").asString)
    }

private fun encodedFixture(
    name: String,
): JsonElement = fixture(name).asJsonObject.apply { getAsJsonObject("payload").remove("id") }

private fun fixture(
    name: String,
): JsonElement = JsonParser.parseString(fixtureText(name))

private fun fixtureText(
    name: String,
): String = requireNotNull(ProtocolContractTest::class.java.getResource("/protocol/$name")) { "no fixture $name" }.readText()

@Suppress("UNCHECKED_CAST")
private fun decodeNotifyClient(
    name: String,
) = TestSerializer.fromJson(fixtureText(name), NotifyClient::class) as NotifyClient<JsonElement>
