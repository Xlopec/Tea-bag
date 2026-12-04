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

import io.github.xlopec.tea.core.invoke
import io.github.xlopec.tea.time.travel.fake.AnySnapshotId
import io.github.xlopec.tea.time.travel.fake.CharEnv
import io.github.xlopec.tea.time.travel.fake.withAnyId
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.session.DebugSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class EncodersTest {

    @Test
    fun `component shows the debugger its values the way its encoders encode them`() = runTest {
        val packets = mutableListOf<NotifyServer<JsonElement>>()
        val session = object : DebugSession<JsonElement> {
            override val requests = emptyFlow<ClientMessage<Nothing>>()

            override suspend fun invoke(
                packet: NotifyServer<JsonElement>,
            ) {
                packets += packet
            }
        }
        val env = CharEnv()
        val component = Component(
            id = ComponentId("test"),
            initializer = env.initializer,
            resolver = env.resolver,
            updater = env.updater,
            scope = env.scope,
            encoders = LabelingEncoders,
            sessionFactory = { _, block -> session.block() },
        )

        component('a').take(2).collect()
        delay(1.seconds)

        assertEquals(
            NotifyComponentSnapshot(
                id = AnySnapshotId,
                message = JsonPrimitive("message a"),
                oldState = JsonPrimitive("state "),
                newState = JsonPrimitive("state a"),
                commands = setOf(JsonPrimitive("command a")),
            ),
            packets[1].payload.withAnyId(),
        )
    }
}

private object LabelingEncoders : Encoders<Char, String, Char> {

    override fun message(
        message: Char,
    ): JsonElement = JsonPrimitive("message $message")

    override fun state(
        state: String,
    ): JsonElement = JsonPrimitive("state $state")

    override fun command(
        command: Char,
    ): JsonElement = JsonPrimitive("command $command")
}
