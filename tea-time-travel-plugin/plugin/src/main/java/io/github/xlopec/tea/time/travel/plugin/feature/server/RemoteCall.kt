package io.github.xlopec.tea.time.travel.plugin.feature.server

import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonElement

data class RemoteCall(
    val callId: Uuid,
    val component: ComponentId,
    val message: ClientMessage<JsonElement>,
)
