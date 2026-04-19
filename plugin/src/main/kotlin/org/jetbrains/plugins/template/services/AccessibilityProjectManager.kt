package org.jetbrains.plugins.template.services

import com.github.optimusgang.accessibility.dto.ProjectCreateRequest
import com.github.optimusgang.accessibility.repository.impl.MongoProjectRepository
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import org.jetbrains.plugins.template.model.AccessibilityProject
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService
import java.time.LocalDateTime

/**
 * Project-level manager for available projects and currently selected project.
 *
 * Two modes:
 *  - Solo (mongoUri blank) — projects stored in local in-memory list only
 *  - Team  (mongoUri set)  — projects loaded from / saved to MongoDB
 */
@Service(Service.Level.PROJECT)
class AccessibilityProjectManager(private val project: Project) {

    private val settingsService = AccessibilitySettingsService.getInstance(project)

    // Local fallback list used in solo mode
    private val localProjects = mutableListOf<AccessibilityProject>()

    // ── Public API ────────────────────────────────────────────────────

    fun getAllProjects(): List<AccessibilityProject> {
        val mongoUri = mongoUri()
        return if (mongoUri != null) {
            try {
                MongoProjectRepository(connectionString = mongoUri)
                    .getProjects()
                    .map { AccessibilityProject(it.projectId, it.name, it.description) }
            } catch (e: Exception) {
                localProjects.toList()
            }
        } else {
            localProjects.toList()
        }
    }

    fun addOrUpdateProject(projectToAdd: AccessibilityProject) {
        val mongoUri = mongoUri()
        if (mongoUri != null) {
            try {
                MongoProjectRepository(connectionString = mongoUri).saveProject(
                    ProjectCreateRequest(
                        projectId   = projectToAdd.id,
                        name        = projectToAdd.name,
                        description = projectToAdd.description,
                        createdAt   = LocalDateTime.now()
                    )
                )
            } catch (e: Exception) {
                // fallback to local
                upsertLocal(projectToAdd)
            }
        } else {
            upsertLocal(projectToAdd)
        }
        selectProject(projectToAdd)
    }

    fun getSelectedProject(): AccessibilityProject? {
        val state = settingsService.state
        val selectedId = state.selectedProjectId?.trim().orEmpty()
        if (selectedId.isBlank()) return null
        return AccessibilityProject(
            id          = selectedId,
            name        = state.selectedProjectName?.trim().orEmpty(),
            description = state.selectedProjectDescription?.trim().orEmpty()
        )
    }

    fun selectProject(projectToSelect: AccessibilityProject) {
        val state = settingsService.state
        state.selectedProjectId          = projectToSelect.id
        state.selectedProjectName        = projectToSelect.name
        state.selectedProjectDescription = projectToSelect.description
        state.intIncrementModificationCount()
    }

    // ── Private helpers ───────────────────────────────────────────────

    private fun mongoUri(): String? =
        settingsService.state.mongoUri.orEmpty().takeIf { it.isNotBlank() }

    private fun upsertLocal(p: AccessibilityProject) {
        val idx = localProjects.indexOfFirst { it.id.equals(p.id, ignoreCase = true) }
        if (idx >= 0) localProjects[idx] = p else localProjects.add(p)
    }

    fun clearSelectedProject() {
        val state = settingsService.state
        state.selectedProjectId = ""
        state.selectedProjectName = ""
        state.selectedProjectDescription = ""
        state.intIncrementModificationCount()
    }
}