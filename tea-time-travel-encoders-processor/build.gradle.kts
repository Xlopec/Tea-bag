import dev.detekt.gradle.Detekt

plugins {
    id("published-jvm-library-convention")
}

dependencies {
    implementation(libs.ksp.api)
}

// the fixtures are test projects of their own
tasks.withType<Detekt>().configureEach {
    exclude("fixtures/**")
}
