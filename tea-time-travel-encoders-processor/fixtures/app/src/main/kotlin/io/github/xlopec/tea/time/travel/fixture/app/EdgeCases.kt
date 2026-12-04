package io.github.xlopec.tea.time.travel.fixture.app

import io.github.xlopec.tea.time.travel.component.Encoders
import io.github.xlopec.tea.time.travel.component.GenerateEncoders
import io.github.xlopec.tea.time.travel.fixture.library.Plain
import io.github.xlopec.tea.time.travel.fixture.library.Points
import io.github.xlopec.tea.time.travel.fixture.library.Shape

@GenerateEncoders
interface AnyEncoders : Encoders<Any?, Any?, Any?>

data class Box<T>(
    val value: T,
)

class Outer {
    data class Inner(
        val name: String,
    )
}

@JvmInline
value class Id(
    val raw: String,
)

open class Base(
    val base: Int,
)

class Derived(
    base: Int,
    val own: Int,
) : Base(base)

class Hidden(
    val shown: Int,
    private val hidden: Int,
) {
    val computed: Int
        get() = shown + hidden

    val delegated: Int by lazy { hidden }
}

data class Keywords(
    val `in`: Int,
    val `object`: String,
)

@RequiresOptIn
annotation class ExperimentalFixture

@ExperimentalFixture
data class Experimental(
    val note: String,
)

@OptIn(ExperimentalFixture::class)
data class Holder(
    val experimental: Experimental,
)

data class Legacy(
    val kept: Int,
    @Deprecated("gone", level = DeprecationLevel.ERROR)
    val removed: Int,
)

data class Drawing(
    val shapes: List<Shape>,
    val points: Points,
    val plain: Plain,
    val pair: Pair<Int, Int>,
)

// generated code can't read the classes below, compiling this module checks the processor skips them

@Suppress("UnusedPrivateClass")
private data class PrivateState(
    val value: Int,
)

class Owner(
    val name: String,
) {
    @Suppress("UnusedPrivateClass")
    private class Secret(
        val value: Int,
    )

    companion object {
        const val DEFAULT = "owner"
    }
}

abstract class Figure(
    val sides: Int,
)

enum class Color {
    Red,
}

@Suppress("unused")
fun local(): Any {
    data class Local(
        val value: Int,
    )

    return Local(1)
}
