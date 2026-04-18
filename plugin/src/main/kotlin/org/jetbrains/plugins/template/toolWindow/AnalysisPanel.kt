package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextField
import org.jetbrains.plugins.template.axecore.AxeResult
import org.jetbrains.plugins.template.axecore.AxeRunner
import org.jetbrains.plugins.template.axecore.AxeViolation
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.net.URI
import java.net.URISyntaxException
import javax.swing.*
import javax.swing.border.EmptyBorder

/**
 * Analysis tab UI.
 *
 * Layout:
 *   ┌─ TOP BAR ──────────────────────────────────┐
 *   │ [URL field]              [Analyze] [Refresh]│
 *   └────────────────────────────────────────────┘
 *   ┌─ CONTENT AREA (scrollable) ────────────────┐
 *   │  • Empty state / Loading state / Error state │
 *   │  • On success: Engine info, violations,      │
 *   │    incomplete checks, inapplicable rules      │
 *   └────────────────────────────────────────────┘
 *
 * Runs AxeRunner.analyze() on a background thread (pooled) and
 * updates the UI on the EDT via SwingUtilities.invokeLater().
 */
// змінити клас на:
class AnalysisPanel(private val project: Project, private val suggestionsPanel: SuggestionsPanel? = null) {

    // ── Colors ───────────────────────────────────────────────────────
    companion object {
        private val ACCENT_COLOR   = Color(0xE2, 0x00, 0x74)
        private val CRITICAL_COLOR = Color(0xCC, 0x00, 0x00)
        private val SERIOUS_COLOR  = Color(0xE6, 0x5C, 0x00)
        private val MODERATE_COLOR = Color(0xCC, 0x99, 0x00)
        private val MINOR_COLOR    = Color(0x66, 0x99, 0x00)

        private val log = thisLogger()
    }

    // ── Mutable UI references ────────────────────────────────────────
    private lateinit var urlField: JBTextField
    private lateinit var analyzeButton: JButton
    private lateinit var refreshButton: JButton
    private lateinit var statusLabel: JBLabel
    private lateinit var scrollPane: JBScrollPane
    private lateinit var contentPanel: JPanel

    /** Holds the last successful AxeResult so Refresh can re-display it without re-running. */
    private var lastResult: AxeResult? = null

    // ── Build ────────────────────────────────────────────────────────

    fun getContent(): JComponent {
        val root = JBPanel<JBPanel<*>>(BorderLayout(0, 0))

        // ── Top toolbar ──────────────────────────────────────────────
        root.add(buildToolbar(), BorderLayout.NORTH)

        // ── Scrollable content area ──────────────────────────────────
        contentPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = EmptyBorder(12, 12, 12, 12)
        }
        showEmptyState()

        scrollPane = JBScrollPane(contentPanel).apply {
            horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            verticalScrollBarPolicy   = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
            border = null
        }
        root.add(scrollPane, BorderLayout.CENTER)

        return root
    }

    /** Builds the top URL + button toolbar. */
    private fun buildToolbar(): JComponent {
        val settings = AccessibilitySettingsService.getInstance(project)

        val toolbar = JBPanel<JBPanel<*>>(GridBagLayout()).apply {
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, ACCENT_COLOR),
                EmptyBorder(8, 10, 8, 10)
            )
        }
        val gbc = GridBagConstraints().apply { insets = Insets(0, 4, 0, 4) }

        // Label
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE
        toolbar.add(JBLabel("URL:").apply { font = font.deriveFont(Font.BOLD) }, gbc)

        // URL text field — pre-filled from settings.projectUrl
        urlField = JBTextField(settings.state.projectUrl).apply { columns = 28 }
        gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL
        toolbar.add(urlField, gbc)

        // "Analyze" button — runs a fresh axe-core analysis
        analyzeButton = JButton("Analyze").apply {
            toolTipText = "Run axe-core analysis on the given URL (requires Chrome)"
            addActionListener { runAnalysis() }
        }
        gbc.gridx = 2; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE
        toolbar.add(analyzeButton, gbc)

        // "Refresh" button — re-renders the last result without re-running
        refreshButton = JButton("↺ Refresh").apply {
            toolTipText = "Re-run analysis to pick up latest changes"
            isEnabled = false // enabled only after first successful analysis
            addActionListener { runAnalysis() }
        }
        gbc.gridx = 3
        toolbar.add(refreshButton, gbc)

        // Status label (below buttons on second row)
        statusLabel = JBLabel(" ").apply { foreground = Color.GRAY }
        val statusGbc = GridBagConstraints().apply {
            gridx = 0; gridy = 1; gridwidth = 4; anchor = GridBagConstraints.WEST
            insets = Insets(4, 4, 0, 4)
        }
        toolbar.add(statusLabel, statusGbc)

        return toolbar
    }

    // ── Analysis runner ───────────────────────────────────────────────

    /**
     * Validates the URL and kicks off AxeRunner.analyze() on a pooled thread.
     * All UI mutations happen on the EDT.
     */
    private fun runAnalysis() {
        val rawUrl = urlField.text.trim()

        // ── Validate URL before starting ──────────────────────────────
        val validUrl = validateUrl(rawUrl)
        if (validUrl == null) {
            showError("Invalid URL: \"$rawUrl\"\nPlease enter a full URL starting with http:// or https://")
            return
        }

        // Persist the URL to settings
        AccessibilitySettingsService.getInstance(project).state.projectUrl = validUrl

        setLoading(true)
        showLoadingState(validUrl)

        // ── Run on background thread ──────────────────────────────────
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                log.info("OptimusPlugin: Starting axe-core analysis for $validUrl")

                val result = AxeRunner.analyze(
                    url       = validUrl,
                    projectId = AccessibilitySettingsService.getInstance(project).state.selectedProjectId
                        .orEmpty().takeIf { it.isNotBlank() } ?: "default",
                    mongoUri  = AccessibilitySettingsService.getInstance(project).state.mongoUri
                        .orEmpty().takeIf { it.isNotBlank() }
                )

                lastResult = result
                suggestionsPanel?.updateResult(result)
                log.info("OptimusPlugin: Analysis complete — ${result.violationCount} violations")

                // Update UI on EDT
                SwingUtilities.invokeLater {
                    setLoading(false)
                    statusLabel.text = "Analysis complete  ·  ${result.violationCount} violations  ·  ${result.incompleteCount} incomplete"
                    statusLabel.foreground = if (result.violationCount == 0) Color(0x00, 0x80, 0x00) else SERIOUS_COLOR
                    refreshButton.isEnabled = true
                    renderResult(result)
                }

            } catch (e: Exception) {
                log.warn("OptimusPlugin: Analysis failed", e)
                val message = buildErrorMessage(e)
                SwingUtilities.invokeLater {
                    setLoading(false)
                    showError(message)
                }
            }
        }
    }

    /** Returns the canonical URL string if valid, or null if invalid. */
    private fun validateUrl(raw: String): String? {
        if (raw.isBlank()) return null
        return try {
            val uri = URI.create(raw)
            if (uri.scheme !in listOf("http", "https")) return null
            if (uri.host.isNullOrBlank()) return null
            uri.toString()
        } catch (e: URISyntaxException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** Produces a user-friendly error message from the exception. */
    private fun buildErrorMessage(e: Exception): String {
        val cause = e.cause?.message ?: e.message ?: "Unknown error"
        return when {
            "chromedriver" in cause.lowercase() || "chrome" in cause.lowercase() ->
                "Chrome / ChromeDriver error:\n$cause\n\nMake sure Google Chrome is installed."
            "connection" in cause.lowercase() || "refused" in cause.lowercase() ->
                "Cannot connect to the URL.\nMake sure the server is running."
            else -> "Analysis failed:\n$cause"
        }
    }

    private fun setLoading(loading: Boolean) {
        analyzeButton.isEnabled = !loading
        urlField.isEnabled = !loading
        if (loading) {
            statusLabel.text = "Running axe-core analysis…"
            statusLabel.foreground = Color.GRAY
        }
    }

    // ── State views ───────────────────────────────────────────────────

    /** Shows a friendly empty/initial state. */
    private fun showEmptyState() {
        contentPanel.removeAll()
        val label = JBLabel(
            "<html><center><b style='font-size:14px'>Optimus Plugin — Accessibility Analysis</b><br/><br/>" +
                    "Enter your project URL above and click <b>Analyze</b><br/>" +
                    "to run an axe-core accessibility scan.<br/><br/>" +
                    "<span style='color:gray'>Requires Google Chrome installed on this machine.</span></center></html>",
            SwingConstants.CENTER
        ).apply {
            alignmentX = Component.CENTER_ALIGNMENT
            foreground = Color.GRAY
        }
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.add(label)
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.revalidate()
        contentPanel.repaint()
    }

    /** Shows a spinner-like loading state. */
    private fun showLoadingState(url: String) {
        contentPanel.removeAll()
        val label = JBLabel(
            "<html><center><b>Scanning…</b><br/><br/>$url<br/><br/>" +
                    "<span style='color:gray'>This may take 10–30 seconds while Chrome loads the page.</span></center></html>",
            SwingConstants.CENTER
        ).apply {
            alignmentX = Component.CENTER_ALIGNMENT
            foreground = Color.GRAY
        }
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.add(label)
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.revalidate()
        contentPanel.repaint()
    }

    /** Shows an error state with the given message. */
    private fun showError(message: String) {
        contentPanel.removeAll()
        val label = JBLabel(
            "<html><center><b style='color:#CC0000'>⚠ Error</b><br/><br/>" +
                    message.replace("\n", "<br/>") + "</center></html>",
            SwingConstants.CENTER
        ).apply {
            alignmentX = Component.CENTER_ALIGNMENT
        }
        statusLabel.text = "Analysis failed"
        statusLabel.foreground = CRITICAL_COLOR
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.add(label)
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.revalidate()
        contentPanel.repaint()
    }

    // ── Report renderer ───────────────────────────────────────────────

    /**
     * Renders a real AxeResult into the content panel.
     * Mirrors the structure of the HTML report:
     *   • Test Engine / Metadata header
     *   • Violations (collapsible cards with affected elements)
     *   • Incomplete Checks (same)
     *   • Inapplicable Rules (simplified cards)
     */
    private fun renderResult(result: AxeResult) {
        contentPanel.removeAll()

        // ── Header ────────────────────────────────────────────────────
        contentPanel.add(createSectionTitle("Accessibility Report"))
        contentPanel.add(Box.createVerticalStrut(8))
        contentPanel.add(createInfoRow("URL", result.url))
        contentPanel.add(createInfoRow("Timestamp", result.timestamp))
        contentPanel.add(createInfoRow("Engine", "axe-core"))
        contentPanel.add(Box.createVerticalStrut(16))

        // ── Violations ────────────────────────────────────────────────
        contentPanel.add(createSectionTitle("Violations — ${result.violationCount}"))
        contentPanel.add(Box.createVerticalStrut(4))
        if (result.violations.isEmpty()) {
            contentPanel.add(createNoIssuesLabel("No violations found ✓"))
        } else {
            // Parse violations from rawJson (includes full node data)
            val violationsArray = result.rawJson.optJSONArray("violations")
            for (i in 0 until (violationsArray?.length() ?: 0)) {
                val v = violationsArray!!.getJSONObject(i)
                contentPanel.add(createViolationCard(i + 1, v))
                contentPanel.add(Box.createVerticalStrut(6))
            }
        }
        contentPanel.add(Box.createVerticalStrut(12))

        // ── Incomplete Checks ─────────────────────────────────────────
        contentPanel.add(createSectionTitle("Incomplete Checks — ${result.incompleteCount}"))
        contentPanel.add(Box.createVerticalStrut(4))
        val incompleteArray = result.rawJson.optJSONArray("incomplete")
        if (incompleteArray == null || incompleteArray.length() == 0) {
            contentPanel.add(createNoIssuesLabel("No incomplete checks"))
        } else {
            for (i in 0 until incompleteArray.length()) {
                val item = incompleteArray.getJSONObject(i)
                contentPanel.add(createViolationCard(i + 1, item))
                contentPanel.add(Box.createVerticalStrut(6))
            }
        }
        contentPanel.add(Box.createVerticalStrut(12))

        // ── Inapplicable Rules ────────────────────────────────────────
        val inapplicableArray = result.rawJson.optJSONArray("inapplicable")
        val inapplicableCount = inapplicableArray?.length() ?: 0
        contentPanel.add(createSectionTitle("Inapplicable Rules — $inapplicableCount"))
        contentPanel.add(Box.createVerticalStrut(4))
        if (inapplicableArray == null || inapplicableCount == 0) {
            contentPanel.add(createNoIssuesLabel("No inapplicable rules"))
        } else {
            for (i in 0 until inapplicableCount) {
                val item = inapplicableArray.getJSONObject(i)
                contentPanel.add(createSimpleRuleCard(
                    number      = i + 1,
                    title       = item.optString("help", item.optString("id", "Unknown rule")),
                    description = item.optString("description", "")
                ))
                contentPanel.add(Box.createVerticalStrut(4))
            }
        }

        contentPanel.add(Box.createVerticalGlue())
        contentPanel.revalidate()
        contentPanel.repaint()

        // Scroll back to top
        SwingUtilities.invokeLater {
            scrollPane.verticalScrollBar.value = 0
        }
    }

    // ── Card builders ─────────────────────────────────────────────────

    private fun createSectionTitle(text: String): JComponent =
        JBLabel(text).apply {
            font = font.deriveFont(Font.BOLD, 15f)
            foreground = ACCENT_COLOR
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, preferredSize.height)
        }

    private fun createInfoRow(label: String, value: String): JComponent {
        val row = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 26)
        }
        row.add(JBLabel("$label:").apply { font = font.deriveFont(Font.BOLD) })
        row.add(JBLabel(value))
        return row
    }

    private fun createNoIssuesLabel(text: String): JComponent =
        JBLabel(text).apply {
            foreground = Color(0x00, 0x80, 0x00)
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, preferredSize.height)
        }

    /**
     * Creates a collapsible card for a violation or incomplete check.
     * Parses a raw JSONObject from the axe-core response directly so we get
     * full node detail (affected HTML + failure summary per node).
     */
    private fun createViolationCard(number: Int, v: org.json.JSONObject): JComponent {
        val title       = v.optString("help", v.optString("id", "Unknown"))
        val description = v.optString("description", "")
        val impact      = v.optString("impact", "")
        val helpUrl     = v.optString("helpUrl", "")
        val nodesArray  = v.optJSONArray("nodes")

        val card = JBPanel<JBPanel<*>>().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACCENT_COLOR, 1),
                EmptyBorder(10, 12, 10, 12)
            )
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }

        // Title
        card.add(JBLabel("$number. $title").apply {
            font = font.deriveFont(Font.BOLD, 13f)
            alignmentX = Component.LEFT_ALIGNMENT
        })
        card.add(Box.createVerticalStrut(4))

        // Description
        card.add(JBLabel("<html><b>Description:</b> $description</html>").apply {
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        })
        card.add(Box.createVerticalStrut(4))

        // Impact badge
        if (impact.isNotBlank()) {
            val impactColor = when (impact.lowercase()) {
                "critical" -> CRITICAL_COLOR
                "serious"  -> SERIOUS_COLOR
                "moderate" -> MODERATE_COLOR
                "minor"    -> MINOR_COLOR
                else       -> Color.GRAY
            }
            card.add(JBLabel(" ${impact.uppercase()} ").apply {
                foreground = Color.WHITE
                isOpaque = true
                background = impactColor
                font = font.deriveFont(Font.BOLD, 11f)
                border = EmptyBorder(2, 6, 2, 6)
                alignmentX = Component.LEFT_ALIGNMENT
            })
            card.add(Box.createVerticalStrut(4))
        }

        // "Learn more" link
        if (helpUrl.isNotBlank()) {
            val helpLabel = JBLabel("<html><a href='$helpUrl'>Learn more</a></html>").apply {
                cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                alignmentX = Component.LEFT_ALIGNMENT
            }
            // Open the helpUrl in the system browser
            helpLabel.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent?) {
                    com.intellij.ide.BrowserUtil.browse(helpUrl)
                }
            })
            card.add(helpLabel)
        }

        // Affected nodes — collapsible
        if (nodesArray != null && nodesArray.length() > 0) {
            card.add(Box.createVerticalStrut(8))

            val affectedTitle = JBLabel("▸ Affected Elements (${nodesArray.length()})").apply {
                font = font.deriveFont(Font.BOLD, 12f)
                cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                alignmentX = Component.LEFT_ALIGNMENT
            }

            val affectedPanel = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                alignmentX = Component.LEFT_ALIGNMENT
                isVisible = false
                isOpaque = false
            }

            affectedTitle.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent?) {
                    affectedPanel.isVisible = !affectedPanel.isVisible
                    affectedTitle.text = if (affectedPanel.isVisible)
                        "▾ Affected Elements (${nodesArray.length()})"
                    else
                        "▸ Affected Elements (${nodesArray.length()})"
                    card.revalidate()
                    card.repaint()
                    // Scroll so newly revealed content is visible
                    SwingUtilities.invokeLater { card.scrollRectToVisible(card.bounds) }
                }
            })

            card.add(affectedTitle)

            for (j in 0 until nodesArray.length()) {
                val node           = nodesArray.getJSONObject(j)
                val html           = node.optString("html", "")
                val failureSummary = node.optString("failureSummary", "")

                val nodePanel = JPanel().apply {
                    layout = BoxLayout(this, BoxLayout.Y_AXIS)
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 3, 0, 0, ACCENT_COLOR),
                        EmptyBorder(6, 10, 6, 4)
                    )
                    alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                    isOpaque = false
                }

                if (html.isNotBlank()) {
                    nodePanel.add(JBLabel("<html><b>HTML:</b></html>").apply { alignmentX = Component.LEFT_ALIGNMENT })
                    nodePanel.add(Box.createVerticalStrut(2))
                    nodePanel.add(JTextArea(html).apply {
                        isEditable = false
                        lineWrap = true
                        wrapStyleWord = true
                        font = Font(Font.MONOSPACED, Font.PLAIN, 11)
                        background = UIManager.getColor("TextArea.background") ?: Color(0xF5, 0xF5, 0xF5)
                        border = BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(Color(0xDD, 0xDD, 0xDD)),
                            EmptyBorder(4, 6, 4, 6)
                        )
                        alignmentX = Component.LEFT_ALIGNMENT
                        maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                    })
                    nodePanel.add(Box.createVerticalStrut(4))
                }

                if (failureSummary.isNotBlank()) {
                    nodePanel.add(JBLabel(
                        "<html><b>Failure:</b> ${failureSummary.replace("\n", "<br/>")}</html>"
                    ).apply {
                        alignmentX = Component.LEFT_ALIGNMENT
                        maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                    })
                }

                affectedPanel.add(Box.createVerticalStrut(6))
                affectedPanel.add(nodePanel)
            }

            card.add(affectedPanel)
        }

        return card
    }

    /** Simplified card for inapplicable rules — just title + description. */
    private fun createSimpleRuleCard(number: Int, title: String, description: String): JComponent =
        JBPanel<JBPanel<*>>().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Color(0xCC, 0xCC, 0xCC), 1),
                EmptyBorder(6, 12, 6, 12)
            )
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)

            add(JBLabel("$number. $title").apply {
                font = font.deriveFont(Font.BOLD, 12f)
                alignmentX = Component.LEFT_ALIGNMENT
            })
            if (description.isNotBlank()) {
                add(Box.createVerticalStrut(2))
                add(JBLabel(escapeHtml(description)).apply {
                    alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                })
            }
        }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}