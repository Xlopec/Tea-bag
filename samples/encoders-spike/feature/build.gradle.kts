plugins {
    kotlin("jvm")
    alias(libs.plugins.ksp)
}

dependencies {
    implementation(projects.teaTimeTravel)
    ksp(projects.teaTimeTravelEncodersProcessor)
}

ksp {
    arg("tea.encoders.module", "spike feature")
}
