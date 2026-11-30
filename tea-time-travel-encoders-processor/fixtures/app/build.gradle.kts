plugins {
    kotlin("jvm")
    alias(libs.plugins.ksp)
}

dependencies {
    implementation(projects.teaTimeTravel)
    implementation(projects.teaTimeTravelEncodersProcessor.fixtures.feature)
    implementation(projects.teaTimeTravelEncodersProcessor.fixtures.library)
    ksp(projects.teaTimeTravelEncodersProcessor)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}

ksp {
    arg("tea.encoders.module", "fixture app")
}

tasks.test {
    useJUnit()
}
