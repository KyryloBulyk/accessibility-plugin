package org.jetbrains.plugins.template.toolWindow

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.project.Project
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import java.awt.*
import javax.swing.*
import javax.swing.border.EmptyBorder

/**
 * Suggestions tab UI.
 *
 * Split into two areas:
 *
 * TOP - Category filter (Violations / Incomplete Checks / Inapplicable Rules)
 *       + scrollable list of issues for the selected category
 *
 * BOTTOM - Diff view showing the AI-suggested fix for the selected issue.
 *          Uses IntelliJ's DiffManager for native diff rendering.
 *
 * Currently uses MOCK DATA and MOCK FIXES.
 * TODO: Wire up to real AxeResult data and OpenAI API calls.
 */
class SuggestionsPanel(private val project: Project) {

    // ── Categories ───────────────────────────────────────────────────
    private enum class Category(val displayName: String) {
        VIOLATIONS("Violations"),
        INCOMPLETE("Incomplete Checks"),
        INAPPLICABLE("Inapplicable Rules")
    }

    // ── Data classes ─────────────────────────────────────────────────
    data class SuggestionItem(
        val title: String,
        val impact: String,
        val affectedCount: Int,
        val originalHtml: String,
        val fixedHtml: String
    )

    fun getContent(): JComponent {
        val splitter = JBSplitter(true, 0.5f).apply {
            dividerWidth = 4
        }

        // ── TOP: Category filter + issue list ────────────────────────
        val topPanel = JBPanel<JBPanel<*>>(BorderLayout(0, 8)).apply {
            border = EmptyBorder(10, 10, 4, 10)
        }

        // Category selector (toggle button group)
        val categoryPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 4, 0))
        val buttonGroup = ButtonGroup()
        val violationsBtn = JToggleButton(Category.VIOLATIONS.displayName, true)
        val incompleteBtn = JToggleButton(Category.INCOMPLETE.displayName)
        val inapplicableBtn = JToggleButton(Category.INAPPLICABLE.displayName)
        buttonGroup.add(violationsBtn)
        buttonGroup.add(incompleteBtn)
        buttonGroup.add(inapplicableBtn)
        categoryPanel.add(violationsBtn)
        categoryPanel.add(incompleteBtn)
        categoryPanel.add(inapplicableBtn)
        topPanel.add(categoryPanel, BorderLayout.NORTH)

        // Issue list
        val listModel = DefaultListModel<SuggestionItem>()
        val issueList = JBList(listModel).apply {
            selectionMode = ListSelectionModel.SINGLE_SELECTION
            cellRenderer = SuggestionCellRenderer()
        }

        // ── BOTTOM: Diff / fix view area ─────────────────────────────
        val bottomPanel = JBPanel<JBPanel<*>>(BorderLayout()).apply {
            border = EmptyBorder(4, 10, 10, 10)
        }

        val placeholderLabel = JBLabel(
            "<html><center>Select an issue above to see the AI-suggested fix.<br/>" +
            "<i>(OpenAI integration will be connected later)</i></center></html>",
            SwingConstants.CENTER
        ).apply {
            foreground = Color.GRAY
        }
        bottomPanel.add(placeholderLabel, BorderLayout.CENTER)

        // "Get AI Fix" button — triggers mock diff display
        val getFixButton = JButton("Get AI Fix").apply {
            isEnabled = false
        }
        val openDiffButton = JButton("Open in Diff Viewer").apply {
            isEnabled = false
        }
        val buttonRow = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 6, 4))
        buttonRow.add(getFixButton)
        buttonRow.add(openDiffButton)
        bottomPanel.add(buttonRow, BorderLayout.NORTH)

        // Diff preview text area (inline preview before opening full diff)
        val diffPreviewArea = JTextArea().apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
            font = Font(Font.MONOSPACED, Font.PLAIN, 12)
            border = EmptyBorder(8, 8, 8, 8)
            isVisible = false
        }
        val diffScroll = JBScrollPane(diffPreviewArea).apply {
            isVisible = false
        }

        // ── Wiring: category switching ───────────────────────────────
        fun loadCategory(category: Category) {
            listModel.clear()
            getFixButton.isEnabled = false
            openDiffButton.isEnabled = false
            diffPreviewArea.isVisible = false
            diffScroll.isVisible = false
            bottomPanel.remove(diffScroll)
            bottomPanel.add(placeholderLabel, BorderLayout.CENTER)
            bottomPanel.revalidate()
            bottomPanel.repaint()

            val items = when (category) {
                Category.VIOLATIONS -> getMockViolationSuggestions()
                Category.INCOMPLETE -> getMockIncompleteSuggestions()
                Category.INAPPLICABLE -> getMockInapplicableSuggestions()
            }
            items.forEach { listModel.addElement(it) }
        }

        violationsBtn.addActionListener { loadCategory(Category.VIOLATIONS) }
        incompleteBtn.addActionListener { loadCategory(Category.INCOMPLETE) }
        inapplicableBtn.addActionListener { loadCategory(Category.INAPPLICABLE) }

        // ── Wiring: issue selection ──────────────────────────────────
        issueList.addListSelectionListener { e ->
            if (!e.valueIsAdjusting) {
                val selected = issueList.selectedValue
                getFixButton.isEnabled = selected != null
                openDiffButton.isEnabled = false
                diffPreviewArea.isVisible = false
                diffScroll.isVisible = false
            }
        }

        // ── Wiring: "Get AI Fix" button ──────────────────────────────
        getFixButton.addActionListener {
            val selected = issueList.selectedValue ?: return@addActionListener

            // TODO: Replace this mock with a real OpenAI API call.
            //       Send the original HTML and violation description to GPT
            //       and receive the fixed HTML back. Then display the diff.
            //
            //       Example flow:
            //       1. Get API key from AccessibilitySettingsService
            //       2. Build prompt with violation info + original HTML
            //       3. Call OpenAI API on a pooled thread
            //       4. Parse response and show diff

            // Mock: display the hardcoded fix preview
            bottomPanel.remove(placeholderLabel)
            diffPreviewArea.text = buildString {
                appendLine("── ORIGINAL ──")
                appendLine(selected.originalHtml)
                appendLine()
                appendLine("── SUGGESTED FIX ──")
                appendLine(selected.fixedHtml)
            }
            diffPreviewArea.isVisible = true
            diffScroll.isVisible = true
            bottomPanel.add(diffScroll, BorderLayout.CENTER)
            bottomPanel.revalidate()
            bottomPanel.repaint()
            openDiffButton.isEnabled = true
        }

        // ── Wiring: "Open in Diff Viewer" button ────────────────────
        openDiffButton.addActionListener {
            val selected = issueList.selectedValue ?: return@addActionListener

            // Open IntelliJ's native diff viewer
            val factory = DiffContentFactory.getInstance()
            val originalContent = factory.create(project, selected.originalHtml)
            val fixedContent = factory.create(project, selected.fixedHtml)

            val request = SimpleDiffRequest(
                "AccessForge: Suggested Fix — ${selected.title}",
                originalContent,
                fixedContent,
                "Original",
                "Suggested Fix"
            )
            DiffManager.getInstance().showDiff(project, request)
        }

        // Initial load
        loadCategory(Category.VIOLATIONS)

        topPanel.add(JBScrollPane(issueList), BorderLayout.CENTER)
        splitter.firstComponent = topPanel
        splitter.secondComponent = bottomPanel

        return splitter
    }

    // ── Cell Renderer ────────────────────────────────────────────────

    private class SuggestionCellRenderer : ListCellRenderer<SuggestionItem> {
        override fun getListCellRendererComponent(
            list: JList<out SuggestionItem>,
            value: SuggestionItem?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean
        ): Component {
            val panel = JBPanel<JBPanel<*>>(BorderLayout(8, 2)).apply {
                border = EmptyBorder(6, 8, 6, 8)
                isOpaque = true
                background = if (isSelected)
                    UIManager.getColor("List.selectionBackground") ?: Color(0x33, 0x66, 0xCC)
                else
                    UIManager.getColor("List.background") ?: Color.WHITE
            }

            val titleLabel = JBLabel("${index + 1}. ${value?.title ?: ""}").apply {
                font = font.deriveFont(Font.BOLD, 12f)
                foreground = if (isSelected)
                    UIManager.getColor("List.selectionForeground") ?: Color.WHITE
                else
                    UIManager.getColor("List.foreground") ?: Color.BLACK
            }
            panel.add(titleLabel, BorderLayout.CENTER)

            if (value != null && value.impact.isNotBlank()) {
                val impactColor = when (value.impact.lowercase()) {
                    "critical" -> Color(0xCC, 0x00, 0x00)
                    "serious" -> Color(0xE6, 0x5C, 0x00)
                    "moderate" -> Color(0xCC, 0x99, 0x00)
                    "minor" -> Color(0x66, 0x99, 0x00)
                    else -> Color.GRAY
                }
                val badge = JBLabel(" ${value.impact.uppercase()} ").apply {
                    foreground = Color.WHITE
                    isOpaque = true
                    background = impactColor
                    font = font.deriveFont(Font.BOLD, 10f)
                    border = EmptyBorder(1, 4, 1, 4)
                }
                val infoPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
                    isOpaque = false
                    add(badge)
                    add(JBLabel("(${value.affectedCount})").apply {
                        foreground = if (isSelected)
                            UIManager.getColor("List.selectionForeground") ?: Color.WHITE
                        else Color.GRAY
                    })
                }
                panel.add(infoPanel, BorderLayout.EAST)
            }

            return panel
        }
    }

    // ── Mock Data ────────────────────────────────────────────────────
    // TODO: Replace with real data from AxeResult after analysis is run.

    private fun getMockViolationSuggestions(): List<SuggestionItem> = listOf(
        SuggestionItem(
            title = "Document should not have more than one contentinfo landmark",
            impact = "moderate",
            affectedCount = 1,
            originalHtml = "<footer class=\"footer-top footer\">\n  <!-- footer content -->\n</footer>",
            fixedHtml = "<footer class=\"footer-top footer\" role=\"contentinfo\" aria-label=\"Main footer\">\n  <!-- footer content -->\n</footer>"
        ),
        SuggestionItem(
            title = "Landmarks should have a unique role or role/label/title combination",
            impact = "moderate",
            affectedCount = 2,
            originalHtml = "<aside class=\"container\" role=\"complementary\">\n  <!-- sidebar content -->\n</aside>",
            fixedHtml = "<aside class=\"container\" role=\"complementary\" aria-label=\"Sidebar navigation\">\n  <!-- sidebar content -->\n</aside>"
        ),
        SuggestionItem(
            title = "Links must have discernible text",
            impact = "serious",
            affectedCount = 1,
            originalHtml = "<a href=\"https://www.tiktok.com/@kpiuaofficial\" alt=\"official tiktok\" target=\"_blank\"> </a>",
            fixedHtml = "<a href=\"https://www.tiktok.com/@kpiuaofficial\" target=\"_blank\" aria-label=\"Official TikTok page\">\n  <span class=\"sr-only\">TikTok</span>\n</a>"
        ),
        SuggestionItem(
            title = "All page content should be contained by landmarks",
            impact = "moderate",
            affectedCount = 5,
            originalHtml = "<div class=\"st-total\">\n  <span class=\"st-label\">39.8k</span>\n  <span class=\"st-shares\">Shares</span>\n</div>",
            fixedHtml = "<div class=\"st-total\" role=\"region\" aria-label=\"Share statistics\">\n  <span class=\"st-label\">39.8k</span>\n  <span class=\"st-shares\">Shares</span>\n</div>"
        )
    )

    private fun getMockIncompleteSuggestions(): List<SuggestionItem> = listOf(
        SuggestionItem(
            title = "Elements must meet minimum color contrast ratio thresholds",
            impact = "serious",
            affectedCount = 1,
            originalHtml = "<h2>Корисна інформація</h2>",
            fixedHtml = "<h2 style=\"color: #1a1a1a; text-shadow: 0 0 4px rgba(255,255,255,0.8);\">Корисна інформація</h2>"
        ),
        SuggestionItem(
            title = "Frames should be tested with axe-core",
            impact = "critical",
            affectedCount = 6,
            originalHtml = "<iframe width=\"100%\" height=\"270\" src=\"https://www.youtube.com/embed/v6VEc80kt94\" title=\"HeatTech Hackathon\">\n</iframe>",
            fixedHtml = "<iframe width=\"100%\" height=\"270\" src=\"https://www.youtube.com/embed/v6VEc80kt94\" title=\"HeatTech Hackathon\" loading=\"lazy\">\n  <p>Video: HeatTech Hackathon (requires JavaScript)</p>\n</iframe>"
        )
    )

    private fun getMockInapplicableSuggestions(): List<SuggestionItem> = listOf(
        SuggestionItem(
            title = "accesskey attribute value should be unique",
            impact = "",
            affectedCount = 0,
            originalHtml = "<!-- No affected elements — rule is inapplicable -->",
            fixedHtml = "<!-- No fix needed — rule does not apply to this page -->"
        ),
        SuggestionItem(
            title = "ARIA commands must have an accessible name",
            impact = "",
            affectedCount = 0,
            originalHtml = "<!-- No affected elements — rule is inapplicable -->",
            fixedHtml = "<!-- No fix needed — rule does not apply to this page -->"
        ),
        SuggestionItem(
            title = "Buttons must have discernible text",
            impact = "",
            affectedCount = 0,
            originalHtml = "<!-- No affected elements — rule is inapplicable -->",
            fixedHtml = "<!-- No fix needed — rule does not apply to this page -->"
        )
    )
}
