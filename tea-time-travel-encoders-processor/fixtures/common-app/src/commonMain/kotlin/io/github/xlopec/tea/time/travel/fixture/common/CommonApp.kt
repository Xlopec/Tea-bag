package io.github.xlopec.tea.time.travel.fixture.common

import io.github.xlopec.tea.time.travel.component.Encoders
import io.github.xlopec.tea.time.travel.component.GenerateEncoders
import io.github.xlopec.tea.time.travel.generated.CommonFeatureEncoders

data class CommonState(
    val last: CommonMessage?,
)

@GenerateEncoders
interface CommonEncoders : Encoders<CommonMessage, CommonState, Nothing>

// common code creates the encoders, so does a multiplatform app creating its debuggable component. Common code
// can't discover the encoders of other modules, so they're passed explicitly
fun commonEncoders(): Encoders<CommonMessage, CommonState, Nothing> = CommonEncoders(CommonFeatureEncoders.types)
