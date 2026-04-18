package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService
import java.awt.*
import javax.swing.*

/**
 * Settings tab UI.
 *
 * Contains:
 *  - "Create new project" button (mock — shows notification)
 *  - OpenAI API Key input (password field)
 *  - Project URL input (text field)
 *
 * All values are persisted via AccessibilitySettingsService.
 */
class SettingsPanel(private val project: Project) {

    fun getContent(): JComponent {
        val settings = AccessibilitySettingsService.getInstance(project)
        val state = settings.state

        val root = JBPanel<JBPanel<*>>(BorderLayout(0, 0))

        // ── Main form area ───────────────────────────────────────────
        val formPanel = JBPanel<JBPanel<*>>(GridBagLayout())
        formPanel.border = BorderFactory.createEmptyBorder(16, 16, 16, 16)
        val gbc = GridBagConstraints().apply {
            insets = Insets(6, 0, 6, 8)
            anchor = GridBagConstraints.WEST
            fill = GridBagConstraints.HORIZONTAL
        }

        // ── Section: Project ─────────────────────────────────────────
        val projectSectionLabel = JBLabel("Project").apply {
            font = font.deriveFont(Font.BOLD, 14f)
        }
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2; gbc.weightx = 1.0
        formPanel.add(projectSectionLabel, gbc)

        // Separator
        gbc.gridy = 1; gbc.gridwidth = 2
        formPanel.add(JSeparator(), gbc)

        // "Create new project" button
        val createProjectButton = JButton("Create new project").apply {
            addActionListener {
                val dialog = CreateProjectDialog()
                if (dialog.showAndGet()) {
                    // TODO: Implement actual project creation business logic
                    // Use dialog.projectId, dialog.projectName, dialog.projectDescription

                    JOptionPane.showMessageDialog(
                        this,
                        "Project created successfully!\n" +
                                "ID: ${dialog.projectId}\n" +
                                "Name: ${dialog.projectName}\n" +
                                "Description: ${dialog.projectDescription}",
                        "Project Created",
                        JOptionPane.INFORMATION_MESSAGE
                    )
                }
            }
        }
        gbc.gridy = 2; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(createProjectButton, gbc)

        val viewProjectsButton = JButton("View All Projects").apply {
            addActionListener {
                val dialog = ViewProjectsDialog()
                dialog.show()
            }
        }
        gbc.gridy = 3; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(viewProjectsButton, gbc)

        // ── Section: API Configuration ───────────────────────────────
        gbc.fill = GridBagConstraints.HORIZONTAL
        gbc.gridy = 4; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        val apiSectionLabel = JBLabel("API Configuration").apply {
            font = font.deriveFont(Font.BOLD, 14f)
        }
        gbc.gridy = 5; gbc.gridwidth = 2
        formPanel.add(apiSectionLabel, gbc)

        gbc.gridy = 6; gbc.gridwidth = 2
        formPanel.add(JSeparator(), gbc)

        // OpenAI API Key
        val apiKeyLabel = JBLabel("OpenAI API Key:")
        gbc.gridy = 7; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(apiKeyLabel, gbc)

        val apiKeyField = JBPasswordField().apply {
            text = state.openAiApiKey
            columns = 30
            // TODO: Use PasswordSafe instead of plain-text storage.
            //       See com.intellij.credentialStore.PasswordSafe
        }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(apiKeyField, gbc)

        // ── Section: Frontend ────────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 9; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(12), gbc)

        val frontendSectionLabel = JBLabel("Frontend").apply {
            font = font.deriveFont(Font.BOLD, 14f)
        }
        gbc.gridy = 10; gbc.gridwidth = 2
        formPanel.add(frontendSectionLabel, gbc)

        gbc.gridy = 11; gbc.gridwidth = 2
        formPanel.add(JSeparator(), gbc)

        // Project URL
        val projectUrlLabel = JBLabel("Project URL:")
        gbc.gridy = 12; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0
        formPanel.add(projectUrlLabel, gbc)

        val projectUrlField = JBTextField(state.projectUrl).apply {
            columns = 30
        }
        gbc.gridx = 1; gbc.weightx = 1.0
        formPanel.add(projectUrlField, gbc)

        val urlHintLabel = JBLabel("Where the frontend is running (e.g. http://localhost:3000)").apply {
            font = font.deriveFont(Font.ITALIC, 11f)
            foreground = Color.GRAY
        }
        gbc.gridy = 13; gbc.gridx = 1
        formPanel.add(urlHintLabel, gbc)

        // ── Save / Apply button ──────────────────────────────────────
        gbc.gridx = 0; gbc.gridy = 15; gbc.gridwidth = 2
        formPanel.add(Box.createVerticalStrut(16), gbc)

        val saveButton = JButton("Save Settings").apply {
            addActionListener {
                // Persist values to settings state
                state.openAiApiKey = String(apiKeyField.password)
                state.projectUrl = projectUrlField.text.trim()
                state.intIncrementModificationCount() // notify state change

                JOptionPane.showMessageDialog(
                    this,
                    "Settings saved successfully.",
                    "Settings",
                    JOptionPane.INFORMATION_MESSAGE
                )
            }
        }
        gbc.gridy = 16; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.WEST
        formPanel.add(saveButton, gbc)

        // Push everything to the top
        gbc.gridy = 17; gbc.weighty = 1.0; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.VERTICAL
        formPanel.add(Box.createVerticalGlue(), gbc)

        root.add(formPanel, BorderLayout.CENTER)
        return root
    }
}
