plugins {
    kotlin("jvm")
    alias(libs.plugins.ksp)
}

dependencies {
    // generated encoders use plain function types and kotlinx json only, no tea-time-travel
    implementation(libs.serialization.json)
    ksp(projects.teaTimeTravelEncodersProcessor)
}

ksp {
    arg("tea.encoders.module", "fixture feature")
}
