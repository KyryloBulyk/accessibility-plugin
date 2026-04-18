package org.jetbrains.plugins.template.services

import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import org.jetbrains.plugins.template.model.AccessibilityProject
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService

/**
 * Project-level manager for available projects and currently selected project.
 */
@Service(Service.Level.PROJECT)
class AccessibilityProjectManager(private val project: Project) {

    private val settingsService = AccessibilitySettingsService.getInstance(project)

    private val projects = mutableListOf(
        AccessibilityProject(
            id = "PRJ001",
            name = "Sample Project 1",
            description = "This is a sample accessibility project for demonstration"
        ),
        AccessibilityProject(
            id = "PRJ002",
            name = "Web App Audit",
            description = "Accessibility audit for the main web application"
        ),
        AccessibilityProject(
            id = "PRJ003",
            name = "Mobile Interface",
            description = "Mobile app accessibility improvements project"
        )
    )

    fun getAllProjects(): List<AccessibilityProject> = projects.toList()

    fun addOrUpdateProject(projectToAdd: AccessibilityProject) {
        val existingIndex = projects.indexOfFirst { it.id.equals(projectToAdd.id, ignoreCase = true) }
        if (existingIndex >= 0) {
            projects[existingIndex] = projectToAdd
        } else {
            projects.add(projectToAdd)
        }

        // A newly created/updated project becomes the active choice immediately.
        selectProject(projectToAdd)
    }

    fun getSelectedProject(): AccessibilityProject? {
        val state = settingsService.state
        val selectedId = state.selectedProjectId?.trim().orEmpty()
        if (selectedId.isBlank()) {
            return null
        }

        return AccessibilityProject(
            id = selectedId,
            name = state.selectedProjectName?.trim().orEmpty(),
            description = state.selectedProjectDescription?.trim().orEmpty()
        )
    }

    fun selectProject(projectToSelect: AccessibilityProject) {
        val state = settingsService.state
        state.selectedProjectId = projectToSelect.id
        state.selectedProjectName = projectToSelect.name
        state.selectedProjectDescription = projectToSelect.description
        state.intIncrementModificationCount()
    }
}
