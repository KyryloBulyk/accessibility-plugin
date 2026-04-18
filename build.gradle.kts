plugins {
    base
    id("org.jetbrains.kotlin.jvm") apply false
    id("org.jetbrains.changelog") apply false
}

// Build only the plugin module from the repository root.
tasks.named("build") {
    dependsOn(":plugin:buildPlugin")
}
