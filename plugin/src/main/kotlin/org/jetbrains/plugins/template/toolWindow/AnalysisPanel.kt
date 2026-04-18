package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*
import javax.swing.border.EmptyBorder

/**
 * Analysis tab UI.
 *
 * Displays the accessibility report in a structure matching the HTML report:
 *  - Test Engine info
 *  - Test Metadata (URL, timestamp)
 *  - Violations (collapsible, with affected elements)
 *  - Incomplete Checks (collapsible, with affected elements)
 *  - Inapplicable Rules (collapsible, simplified)
 *
 * Currently populated with MOCK DATA. In production, data should come from
 * AxeResult parsed from the analysis run.
 */
class AnalysisPanel(private val project: Project) {

    // ── Colors ───────────────────────────────────────────────────────
    companion object {
        private val ACCENT_COLOR = Color(0xE2, 0x00, 0x74) // Magenta / T-Mobile pink
        private val CRITICAL_COLOR = Color(0xCC, 0x00, 0x00)
        private val SERIOUS_COLOR = Color(0xE6, 0x5C, 0x00)
        private val MODERATE_COLOR = Color(0xCC, 0x99, 0x00)
        private val MINOR_COLOR = Color(0x66, 0x99, 0x00)
        private val SECTION_BG = UIManager.getColor("Panel.background") ?: Color(0xF5, 0xF5, 0xF5)
    }

    fun getContent(): JComponent {
        val contentPanel = JBPanel<JBPanel<*>>().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = EmptyBorder(12, 12, 12, 12)
        }

        // ── Header: Test Engine ──────────────────────────────────────
        contentPanel.add(createSectionTitle("Accessibility Report"))
        contentPanel.add(Box.createVerticalStrut(8))
        contentPanel.add(createInfoRow("Test Engine", "axe-core v4.10.2"))
        contentPanel.add(Box.createVerticalStrut(4))

        // TODO: Replace mock data with real AxeResult.testEngine values
        contentPanel.add(createInfoRow("URL", "https://kpi.ua/"))
        contentPanel.add(createInfoRow("Timestamp", "2026-04-18T12:09:58.756Z"))
        contentPanel.add(Box.createVerticalStrut(16))

        // ── Violations ────────────────────────────────────────────────
        contentPanel.add(createSectionTitle("Violations — ${getMockViolations().size}"))
        contentPanel.add(Box.createVerticalStrut(4))
        for ((index, violation) in getMockViolations().withIndex()) {
            contentPanel.add(createIssueCard(index + 1, violation))
            contentPanel.add(Box.createVerticalStrut(6))
        }
        contentPanel.add(Box.createVerticalStrut(12))

        // ── Incomplete Checks ─────────────────────────────────────────
        contentPanel.add(createSectionTitle("Incomplete Checks — ${getMockIncomplete().size}"))
        contentPanel.add(Box.createVerticalStrut(4))
        for ((index, incomplete) in getMockIncomplete().withIndex()) {
            contentPanel.add(createIssueCard(index + 1, incomplete))
            contentPanel.add(Box.createVerticalStrut(6))
        }
        contentPanel.add(Box.createVerticalStrut(12))

        // ── Inapplicable Rules ────────────────────────────────────────
        contentPanel.add(createSectionTitle("Inapplicable Rules — ${getMockInapplicable().size}"))
        contentPanel.add(Box.createVerticalStrut(4))
        for ((index, rule) in getMockInapplicable().withIndex()) {
            contentPanel.add(createSimpleRuleCard(index + 1, rule))
            contentPanel.add(Box.createVerticalStrut(4))
        }

        // Push everything to the top
        contentPanel.add(Box.createVerticalGlue())

        val scrollPane = JBScrollPane(contentPanel).apply {
            horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
            border = null
        }
        return scrollPane
    }

    // ── UI Builders ──────────────────────────────────────────────────

    private fun createSectionTitle(text: String): JComponent {
        return JBLabel(text).apply {
            font = font.deriveFont(Font.BOLD, 15f)
            foreground = ACCENT_COLOR
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, preferredSize.height)
        }
    }

    private fun createInfoRow(label: String, value: String): JComponent {
        val row = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 24)
        }
        row.add(JBLabel("$label:").apply { font = font.deriveFont(Font.BOLD) })
        row.add(JBLabel(value))
        return row
    }

    /**
     * Creates a collapsible card for a violation / incomplete check.
     * Shows title, description, impact badge, and affected elements.
     */
    private fun createIssueCard(number: Int, issue: IssueData): JComponent {
        val card = JBPanel<JBPanel<*>>().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACCENT_COLOR, 1),
                EmptyBorder(10, 12, 10, 12)
            )
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }

        // Title row (clickable to collapse/expand details)
        val titleLabel = JBLabel("$number. ${issue.title}").apply {
            font = font.deriveFont(Font.BOLD, 13f)
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            alignmentX = Component.LEFT_ALIGNMENT
        }
        card.add(titleLabel)
        card.add(Box.createVerticalStrut(4))

        // Description
        val descLabel = JBLabel("<html><b>Description:</b> ${issue.description}</html>").apply {
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }
        card.add(descLabel)
        card.add(Box.createVerticalStrut(4))

        // Impact badge
        val impactColor = when (issue.impact.lowercase()) {
            "critical" -> CRITICAL_COLOR
            "serious" -> SERIOUS_COLOR
            "moderate" -> MODERATE_COLOR
            "minor" -> MINOR_COLOR
            else -> Color.GRAY
        }
        val impactLabel = JBLabel(" ${issue.impact.uppercase()} ").apply {
            foreground = Color.WHITE
            isOpaque = true
            background = impactColor
            font = font.deriveFont(Font.BOLD, 11f)
            border = EmptyBorder(2, 6, 2, 6)
            alignmentX = Component.LEFT_ALIGNMENT
        }
        card.add(impactLabel)
        card.add(Box.createVerticalStrut(4))

        // Help link
        val helpLabel = JBLabel("<html><a href='${issue.helpUrl}'>Learn more</a></html>").apply {
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            alignmentX = Component.LEFT_ALIGNMENT
            // TODO: Add mouse listener to open helpUrl in browser via BrowserUtil.browse()
        }
        card.add(helpLabel)

        // Affected elements (collapsible detail area)
        if (issue.affectedElements.isNotEmpty()) {
            card.add(Box.createVerticalStrut(8))

            val affectedTitle = JBLabel("▸ Affected Elements (${issue.affectedElements.size})").apply {
                font = font.deriveFont(Font.BOLD, 12f)
                cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                alignmentX = Component.LEFT_ALIGNMENT
            }

            val affectedPanel = JBPanel<JBPanel<*>>().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                alignmentX = Component.LEFT_ALIGNMENT
                isVisible = false // collapsed by default
            }

            // Toggle collapse
            affectedTitle.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent?) {
                    affectedPanel.isVisible = !affectedPanel.isVisible
                    affectedTitle.text = if (affectedPanel.isVisible)
                        "▾ Affected Elements (${issue.affectedElements.size})"
                    else
                        "▸ Affected Elements (${issue.affectedElements.size})"
                    card.revalidate()
                    card.repaint()
                }
            })

            card.add(affectedTitle)

            for (element in issue.affectedElements) {
                val nodePanel = JBPanel<JBPanel<*>>().apply {
                    layout = BoxLayout(this, BoxLayout.Y_AXIS)
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 3, 0, 0, ACCENT_COLOR),
                        EmptyBorder(6, 10, 6, 4)
                    )
                    alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                }

                // HTML snippet
                val htmlSnippet = JTextArea(element.html).apply {
                    isEditable = false
                    lineWrap = true
                    wrapStyleWord = true
                    font = Font(Font.MONOSPACED, Font.PLAIN, 11)
                    background = UIManager.getColor("TextArea.background") ?: Color(0xF9, 0xF9, 0xF9)
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(Color(0xDD, 0xDD, 0xDD)),
                        EmptyBorder(6, 6, 6, 6)
                    )
                    alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                }
                nodePanel.add(JBLabel("<html><b>HTML:</b></html>").apply { alignmentX = Component.LEFT_ALIGNMENT })
                nodePanel.add(Box.createVerticalStrut(2))
                nodePanel.add(htmlSnippet)
                nodePanel.add(Box.createVerticalStrut(4))

                // Failure summary
                val failureLabel = JBLabel("<html><b>Failure Summary:</b> ${element.failureSummary}</html>").apply {
                    alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                }
                nodePanel.add(failureLabel)

                affectedPanel.add(Box.createVerticalStrut(6))
                affectedPanel.add(nodePanel)
            }

            card.add(affectedPanel)
        }

        return card
    }

    /**
     * Creates a simplified card for inapplicable rules (no affected elements).
     */
    private fun createSimpleRuleCard(number: Int, rule: SimpleRuleData): JComponent {
        val card = JBPanel<JBPanel<*>>().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACCENT_COLOR, 1),
                EmptyBorder(8, 12, 8, 12)
            )
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }

        val titleLabel = JBLabel("$number. ${rule.title}").apply {
            font = font.deriveFont(Font.BOLD, 12f)
            alignmentX = Component.LEFT_ALIGNMENT
        }
        card.add(titleLabel)
        card.add(Box.createVerticalStrut(2))

        val descLabel = JBLabel("<html>${rule.description}</html>").apply {
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }
        card.add(descLabel)

        return card
    }

    // ── Mock Data ────────────────────────────────────────────────────
    // TODO: Replace all mock data below with real data from AxeResult.
    //       The AxeRunner.analyze(url) returns an AxeResult which should be mapped
    //       to these data classes for display.

    data class AffectedElement(val html: String, val failureSummary: String)
    data class IssueData(
        val title: String,
        val description: String,
        val impact: String,
        val helpUrl: String,
        val affectedElements: List<AffectedElement>
    )
    data class SimpleRuleData(val title: String, val description: String)

    private fun getMockViolations(): List<IssueData> = listOf(
        IssueData(
            title = "Document should not have more than one contentinfo landmark",
            description = "Ensure the document has at most one contentinfo landmark",
            impact = "moderate",
            helpUrl = "https://dequeuniversity.com/rules/axe/4.10/landmark-no-duplicate-contentinfo",
            affectedElements = listOf(
                AffectedElement(
                    html = "<footer class=\"footer-top footer\">",
                    failureSummary = "Fix any of the following:\n  Document has more than one contentinfo landmark"
                )
            )
        ),
        IssueData(
            title = "Landmarks should have a unique role or role/label/title combination",
            description = "Ensure landmarks are unique",
            impact = "moderate",
            helpUrl = "https://dequeuniversity.com/rules/axe/4.10/landmark-unique",
            affectedElements = listOf(
                AffectedElement(
                    html = "<aside class=\"container\" role=\"complementary\">",
                    failureSummary = "Fix any of the following:\n  The landmark must have a unique aria-label, aria-labelledby, or title"
                ),
                AffectedElement(
                    html = "<footer class=\"footer-top footer\">",
                    failureSummary = "Fix any of the following:\n  The landmark must have a unique aria-label, aria-labelledby, or title"
                )
            )
        ),
        IssueData(
            title = "Links must have discernible text",
            description = "Ensure links have discernible text",
            impact = "serious",
            helpUrl = "https://dequeuniversity.com/rules/axe/4.10/link-name",
            affectedElements = listOf(
                AffectedElement(
                    html = "<a href=\"https://www.tiktok.com/@kpiuaofficial\" alt=\"official tiktok\" target=\"_blank\"> </a>",
                    failureSummary = "Fix all of the following:\n  Element is in tab order and does not have accessible text\nFix any of the following:\n  Element does not have text that is visible to screen readers\n  aria-label attribute does not exist or is empty"
                )
            )
        ),
        IssueData(
            title = "All page content should be contained by landmarks",
            description = "Ensure all page content is contained by landmarks",
            impact = "moderate",
            helpUrl = "https://dequeuniversity.com/rules/axe/4.10/region",
            affectedElements = listOf(
                AffectedElement(
                    html = "<div class=\"st-total\">\n  <span class=\"st-label\">39.8k</span>\n</div>",
                    failureSummary = "Fix any of the following:\n  Some page content is not contained by landmarks"
                )
            )
        )
    )

    private fun getMockIncomplete(): List<IssueData> = listOf(
        IssueData(
            title = "Elements must meet minimum color contrast ratio thresholds",
            description = "Ensure the contrast between foreground and background colors meets WCAG 2 AA minimum contrast ratio thresholds",
            impact = "serious",
            helpUrl = "https://dequeuniversity.com/rules/axe/4.10/color-contrast",
            affectedElements = listOf(
                AffectedElement(
                    html = "<h2>Корисна інформація</h2>",
                    failureSummary = "Fix any of the following:\n  Element's background color could not be determined due to a background image"
                )
            )
        ),
        IssueData(
            title = "Frames should be tested with axe-core",
            description = "Ensure iframe and frame elements contain the axe-core script",
            impact = "critical",
            helpUrl = "https://dequeuniversity.com/rules/axe/4.10/frame-tested",
            affectedElements = listOf(
                AffectedElement(
                    html = "<iframe width=\"100%\" height=\"270\" src=\"https://www.youtube.com/embed/v6VEc80kt94\" title=\"HeatTech Hackathon\">",
                    failureSummary = "Fix all of the following:\n  The iframe still has to be tested with axe-core"
                )
            )
        )
    )

    private fun getMockInapplicable(): List<SimpleRuleData> = listOf(
        SimpleRuleData("accesskey attribute value should be unique", "Ensure every accesskey attribute value is unique"),
        SimpleRuleData("Active <area> elements must have alternative text", "Ensure <area> elements of image maps have alternative text"),
        SimpleRuleData("ARIA commands must have an accessible name", "Ensure every ARIA button, link and menuitem has an accessible name"),
        SimpleRuleData("ARIA dialog nodes should have an accessible name", "Ensure every ARIA dialog and alertdialog node has an accessible name"),
        SimpleRuleData("ARIA hidden element must not be focusable", "Ensure aria-hidden elements are not focusable nor contain focusable elements"),
        SimpleRuleData("Buttons must have discernible text", "Ensure buttons have discernible text"),
        SimpleRuleData("Form elements must have labels", "Ensure every form element has a label"),
        SimpleRuleData("<video> elements must have captions", "Ensure <video> elements have captions")
    )
}
