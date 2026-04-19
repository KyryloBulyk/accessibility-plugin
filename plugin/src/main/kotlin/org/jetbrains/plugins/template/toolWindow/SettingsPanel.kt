package org.jetbrains.plugins.template.toolWindow

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import org.jetbrains.plugins.template.model.AccessibilityProject
import org.jetbrains.plugins.template.services.AccessibilityProjectManager
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService
import java.awt.*
import javax.swing.*

class SettingsPanel(private val project: Project) {

    fun getContent(): JComponent {
        val settings = AccessibilitySettingsService.getInstance(project)
        val state = settings.state
        val projectManager = project.getService(AccessibilityProjectManager::class.java)

        val root = JBPanel<JBPanel<*>>(BorderLayout(0, 0))
        val formPanel = JBPanel<JBPanel<*>>(GridBagLayout())
        formPanel.border = BorderFactory.createEmptyBorder(16, 16, 16, 16)
        val gbc = GridBagConstraints().apply {
            insets = Insets(6, 0, 6, 8)
            anchor = GridBagConstraints.WEST
            fill = GridBagConstraints.HORIZONTAL
        }

        // ── Section: Project ──────────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2; gbc.weightx = 1.0
        formPanel.add(JBLabel("Project").apply { font = font.deriveFont(Font.BOLD, 14f) }, gbc)

        gbc.gridy = 1
        formPanel.add(JSeparator(), gbc)

        // MongoDB URI — controls visibility of project buttons
        gbc.gridy = 2; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("MongoDB URI:"), gbc)
        val mongoUriField = JBTextField(state.mongoUri.orEmpty()).apply { columns = 30 }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(mongoUriField, gbc)

        gbc.gridy = 3; gbc.gridx = 1
        formPanel.add(JBLabel("Add a MongoDB URL to enable project management features").apply {
            font = font.deriveFont(Font.ITALIC, 11f); foreground = Color.GRAY
        }, gbc)

        val selectedProjectValue = JBLabel(formatSelectedProjectText(projectManager.getSelectedProject())).apply {
            foreground = Color.GRAY
        }

        val hasMongoUri = mongoUriField.text.isNotBlank()

        val createProjectButton = JButton("Create new project").apply {
            isVisible = hasMongoUri
            addActionListener {
                val dialog = CreateProjectDialog()
                if (dialog.showAndGet()) {
                    val createdProject = AccessibilityProject(
                        id          = dialog.projectId,
                        name        = dialog.projectName,
                        description = dialog.projectDescription
                    )
                    projectManager.addOrUpdateProject(createdProject)
                    projectManager.selectProject(createdProject)
                    selectedProjectValue.text = formatSelectedProjectText(projectManager.getSelectedProject())
                    NotificationGroupManager.getInstance()
                        .getNotificationGroup("Optimus Plugin Notifications")
                        .createNotification("Project '${dialog.projectName}' created and selected successfully", NotificationType.INFORMATION)
                        .notify(project)
                }
            }
        }
        gbc.gridy = 4; gbc.gridx = 0; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(createProjectButton, gbc)

        val viewProjectsButton = JButton("View All Projects").apply {
            isVisible = hasMongoUri
            addActionListener {
                val projects = try { projectManager.getAllProjects() } catch (e: Exception) { emptyList() }
                val dialog = ViewProjectsDialog(
                    projects          = projects,
                    selectedProjectId = projectManager.getSelectedProject()?.id
                )
                if (dialog.showAndGet()) {
                    val chosen = dialog.selectedProject ?: return@addActionListener
                    projectManager.selectProject(chosen)
                    selectedProjectValue.text = formatSelectedProjectText(chosen)
                    NotificationGroupManager.getInstance()
                        .getNotificationGroup("Optimus Plugin Notifications")
                        .createNotification("Selected project: ${chosen.name}", NotificationType.INFORMATION)
                        .notify(project)
                }
            }
        }
        gbc.gridy = 5
        formPanel.add(viewProjectsButton, gbc)

        val selectedProjectTitle = JBLabel("Selected Project:").apply { isVisible = hasMongoUri }
        gbc.fill = GridBagConstraints.HORIZONTAL
        gbc.gridy = 6; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(selectedProjectTitle, gbc)

        selectedProjectValue.isVisible = hasMongoUri
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(selectedProjectValue, gbc)

        // Toggle visibility when MongoDB URI field changes
        mongoUriField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            private fun update() {
                val hasText = mongoUriField.text.isNotBlank()
                createProjectButton.isVisible = hasText
                viewProjectsButton.isVisible  = hasText
                selectedProjectTitle.isVisible = hasText
                selectedProjectValue.isVisible = hasText
                if (!hasText) {
                    projectManager.clearSelectedProject()
                    selectedProjectValue.text = formatSelectedProjectText(null)
                }
            }
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) = update()
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) = update()
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) = update()
        })

        // ── Section: API Configuration ────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 7; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        gbc.gridy = 8
        formPanel.add(JBLabel("API Configuration").apply { font = font.deriveFont(Font.BOLD, 14f) }, gbc)

        gbc.gridy = 9
        formPanel.add(JSeparator(), gbc)

        gbc.gridy = 10; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("OpenAI API Key:"), gbc)
        val apiKeyField = JBPasswordField().apply { text = state.openAiApiKey; columns = 30 }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(apiKeyField, gbc)

        // ── Section: Frontend ─────────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 11; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        gbc.gridy = 12
        formPanel.add(JBLabel("Frontend").apply { font = font.deriveFont(Font.BOLD, 14f) }, gbc)

        gbc.gridy = 13
        formPanel.add(JSeparator(), gbc)

        gbc.gridy = 14; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("Project URL:"), gbc)
        val projectUrlField = JBTextField(state.projectUrl).apply { columns = 30 }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(projectUrlField, gbc)

        gbc.gridy = 15; gbc.gridx = 1
        formPanel.add(JBLabel("Where the frontend is running (e.g. http://localhost:5174)").apply {
            font = font.deriveFont(Font.ITALIC, 11f); foreground = Color.GRAY
        }, gbc)

        // ── Save ──────────────────────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 16; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(16), gbc)

        val saveButton = JButton("Save Settings").apply {
            addActionListener {
                state.mongoUri     = mongoUriField.text.trim()
                state.openAiApiKey = String(apiKeyField.password)
                state.projectUrl   = projectUrlField.text.trim()
                state.intIncrementModificationCount()
                NotificationGroupManager.getInstance()
                    .getNotificationGroup("Optimus Plugin Notifications")
                    .createNotification("Settings saved successfully", NotificationType.INFORMATION)
                    .notify(project)
            }
        }
        gbc.gridy = 17; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(saveButton, gbc)

        gbc.gridy = 18; gbc.weighty = 1.0; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.VERTICAL
        formPanel.add(Box.createVerticalGlue(), gbc)

        root.add(formPanel, BorderLayout.CENTER)
        return root
    }

    private fun formatSelectedProjectText(project: AccessibilityProject?): String =
        if (project == null) "Not selected"
        else "${project.name} (${project.id})"
}


