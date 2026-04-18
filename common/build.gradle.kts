plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(kotlin("stdlib"))
    implementation("com.deque:axe-selenium:3.0")
    implementation("org.json:json:20231013")
}
