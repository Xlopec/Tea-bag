package io.github.xlopec.tea.time.travel.fixture.app

import io.github.xlopec.tea.time.travel.component.Encoders
import io.github.xlopec.tea.time.travel.component.GenerateEncoders
import io.github.xlopec.tea.time.travel.fixture.feature.Message

data class AppState(
    val title: String,
    val last: Message?,
)

data class Count(
    val value: Int,
) : Message

interface Command

data object Refresh : Command

@GenerateEncoders
interface AppEncoders : Encoders<Message, AppState, Command>
