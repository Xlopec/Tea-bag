package io.github.xlopec.tea.time.travel.fixture.app

import io.github.xlopec.tea.time.travel.component.Encoders
import io.github.xlopec.tea.time.travel.component.GenerateEncoders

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
