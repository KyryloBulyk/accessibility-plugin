package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

/**
 * Factory that creates the Optimus Plugin tool window.
 *
 * Registers three Content tabs via ContentManager (IntelliJ Platform best practice):
 *   1. Analysis    — runs axe-core and displays the accessibility report
 *   2. Suggestions — category filter + issue list + AI-suggested diff view
 *   3. Settings    — plugin configuration (API key, project URL, etc.)
 *
 * The tool window is anchored to the RIGHT side of the IDE (configured in plugin.xml).
 */
class MyToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val contentFactory = ContentFactory.getInstance()
        val contentManager = toolWindow.contentManager

        // Tab 2: створюємо першим, щоб передати reference в AnalysisPanel
        val suggestionsPanel = SuggestionsPanel(project)
        val suggestionsContent = contentFactory.createContent(
            suggestionsPanel.getContent(),
            "Suggestions",
            false
        ).also { it.isCloseable = false }

// Tab 1: передаємо suggestionsPanel
        val analysisContent = contentFactory.createContent(
            AnalysisPanel(project, suggestionsPanel).getContent(),
            "Analysis",
            false
        ).also { it.isCloseable = false }

        // Tab 3: Settings — API key, project URL, create project
        val settingsContent = contentFactory.createContent(
            SettingsPanel(project).getContent(),
            "Settings",
            false
        ).also { it.isCloseable = false }

        contentManager.addContent(analysisContent)
        contentManager.addContent(suggestionsContent)
        contentManager.addContent(settingsContent)
    }

    override fun shouldBeAvailable(project: Project) = true
}