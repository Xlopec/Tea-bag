package io.github.xlopec.tea.time.travel.plugin.environment

import androidx.compose.ui.test.IdlingResource
import io.github.xlopec.tea.core.Sink
import io.github.xlopec.tea.core.effect
import io.github.xlopec.tea.time.travel.plugin.data.StartedTestServerStub
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ServerStarted
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ServerStopped
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoReplayMessage
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoStartServer
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoStopServer
import io.github.xlopec.tea.time.travel.plugin.feature.server.ServerCommandResolver
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.integration.ServerCommand
import kotlinx.coroutines.CoroutineScope

interface TestServerCommandResolver : ServerCommandResolver, IdlingResource
class SimpleTestServerCommandResolver : TestServerCommandResolver {
    context(_: Sink<Message>, _: CoroutineScope)
    override fun resolveServerCommand(
        command: ServerCommand,
    ) {
        effect {
            when (command) {
                is DoStartServer -> ServerStarted(StartedTestServerStub)
                is DoStopServer -> ServerStopped
                is DoReplayMessage -> null
                else -> error("shouldn't get here")
            }
        }
    }

    override val isIdleNow: Boolean = true
}
