package io.github.xlopec.tea.time.travel.fixture.feature

// open, so a module can't list its implementations from other modules
interface Message

data class Rename(
    val name: String,
    val details: Details,
) : Message

data class Details(
    val tags: List<String>,
)
