package io.github.xlopec.tea.time.travel.fixture.feature.service

// not state, the module excludes it from its generated encoders
class FeatureService(
    val endpoint: String,
) {
    override fun toString(): String = "FeatureService($endpoint)"
}
