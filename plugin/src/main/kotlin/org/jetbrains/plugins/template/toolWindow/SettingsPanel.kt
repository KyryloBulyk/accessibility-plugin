package org.jetbrains.plugins.template.toolWindow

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

        val selectedProjectValue = JBLabel(formatSelectedProjectText(projectManager.getSelectedProject())).apply {
            foreground = Color.GRAY
        }

        val createProjectButton = JButton("Create new project").apply {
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
                    JOptionPane.showMessageDialog(this,
                        "Project created!\nSelected: ${dialog.projectName}",
                        "Project Created", JOptionPane.INFORMATION_MESSAGE)
                }
            }
        }
        gbc.gridy = 2; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(createProjectButton, gbc)

        val viewProjectsButton = JButton("View All Projects").apply {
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
                    JOptionPane.showMessageDialog(this,
                        "Selected: ${chosen.name}",
                        "Project Selected", JOptionPane.INFORMATION_MESSAGE)
                }
            }
        }
        gbc.gridy = 3
        formPanel.add(viewProjectsButton, gbc)

        gbc.fill = GridBagConstraints.HORIZONTAL
        gbc.gridy = 4; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("Selected Project:"), gbc)
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(selectedProjectValue, gbc)

        // ── Section: API Configuration ────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 5; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        gbc.gridy = 6
        formPanel.add(JBLabel("API Configuration").apply { font = font.deriveFont(Font.BOLD, 14f) }, gbc)

        gbc.gridy = 7
        formPanel.add(JSeparator(), gbc)

        gbc.gridy = 8; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("OpenAI API Key:"), gbc)
        val apiKeyField = JBPasswordField().apply { text = state.openAiApiKey; columns = 30 }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(apiKeyField, gbc)

        // ── Section: Frontend ─────────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 9; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        gbc.gridy = 10
        formPanel.add(JBLabel("Frontend").apply { font = font.deriveFont(Font.BOLD, 14f) }, gbc)

        gbc.gridy = 11
        formPanel.add(JSeparator(), gbc)

        gbc.gridy = 12; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("Project URL:"), gbc)
        val projectUrlField = JBTextField(state.projectUrl).apply { columns = 30 }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(projectUrlField, gbc)

        gbc.gridy = 13; gbc.gridx = 1
        formPanel.add(JBLabel("Where the frontend is running (e.g. http://localhost:5174)").apply {
            font = font.deriveFont(Font.ITALIC, 11f); foreground = Color.GRAY
        }, gbc)

        // ── Section: Team / MongoDB ───────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 14; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        gbc.gridy = 15
        formPanel.add(JBLabel("Team (optional)").apply { font = font.deriveFont(Font.BOLD, 14f) }, gbc)

        gbc.gridy = 16
        formPanel.add(JSeparator(), gbc)

        gbc.gridy = 17; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(JBLabel("MongoDB URI:"), gbc)
        val mongoUriField = JBTextField(state.mongoUri.orEmpty()).apply { columns = 30 }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(mongoUriField, gbc)

        gbc.gridy = 18; gbc.gridx = 1
        formPanel.add(JBLabel("Leave blank for solo mode. Set to save reports for your team.").apply {
            font = font.deriveFont(Font.ITALIC, 11f); foreground = Color.GRAY
        }, gbc)

        // ── Save ──────────────────────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 19; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(16), gbc)

        val saveButton = JButton("Save Settings").apply {
            addActionListener {
                state.openAiApiKey = String(apiKeyField.password)
                state.projectUrl   = projectUrlField.text.trim()
                state.mongoUri     = mongoUriField.text.trim()
                state.intIncrementModificationCount()
                JOptionPane.showMessageDialog(this, "Settings saved.", "Settings", JOptionPane.INFORMATION_MESSAGE)
            }
        }
        gbc.gridy = 20; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(saveButton, gbc)

        gbc.gridy = 21; gbc.weighty = 1.0; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.VERTICAL
        formPanel.add(Box.createVerticalGlue(), gbc)

        root.add(formPanel, BorderLayout.CENTER)
        return root
    }

    private fun formatSelectedProjectText(project: AccessibilityProject?): String =
        if (project == null) "Not selected"
        else "${project.name} (${project.id})"
}