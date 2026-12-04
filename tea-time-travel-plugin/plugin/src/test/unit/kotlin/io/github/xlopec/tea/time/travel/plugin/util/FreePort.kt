package io.github.xlopec.tea.time.travel.plugin.util

import java.net.InetSocketAddress
import java.net.ServerSocket

// a port free on localhost, where test servers bind. ServerSocket(0) binds every address with SO_REUSEADDR,
// so it may hand out a port something already listens on at localhost
internal fun freePort(): Int = ServerSocket().use { socket ->
    socket.reuseAddress = false
    socket.bind(InetSocketAddress("localhost", 0))
    socket.localPort
}
