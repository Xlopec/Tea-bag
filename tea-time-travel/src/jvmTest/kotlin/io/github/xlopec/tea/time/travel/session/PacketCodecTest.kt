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

package io.github.xlopec.tea.time.travel.session

import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyClient
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.NotifySnapshotNotFound
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.SyncedSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

// The same fixtures as the plugin's, they pin the wire format both sides agreed on
class PacketCodecTest {

    @Test
    fun `attached packet is encoded in the agreed wire format`() = assertEncoded("attached.json") { payload ->
        NotifyComponentAttached(id("a"), ProtocolVersion, payload.getValue("state"), payload.getValue("commands").jsonArray.toSet())
    }

    @Test
    fun `snapshot packet is encoded in the agreed wire format`() = assertEncoded("snapshot.json") { payload ->
        NotifyComponentSnapshot(
            id("b"),
            payload.getValue("message"),
            payload.getValue("oldState"),
            payload.getValue("newState"),
            payload.getValue("commands").jsonArray.toSet(),
        )
    }

    @Test
    fun `synced packet is encoded in the agreed wire format`() = assertEncoded("synced.json") { payload ->
        NotifyComponentSynced(
            ProtocolVersion,
            payload.getValue("snapshots").jsonArray.map { element ->
                val snapshot = element.jsonObject

                SyncedSnapshot(
                    SnapshotId(Uuid.parse(snapshot.getValue("id").jsonPrimitive.content)),
                    snapshot["message"],
                    snapshot.getValue("state"),
                    snapshot.getValue("commands").jsonArray.toSet(),
                )
            },
            previewing = id("a"),
        )
    }

    @Test
    fun `cursor, resume, restart and not found packets are encoded in the agreed wire format`() {
        assertEncoded("cursor-moved.json") { NotifyCursorMoved(id("c")) }
        assertEncoded("resumed.json") { NotifyResumed(id("d")) }
        assertEncoded("restarted.json") { NotifyRestarted(id("e")) }
        assertEncoded("snapshot-not-found.json") { NotifySnapshotNotFound(id("f")) }
    }

    @Test
    fun `debugger requests are decoded from the agreed wire format`() {
        assertEquals(JumpTo(id("a")), decoded("jump-to.json").message)
        assertEquals(Resume, decoded("resume.json").message)
        assertEquals(RestartFrom(id("a"), rerunCommands = true), decoded("restart-from.json").message)
        assertEquals(ReplayMessage(id("b")), decoded("replay-message.json").message)
        assertEquals(ComponentId("test"), decoded("jump-to.json").component)
    }
}

private fun id(
    last: String,
) = SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000$last"))

private fun assertEncoded(
    fixture: String,
    payload: (JsonObject) -> ServerMessage<JsonElement>,
) {
    val expected = Json.parseToJsonElement(fixtureText(fixture)).jsonObject
    val packet = NotifyServer(Uuid.random(), ComponentId("test"), payload(expected.getValue("payload").jsonObject))
    val encoded = Json.parseToJsonElement(PacketCodec.encode(packet)).jsonObject

    // message ids are random, so only their presence is part of the contract
    assertEquals(packet.messageId.toString(), encoded.getValue("messageId").jsonPrimitive.content)
    assertEquals(expected, JsonObject(encoded - "messageId"))
}

private fun decoded(
    fixture: String,
): NotifyClient<Nothing> = PacketCodec.decode(fixtureText(fixture))

private fun fixtureText(
    name: String,
): String = requireNotNull(PacketCodecTest::class.java.getResource("/protocol/$name")) { "no fixture $name" }.readText()
