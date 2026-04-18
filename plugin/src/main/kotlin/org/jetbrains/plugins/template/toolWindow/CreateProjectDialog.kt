package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBTextField
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.rows
import javax.swing.JComponent
import javax.swing.Action

/**
 * Dialog for creating a new project.
 * Contains fields for project ID, name, and description.
 */
class CreateProjectDialog : DialogWrapper(true) {

    private val projectIdField = JBTextField(20)
    private val projectNameField = JBTextField(20)
    private val projectDescriptionArea = JBTextArea(5, 20).apply {
        lineWrap = true
        wrapStyleWord = true
    }

    var projectId: String = ""
        private set
    var projectName: String = ""
        private set
    var projectDescription: String = ""
        private set

    init {
        title = "Create New Project"
        init()
    }

    override fun createCenterPanel(): JComponent {
        return panel {
            row("Project ID:*") {
                cell(projectIdField)
                    .resizableColumn()
            }
            row("Project Name:*") {
                cell(projectNameField)
                    .resizableColumn()
            }
            row("Description:") {
                scrollCell(projectDescriptionArea)
                    .resizableColumn()
                    .rows(5)
            }
            row {
                text("* Required fields")
            }
        }
    }

    override fun doOKAction() {
        if (isValidInput()) {
            projectId = projectIdField.text.trim()
            projectName = projectNameField.text.trim()
            projectDescription = projectDescriptionArea.text.trim()
            super.doOKAction()
        }
    }

    private fun isValidInput(): Boolean {
        val id = projectIdField.text.trim()
        val name = projectNameField.text.trim()

        when {
            id.isEmpty() -> {
                setErrorText("Project ID is required")
                return false
            }
            name.isEmpty() -> {
                setErrorText("Project Name is required")
                return false
            }
            else -> {
                setErrorText(null)
                return true
            }
        }
    }

    override fun createActions(): Array<Action> {
        return arrayOf(okAction, cancelAction)
    }
}
