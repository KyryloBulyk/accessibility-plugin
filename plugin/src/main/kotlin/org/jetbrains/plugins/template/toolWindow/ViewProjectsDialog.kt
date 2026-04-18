package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.table.DefaultTableModel
import javax.swing.Action

/**
 * Dialog for displaying all projects in a table format.
 * Shows project ID, name, and description.
 */
class ViewProjectsDialog : DialogWrapper(true) {

    private val tableModel = object : DefaultTableModel(
        arrayOf<Array<Any>>(),
        arrayOf("Project ID", "Project Name", "Description")
    ) {
        // Make table read-only
        override fun isCellEditable(row: Int, column: Int) = false
    }

    private val projectsTable = JBTable(tableModel).apply {
        setShowGrid(true)
        autoResizeMode = JBTable.AUTO_RESIZE_ALL_COLUMNS

        // Set column widths
        columnModel.getColumn(0).preferredWidth = 100 // Project ID
        columnModel.getColumn(1).preferredWidth = 150 // Project Name  
        columnModel.getColumn(2).preferredWidth = 300 // Description
    }

    private lateinit var centerPanelComponent: JPanel

    init {
        title = "All Projects"
        init()

        // Load projects data (placeholder for now)
        loadProjectsData()
    }

    override fun createCenterPanel(): JComponent {
        centerPanelComponent = JPanel(BorderLayout())

        // Header
        val headerLabel = JBLabel("Projects Overview").apply {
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

    /**
     * Loads projects data into the table.
     * TODO: Replace with actual data loading logic.
     */
    private fun loadProjectsData() {
        // Clear existing data
        tableModel.rowCount = 0

        // TODO: Replace with actual project data loading
        // For now, adding sample data to show the structure
        val sampleProjects = listOf(
            arrayOf("PRJ001", "Sample Project 1", "This is a sample accessibility project for demonstration"),
            arrayOf("PRJ002", "Web App Audit", "Accessibility audit for the main web application"),
            arrayOf("PRJ003", "Mobile Interface", "Mobile app accessibility improvements project")
        )

        sampleProjects.forEach { project ->
            tableModel.addRow(project)
        }
    }

    /**
     * Refreshes the projects table with current data.
     * Call this method after adding/removing projects.
     */
    fun refreshProjects() {
        loadProjectsData()
        // Update info label if the center panel has been created
        if (::centerPanelComponent.isInitialized) {
            val infoLabel = centerPanelComponent.getComponent(2) as JBLabel
            infoLabel.text = "Total projects: ${tableModel.rowCount}"
        }
    }

    override fun createActions(): Array<Action> = arrayOf(okAction)
}
