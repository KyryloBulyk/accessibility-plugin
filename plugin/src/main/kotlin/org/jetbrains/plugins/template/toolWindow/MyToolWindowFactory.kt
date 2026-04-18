package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

/**
 * Factory that creates the AccessForge tool window.
 *
 * Registers three Content tabs via ContentManager (the IntelliJ Platform best practice):
 *   1. Analysis   — displays the accessibility report
 *   2. Suggestions — category filter + issue list + AI-suggested diff
 *   3. Settings   — plugin configuration (API key, project URL, etc.)
 *
 * The tool window is anchored to the RIGHT side of the IDE (configured in plugin.xml).
 * The close button (X) is provided by the IDE automatically for the tool window.
 */
class MyToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val contentFactory = ContentFactory.getInstance()
        val contentManager = toolWindow.contentManager

        // Tab 1: Analysis
        val analysisContent = contentFactory.createContent(
            AnalysisPanel(project).getContent(),
            "Analysis",
            false // isLockable
        )
        analysisContent.isCloseable = false

        // Tab 2: Suggestions
        val suggestionsContent = contentFactory.createContent(
            SuggestionsPanel(project).getContent(),
            "Suggestions",
            false
        )
        suggestionsContent.isCloseable = false

        // Tab 3: Settings
        val settingsContent = contentFactory.createContent(
            SettingsPanel(project).getContent(),
            "Settings",
            false
        )
        settingsContent.isCloseable = false

        // Add tabs in the desired order
        contentManager.addContent(analysisContent)
        contentManager.addContent(suggestionsContent)
        contentManager.addContent(settingsContent)
    }

    override fun shouldBeAvailable(project: Project) = true
}