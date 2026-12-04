import dev.detekt.gradle.Detekt

plugins {
    id("published-jvm-library-convention")
}

dependencies {
    implementation(libs.ksp.api)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnit()
}

// the fixtures are test projects of their own
tasks.withType<Detekt>().configureEach {
    exclude("fixtures/**")
}
