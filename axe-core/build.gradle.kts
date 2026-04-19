plugins {
    id("org.jetbrains.kotlin.jvm")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(kotlin("stdlib"))
    implementation(project(":common"))
    implementation("org.mongodb:mongodb-driver-sync:5.1.4")
    testImplementation(kotlin("test"))

    // Selenium — headless Chrome driver
    implementation("org.seleniumhq.selenium:selenium-java:4.9.1")
    implementation("org.seleniumhq.selenium:selenium-devtools-v111:4.9.1")

    // WebDriverManager — auto-downloads ChromeDriver
    implementation("io.github.bonigarcia:webdrivermanager:5.5.3")

    // axe-selenium — runs axe-core via Selenium
    implementation("com.deque:axe-selenium:3.0")

    // JSON parsing
    implementation("org.json:json:20231013")
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(21)
}