package io.github.xlopec.tea.time.travel.fixture.common

// open, so a module can't list its implementations from other modules
interface CommonMessage

data class Search(
    val query: String,
) : CommonMessage
