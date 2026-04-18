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
    implementation("org.mongodb:mongodb-driver-sync:5.1.4")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
