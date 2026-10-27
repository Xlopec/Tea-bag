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

import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.core.Initializer
import io.github.xlopec.tea.core.component.ComponentTestBase
import io.github.xlopec.tea.core.invoke
import io.github.xlopec.tea.core.noCommand
import io.github.xlopec.tea.time.travel.misc.TestDebugEnv
import io.github.xlopec.tea.time.travel.misc.TestSettings
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DebuggableComponentTest : ComponentTestBase({ env -> Component(TestDebugEnv(env)) }) {

    @Test
    fun `test debuggable component throws expected exception when it can't connect to a server`() = runTest {
        val exceptions = mutableListOf<Throwable>()
        val scope = CoroutineScope(Job() + CoroutineExceptionHandler { _, th -> exceptions += th })
        try {
            val env = Env<Char, String, Char>(
                initializer = Initializer(""),
                resolver = { snapshots ->
                    contextOf<CoroutineScope>().launch {
                        snapshots.collect { snapshot ->
                            check(
                                snapshot.commands.isEmpty(),
                            ) { "Non empty snapshot $snapshot" }
                        }
                    }
                },
                updater = { m, _ -> m.toString().noCommand() },
                scope = scope,
            )

            runCatching {
                val component = Component(
                    TestDebugEnv(
                        env = env,
                        settings = TestSettings(sessionFactory = { _, _ -> throw ComponentException("Couldn't connect to debug server") }),
                    ),
                )
                val job = env.scope.launch { component(flowOf('a')).collect() }

                job.join()
            }

            assertFalse(env.scope.isActive)
            assertTrue(exceptions.isNotEmpty())
            assertIs<ComponentException>(exceptions.first())
        } finally {
            scope.cancel()
        }
    }
}
