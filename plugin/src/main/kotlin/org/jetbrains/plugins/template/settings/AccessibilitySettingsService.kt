package org.jetbrains.plugins.template.settings

import com.intellij.openapi.components.*
import com.intellij.openapi.project.Project

/**
 * Persistent settings for the AccessForge plugin.
 * Stores project-level configuration that survives IDE restarts.
 */
@Service(Service.Level.PROJECT)
@State(
    name = "AccessibilitySettings",
    storages = [Storage("AccessibilitySettings.xml")]
)
class AccessibilitySettingsService :
    SimplePersistentStateComponent<AccessibilitySettingsState>(AccessibilitySettingsState()) {

    companion object {
        fun getInstance(project: Project): AccessibilitySettingsService =
            project.getService(AccessibilitySettingsService::class.java)
    }
}

/**
 * State object holding all persisted settings values.
 * Uses BaseState property delegates for automatic change tracking.
 */
class AccessibilitySettingsState : BaseState() {
    /** URL where the frontend project is running (e.g. http://localhost:3000) */
    var projectUrl by string("http://localhost:3000")

    /** Selected project identifier */
    var selectedProjectId by string("")

    /** Selected project name */
    var selectedProjectName by string("")

    /** Selected project description */
    var selectedProjectDescription by string("")

    // TODO: Migrate API key to com.intellij.credentialStore.PasswordSafe for production use.
    //       Storing API keys in plain XML is NOT secure — this is a temporary mock.
    /** OpenAI API key (temporary plain-text storage) */
    var openAiApiKey by string("")

    var mongoUri by string("")
}
