package io.github.xlopec.tea.time.travel.plugin.feature.server

import io.github.xlopec.tea.time.travel.plugin.feature.settings.Host
import io.github.xlopec.tea.time.travel.plugin.feature.settings.Port
import io.github.xlopec.tea.time.travel.plugin.feature.settings.ServerAddress
import java.net.BindException
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Test

internal class KtorServerTest {

    @Test
    fun `server fails to start when its address is taken`() {
        ServerSocket().use { taken ->
            taken.bind(InetSocketAddress("localhost", 0))
            val server = KtorServer(ServerAddress(Host.newOrNull("localhost")!!, Port(taken.localPort)), MutableSharedFlow())

            assertFailsWith<BindException> { server.start() }
        }
    }
}
