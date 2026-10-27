plugins {
    kotlin("jvm")
    alias(libs.plugins.ksp)
}

dependencies {
    implementation(projects.teaTimeTravel)
    implementation(projects.samples.encodersSpike.feature)
    ksp(projects.teaTimeTravelEncodersProcessor)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}

ksp {
    arg("tea.encoders.module", "spike app")
}

tasks.test {
    useJUnit()
}
