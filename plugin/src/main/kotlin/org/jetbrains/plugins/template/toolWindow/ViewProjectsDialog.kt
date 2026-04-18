package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import org.jetbrains.plugins.template.model.AccessibilityProject
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.table.DefaultTableModel
import javax.swing.ListSelectionModel
import javax.swing.Action

/**
 * Dialog for displaying and choosing projects in a table format.
 */
class ViewProjectsDialog(
    private val projects: List<AccessibilityProject>,
    private val selectedProjectId: String?
) : DialogWrapper(true) {

    var selectedProject: AccessibilityProject? = null
        private set

    private val tableModel = object : DefaultTableModel(
        arrayOf<Array<Any>>(),
        arrayOf("Project ID", "Project Name", "Description")
    ) {
        // Make table read-only
        override fun isCellEditable(row: Int, column: Int) = false
    }

    private val projectsTable = JBTable(tableModel).apply {
        setShowGrid(true)
        selectionModel.selectionMode = ListSelectionModel.SINGLE_SELECTION
        autoResizeMode = JBTable.AUTO_RESIZE_ALL_COLUMNS

        // Set column widths
        columnModel.getColumn(0).preferredWidth = 100 // Project ID
        columnModel.getColumn(1).preferredWidth = 150 // Project Name  
        columnModel.getColumn(2).preferredWidth = 300 // Description
    }

    private lateinit var centerPanelComponent: JPanel

    init {
        title = "Choose Project"
        init()
        loadProjectsData()
    }

    override fun createCenterPanel(): JComponent {
        centerPanelComponent = JPanel(BorderLayout())

        // Header
        val headerLabel = JBLabel("Choose a project from the list").apply {
            font = font.deriveFont(14f)
        }
        centerPanelComponent.add(headerLabel, BorderLayout.NORTH)

        // Table with scroll pane
        val scrollPane = JBScrollPane(projectsTable).apply {
            preferredSize = Dimension(600, 400)
        }
        centerPanelComponent.add(scrollPane, BorderLayout.CENTER)

        // Info label
        val infoLabel = JBLabel("Total projects: ${tableModel.rowCount}").apply {
            font = font.deriveFont(11f)
        }
        centerPanelComponent.add(infoLabel, BorderLayout.SOUTH)

        return centerPanelComponent
    }

    private fun loadProjectsData() {
        tableModel.rowCount = 0

        projects.forEach { project ->
            tableModel.addRow(arrayOf(project.id, project.name, project.description))
        }

        if (!selectedProjectId.isNullOrBlank()) {
            val selectedIndex = projects.indexOfFirst { it.id == selectedProjectId }
            if (selectedIndex >= 0) {
                projectsTable.selectionModel.setSelectionInterval(selectedIndex, selectedIndex)
            }
        }
    }

    override fun doOKAction() {
        val selectedRow = projectsTable.selectedRow
        if (selectedRow < 0) {
            setErrorText("Please select a project")
            return
        }

        selectedProject = projects[selectedRow]
        super.doOKAction()
    }

    override fun createActions(): Array<Action> {
        okAction.putValue(Action.NAME, "Choose")
        return arrayOf(okAction, cancelAction)
    }
}
