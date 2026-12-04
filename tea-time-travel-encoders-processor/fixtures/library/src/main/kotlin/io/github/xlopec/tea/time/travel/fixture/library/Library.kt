package io.github.xlopec.tea.time.travel.fixture.library

data class Point(
    val x: Int,
    // the app's generated code can't read it
    internal val hidden: Int = 0,
)

typealias Points = List<Point>

sealed interface Shape {

    data class Circle(
        val radius: Int,
    ) : Shape

    data object Empty : Shape
}

// neither a data class nor a sealed type or an object, so it's left to its string representation
class Plain(
    private val value: Int,
) {
    override fun toString(): String = "Plain($value)"
}
