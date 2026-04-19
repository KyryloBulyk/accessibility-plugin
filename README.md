# Optimus Plugin

Optimus Plugin is an IntelliJ IDEA (JetBrains) plugin that helps you verify the accessibility of your UI using the **Axe-core** engine.

## Features
- **Accessibility Analysis:** Quickly check your UI against accessibility standards.
- **Dedicated Tool Window:** Convenient tabs for Analysis, Suggestions, and Settings.
- **MongoDB Integration:** Specify a database URI to save or sync analysis results.

## How to Run
Since this is an IntelliJ platform plugin, it is launched via Gradle:

```bash
# Clone the repository
git clone <your-repository-url>
cd accessibility-plugin

# Run a test IDE instance with the plugin installed
./gradlew runIde
```

## How to Use
1. Upon running `runIde`, a new IDE instance will open with the plugin installed.
2. Find the **Optimus Plugin** side panel (or open it via `View -> Tool Windows`).
3. Open the **Settings** tab and enter your MongoDB URI.
4. Navigate to the **Analysis** tab to start testing and get results from Axe-core.

## Requirements
- Java 21+ (or the version supported by your Gradle toolchain)
- IntelliJ IDEA (Community, Ultimate, or other compatible JetBrains IDEs)
