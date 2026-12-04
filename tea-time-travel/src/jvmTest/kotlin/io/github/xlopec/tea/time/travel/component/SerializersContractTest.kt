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

import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.command
import io.github.xlopec.tea.core.invoke
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.PacketCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

// What a component built with kotlinx.serialization sends must match the fixtures the plugin parses
class SerializersContractTest {

    @Test
    fun `component encodes attached and snapshot packets in the agreed wire format`() = runTest {
        val packets = mutableListOf<NotifyServer<JsonElement>>()
        val session = object : DebugSession<JsonElement> {
            override val requests = emptyFlow<ClientMessage<Nothing>>()

            override suspend fun invoke(
                packet: NotifyServer<JsonElement>,
            ) {
                packets += packet
            }
        }
        val component = Component(
            id = ComponentId("test"),
            initializer = { Initial(ContractState(), setOf(ContractCommand("init"))) },
            resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect() } },
            updater = { m, s ->
                val amount = (m as? Add)?.amount ?: -s.counter
                s.copy(counter = s.counter + amount, last = m) command ContractCommand("update")
            },
            scope = backgroundScope,
            serializers = Serializers(ContractMessage.serializer(), ContractState.serializer(), ContractCommand.serializer()),
            sessionFactory = { _, block -> session.block() },
        )

        component(Add(2)).take(2).collect()

        assertEquals(fixtureWithoutIds("attached.json"), packets[0].wireJsonWithoutIds())
        assertEquals(fixtureWithoutIds("snapshot.json"), packets[1].wireJsonWithoutIds())
    }
}

// message and snapshot ids are random, so they aren't part of the comparison
private fun NotifyServer<JsonElement>.wireJsonWithoutIds(): JsonObject =
    Json.parseToJsonElement(PacketCodec.encode(this)).jsonObject.withoutIds()

private fun fixtureWithoutIds(
    name: String,
): JsonObject = Json.parseToJsonElement(
    requireNotNull(SerializersContractTest::class.java.getResource("/protocol/$name")) { "no fixture $name" }.readText(),
).jsonObject.withoutIds()

private fun JsonObject.withoutIds() =
    JsonObject(this - "messageId" + ("payload" to JsonObject(getValue("payload").jsonObject - "id")))

@Serializable
internal data class ContractState(
    val counter: Int = 0,
    val tags: List<String> = listOf("a", "b"),
    val scores: Map<String, Int> = mapOf("x" to 1),
    val nested: Nested = Nested("n"),
    val nothing: String? = null,
    val mode: Mode = Mode.On,
    val last: ContractMessage = Reset,
)

@Serializable
internal data class Nested(
    val value: String,
)

@Serializable
internal enum class Mode { On, }

@Serializable
internal sealed interface ContractMessage

@Serializable
internal data object Reset : ContractMessage

@Serializable
internal data class Add(
    val amount: Int,
) : ContractMessage

@Serializable
internal data class ContractCommand(
    val name: String,
)
