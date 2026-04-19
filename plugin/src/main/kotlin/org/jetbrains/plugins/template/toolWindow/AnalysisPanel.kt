package org.jetbrains.plugins.template.toolWindow

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import org.jetbrains.plugins.template.axecore.AxeResult
import org.jetbrains.plugins.template.axecore.AxeRunner
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.net.URI
import java.net.URISyntaxException
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.border.MatteBorder

/**
 * Analysis tab UI.
 *
 * Layout:
 *   ┌─ TOOLBAR ──────────────────────────────────┐
 *   │  [Analyze]  [↺ Refresh]   status text       │
 *   │  URL and MongoDB URI are taken from Settings│
 *   └────────────────────────────────────────────┘
 *   ┌─ CONTENT (scrollable) ─────────────────────┐
 *   │  empty / loading / error / report           │
 *   └────────────────────────────────────────────┘
 *
 * URL and MongoDB URI come entirely from Settings — no input fields here.
 * Runs AxeRunner.analyze() on a pooled background thread;
 * all UI mutations are dispatched to the EDT via SwingUtilities.invokeLater().
 */
class AnalysisPanel(private val project: Project, private val suggestionsPanel: SuggestionsPanel? = null) {

    // ── Colors (respect IDE theme via JBColor) ───────────────────────
    companion object {
        private val ACCENT   = Color(0xE2, 0x00, 0x74)
        private val CRITICAL = Color(0xC0, 0x00, 0x00)
        private val SERIOUS  = Color(0xD4, 0x50, 0x00)
        private val MODERATE = Color(0xB8, 0x86, 0x00)
        private val MINOR    = Color(0x4A, 0x7C, 0x00)
        private val SUCCESS  = Color(0x00, 0x7A, 0x33)

        private val CARD_BORDER_COLOR   = JBColor(Color(0xDD, 0xDD, 0xDD), Color(0x4A, 0x4A, 0x4A))
        private val SNIPPET_BG          = JBColor(Color(0xF8, 0xF8, 0xF8), Color(0x2B, 0x2B, 0x2B))
        private val SEPARATOR_COLOR     = JBColor(Color(0xE0, 0xE0, 0xE0), Color(0x3D, 0x3D, 0x3D))

        private val log = thisLogger()
    }

    // ── Mutable UI handles ───────────────────────────────────────────
    private lateinit var analyzeButton:  JButton
    private lateinit var refreshButton:  JButton
    private lateinit var statusLabel:    JBLabel
    private lateinit var urlLabel:       JBLabel
    private lateinit var scrollPane:     JBScrollPane
    private lateinit var contentPanel:   JPanel

    private var lastResult: AxeResult? = null

    // ── Build ────────────────────────────────────────────────────────

    fun getContent(): JComponent {
        val root = JBPanel<JBPanel<*>>(BorderLayout(0, 0))
        root.add(buildToolbar(), BorderLayout.NORTH)

        contentPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = EmptyBorder(14, 14, 14, 14)
            isOpaque = false
        }
        showEmptyState()

        scrollPane = JBScrollPane(contentPanel).apply {
            horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            verticalScrollBarPolicy   = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
            border = null
            viewport.isOpaque = false
        }
        root.add(scrollPane, BorderLayout.CENTER)
        return root
    }

    // ── Toolbar ──────────────────────────────────────────────────────

    private fun buildToolbar(): JComponent {
        val toolbar = JBPanel<JBPanel<*>>(BorderLayout(0, 0)).apply {
            border = BorderFactory.createCompoundBorder(
                MatteBorder(0, 0, 1, 0, SEPARATOR_COLOR),
                EmptyBorder(8, 12, 8, 12)
            )
        }

        // Left side: action buttons
        val buttonPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 6, 0)).apply {
            isOpaque = false
        }

        analyzeButton = JButton("Analyze").apply {
            toolTipText = "Run axe-core accessibility scan (URL & MongoDB URI from Settings)"
            addActionListener { runAnalysis() }
        }

        refreshButton = JButton("↺ Refresh").apply {
            toolTipText = "Re-run the analysis to pick up latest changes"
            isEnabled = false
            addActionListener { runAnalysis() }
        }

        buttonPanel.add(analyzeButton)
        buttonPanel.add(refreshButton)
        toolbar.add(buttonPanel, BorderLayout.WEST)

        // Right side: current URL display (read-only, from settings)
        val settings = AccessibilitySettingsService.getInstance(project)
        urlLabel = JBLabel(formatUrlLabel(settings.state.projectUrl)).apply {
            foreground = JBColor(Color(0x80, 0x80, 0x80), Color(0x99, 0x99, 0x99))
            font = font.deriveFont(Font.ITALIC, 11f)
        }
        toolbar.add(urlLabel, BorderLayout.EAST)

        // Bottom row: status
        statusLabel = JBLabel(" ").apply {
            foreground = JBColor(Color(0x80, 0x80, 0x80), Color(0x99, 0x99, 0x99))
            font = font.deriveFont(11f)
            border = EmptyBorder(4, 0, 0, 0)
        }
        toolbar.add(statusLabel, BorderLayout.SOUTH)

        return toolbar
    }

    private fun formatUrlLabel(url: String?): String {
        val u = url.orEmpty().ifBlank { "Not set" }
        return "Scanning: $u"
    }

    // ── Analysis runner ───────────────────────────────────────────────

    private fun runAnalysis() {
        val settings = AccessibilitySettingsService.getInstance(project)
        val rawUrl   = settings.state.projectUrl.orEmpty().trim()

        // Validate URL
        val validUrl = validateUrl(rawUrl)
        if (validUrl == null) {
            showError(
                title   = "Invalid or missing URL",
                detail  = "\"$rawUrl\"\n\nPlease set a valid Project URL in the Settings tab\n(must start with http:// or https://)."
            )
            return
        }

        // Refresh the displayed URL
        urlLabel.text = formatUrlLabel(validUrl)
        setLoading(true)
        showLoadingState(validUrl)

        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                log.info("OptimusPlugin: Starting axe-core analysis → $validUrl")

                val result = AxeRunner.analyze(
                    url       = validUrl,
                    projectId = settings.state.selectedProjectId.orEmpty()
                                    .takeIf { it.isNotBlank() } ?: "default",
                    mongoUri  = settings.state.mongoUri.orEmpty()
                                    .takeIf { it.isNotBlank() }
                )

                lastResult = result
                suggestionsPanel?.updateResult(result)
                log.info("OptimusPlugin: Done — violations=${result.violationCount}")

                SwingUtilities.invokeLater {
                    setLoading(false)
                    refreshButton.isEnabled = true
                    val statusText = buildString {
                        append("${result.violationCount} violation(s)  ·  ")
                        append("${result.incompleteCount} incomplete  ·  ")
                        append("${result.inapplicableCount} inapplicable")
                    }
                    statusLabel.text      = statusText
                    statusLabel.foreground = if (result.violationCount == 0) SUCCESS else SERIOUS
                    renderResult(result)
                }

            } catch (e: Exception) {
                log.warn("OptimusPlugin: Analysis failed", e)
                val (title, detail) = parseException(e)
                SwingUtilities.invokeLater {
                    setLoading(false)
                    showError(title, detail)
                }
            }
        }
    }

    /** Returns the canonical URL string if valid, null otherwise. */
    private fun validateUrl(raw: String): String? {
        if (raw.isBlank()) return null
        return try {
            val uri = URI.create(raw)
            if (uri.scheme !in listOf("http", "https")) null
            else if (uri.host.isNullOrBlank()) null
            else uri.toString()
        } catch (_: URISyntaxException) { null }
          catch (_: IllegalArgumentException) { null }
    }

    /**
     * Parses an exception into a short title + detail string.
     *
     * The Chrome/Selenium stack dump contains a huge block of text — we extract
     * only the first meaningful line so the error panel stays readable.
     */
    private fun parseException(e: Exception): Pair<String, String> {
        val rawMessage = e.message ?: e.cause?.message ?: "Unknown error"

        // Extract just the first content line (skip blank lines)
        val firstLine = rawMessage.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() } ?: rawMessage.take(120)

        return when {
            "ERR_CONNECTION_REFUSED" in rawMessage ->
                "Cannot connect to the server" to
                "The URL is unreachable:\n${firstLine}\n\nMake sure your frontend is running\nand the URL in Settings is correct."

            "ERR_NAME_NOT_RESOLVED" in rawMessage || "ERR_NAME_NOT_FOUND" in rawMessage ->
                "Host not found" to
                "Cannot resolve hostname:\n${firstLine}\n\nCheck the URL in Settings."

            "chrome" in rawMessage.lowercase() && "chromedriver" !in rawMessage.lowercase() ->
                "Chrome error" to
                "${firstLine}\n\nMake sure Google Chrome is installed."

            "No such file" in rawMessage || "chromedriver" in rawMessage.lowercase() ->
                "ChromeDriver not found" to
                "${firstLine}\n\nChromDriver failed to start. Ensure Chrome is installed."

            "net::ERR_" in rawMessage -> {
                // pull out the ERR_… token
                val errCode = Regex("ERR_[A-Z_]+").find(rawMessage)?.value ?: "Network error"
                "$errCode" to "${firstLine}\n\nCheck your network and the target URL."
            }

            "timeout" in rawMessage.lowercase() ->
                "Timeout" to "The page took too long to load.\n\nTry again or check the URL."

            else ->
                "Analysis failed" to firstLine
        }
    }

    private fun setLoading(isLoading: Boolean) {
        analyzeButton.isEnabled = !isLoading
        if (isLoading) {
            statusLabel.text       = "Running scan…"
            statusLabel.foreground = JBColor(Color(0x80, 0x80, 0x80), Color(0x99, 0x99, 0x99))
        }
    }

    // ── State panels ─────────────────────────────────────────────────

    private fun showEmptyState() {
        contentPanel.removeAll()
        val panel = centredMessagePanel()
        panel.add(makeIcon("⬤  ⬤  ⬤", 24f, JBColor(Color(0xCC, 0xCC, 0xCC), Color(0x55, 0x55, 0x55))))
        panel.add(vStrut(12))
        panel.add(makeLabel("<html><b style='font-size:13px'>Optimus Plugin</b></html>"))
        panel.add(vStrut(6))
        panel.add(makeLabel("<html><center>Click <b>Analyze</b> to run an axe-core<br>accessibility scan on your project URL.</center></html>", Color.GRAY))
        panel.add(vStrut(4))
        panel.add(makeLabel("<html><center><small>URL and MongoDB URI are configured in the <b>Settings</b> tab.</small></center></html>", Color.GRAY))
        wrapCentred(panel)
    }

    private fun showLoadingState(url: String) {
        contentPanel.removeAll()
        val panel = centredMessagePanel()
        val spinner = JProgressBar().apply { isIndeterminate = true; preferredSize = Dimension(180, 6) }
        panel.add(spinner)
        panel.add(vStrut(14))
        panel.add(makeLabel("<html><b>Scanning…</b></html>", null, 13f))
        panel.add(vStrut(6))
        panel.add(makeLabel("<html><center>${escapeHtml(url)}</center></html>", Color.GRAY))
        panel.add(vStrut(4))
        panel.add(makeLabel("<html><center><small>This may take 15–30 s while Chrome loads the page.</small></center></html>", Color.GRAY))
        wrapCentred(panel)
    }

    /**
     * Shows a clean error panel.
     *
     * [title] is shown prominently in red.
     * [detail] is shown in smaller muted text below — only the essential information,
     * NOT the full Selenium stack-dump.
     */
    private fun showError(title: String, detail: String) {
        contentPanel.removeAll()

        val panel = centredMessagePanel()
        panel.add(makeLabel("⚠", CRITICAL, 28f))
        panel.add(vStrut(10))
        panel.add(makeLabel("<html><b>$title</b></html>", CRITICAL, 13f))
        panel.add(vStrut(8))

        // Detail text — one paragraph per line
        val detailHtml = detail.replace("\n", "<br/>")
        panel.add(makeLabel("<html><center>$detailHtml</center></html>", Color.GRAY))

        panel.add(vStrut(12))
        val retryBtn = JButton("Retry").apply { addActionListener { runAnalysis() } }
        panel.add(retryBtn)

        statusLabel.text       = "Analysis failed — $title"
        statusLabel.foreground = CRITICAL

        wrapCentred(panel)
    }

    // ── Report renderer ─────────────────────────────────────────────

    private fun renderResult(result: AxeResult) {
        contentPanel.removeAll()

        // ── Summary header strip ──────────────────────────────────────
        val headerPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 12, 6)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 44)
        }
        headerPanel.add(summaryChip("Violations",  result.violationCount,  if (result.violationCount  > 0) CRITICAL else SUCCESS))
        headerPanel.add(summaryChip("Incomplete",  result.incompleteCount, if (result.incompleteCount > 0) MODERATE else SUCCESS))
        headerPanel.add(summaryChip("Inapplicable",result.inapplicableCount, Color.GRAY))
        contentPanel.add(headerPanel)

        // Meta row
        val metaPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 12, 2)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 22)
        }
        metaPanel.add(metaChip("URL", result.url))
        metaPanel.add(metaChip("Scanned", result.timestamp.take(19).replace("T", " ")))
        metaPanel.add(metaChip("Engine", "axe-core"))
        contentPanel.add(metaPanel)
        contentPanel.add(vStrut(10))
        contentPanel.add(separator())
        contentPanel.add(vStrut(10))

        // ── Violations ────────────────────────────────────────────────
        renderSection(
            headline   = "Violations",
            count      = result.violationCount,
            accentColor = CRITICAL,
            jsonArray  = result.rawJson.optJSONArray("violations"),
            isSimple   = false
        )
        contentPanel.add(vStrut(10))
        contentPanel.add(separator())
        contentPanel.add(vStrut(10))

        // ── Incomplete Checks ─────────────────────────────────────────
        renderSection(
            headline   = "Incomplete Checks",
            count      = result.incompleteCount,
            accentColor = MODERATE,
            jsonArray  = result.rawJson.optJSONArray("incomplete"),
            isSimple   = false
        )
        contentPanel.add(vStrut(10))
        contentPanel.add(separator())
        contentPanel.add(vStrut(10))

        // ── Inapplicable Rules ────────────────────────────────────────
        renderSection(
            headline   = "Inapplicable Rules",
            count      = result.inapplicableCount,
            accentColor = Color.GRAY,
            jsonArray  = result.rawJson.optJSONArray("inapplicable"),
            isSimple   = true
        )

        contentPanel.add(Box.createVerticalGlue())
        contentPanel.revalidate()
        contentPanel.repaint()
        SwingUtilities.invokeLater { scrollPane.verticalScrollBar.value = 0 }
    }

    private fun renderSection(
        headline:    String,
        count:        Int,
        accentColor: Color,
        jsonArray:   org.json.JSONArray?,
        isSimple:    Boolean
    ) {
        // Section heading
        val headingPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 6, 0)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 28)
        }
        val countLabel = JBLabel(" $count ").apply {
            foreground = Color.WHITE
            background = accentColor
            isOpaque   = true
            font       = font.deriveFont(Font.BOLD, 11f)
            border     = EmptyBorder(2, 6, 2, 6)
        }
        val headingLabel = JBLabel(headline).apply {
            font = font.deriveFont(Font.BOLD, 14f)
        }
        headingPanel.add(headingLabel)
        headingPanel.add(countLabel)
        contentPanel.add(headingPanel)
        contentPanel.add(vStrut(6))

        if (jsonArray == null || jsonArray.length() == 0) {
            val label = JBLabel(if (isSimple) "None" else "None found ✓").apply {
                foreground = SUCCESS
                alignmentX = Component.LEFT_ALIGNMENT
                maximumSize = Dimension(Int.MAX_VALUE, preferredSize.height)
            }
            contentPanel.add(label)
            return
        }

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val card = if (isSimple) createSimpleCard(i + 1, obj) else createViolationCard(i + 1, obj, accentColor)
            contentPanel.add(card)
            contentPanel.add(vStrut(6))
        }
    }

    // ── Card builders ─────────────────────────────────────────────────

    private fun createViolationCard(number: Int, v: org.json.JSONObject, accentColor: Color): JComponent {
        val title       = v.optString("help", v.optString("id", "Unknown"))
        val description = v.optString("description", "")
        val impact      = v.optString("impact", "")
        val helpUrl     = v.optString("helpUrl", "")
        val nodesArray  = v.optJSONArray("nodes")

        val card = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER_COLOR, 1),
                EmptyBorder(10, 14, 10, 14)
            )
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }

        // Title row: number + impact badge
        val titleRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 28)
        }
        titleRow.add(JBLabel("$number. $title").apply {
            font = font.deriveFont(Font.BOLD, 12f)
        })
        if (impact.isNotBlank()) {
            val badgeColor = impactColor(impact)
            titleRow.add(JBLabel(" ${impact.uppercase()} ").apply {
                foreground = Color.WHITE
                background = badgeColor
                isOpaque   = true
                font       = font.deriveFont(Font.BOLD, 10f)
                border     = EmptyBorder(2, 5, 2, 5)
            })
        }
        card.add(titleRow)

        // Description
        if (description.isNotBlank()) {
            card.add(vStrut(4))
            card.add(JBLabel("<html>${escapeHtml(description)}</html>").apply {
                foreground = JBColor(Color(0x55, 0x55, 0x55), Color(0xAA, 0xAA, 0xAA))
                alignmentX = Component.LEFT_ALIGNMENT
                maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
            })
        }

        // Learn more link
        if (helpUrl.isNotBlank()) {
            card.add(vStrut(4))
            val link = JBLabel("<html><a href='#'>Learn more ↗</a></html>").apply {
                cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                alignmentX = Component.LEFT_ALIGNMENT
            }
            link.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent?) { com.intellij.ide.BrowserUtil.browse(helpUrl) }
            })
            card.add(link)
        }

        // Collapsible affected elements
        if (nodesArray != null && nodesArray.length() > 0) {
            card.add(vStrut(8))
            card.add(createAffectedSection(nodesArray, accentColor, card))
        }

        return card
    }

    private fun createAffectedSection(
        nodesArray: org.json.JSONArray,
        accentColor: Color,
        card: JPanel
    ): JComponent {
        val count = nodesArray.length()

        val toggleLabel = JBLabel("▸  Affected elements ($count)").apply {
            font = font.deriveFont(Font.BOLD, 11f)
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            foreground = JBColor(Color(0x44, 0x44, 0x44), Color(0xBB, 0xBB, 0xBB))
            alignmentX = Component.LEFT_ALIGNMENT
        }

        val affectedPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            alignmentX = Component.LEFT_ALIGNMENT
            isVisible  = false
            isOpaque   = false
        }

        toggleLabel.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent?) {
                affectedPanel.isVisible = !affectedPanel.isVisible
                toggleLabel.text = if (affectedPanel.isVisible) "▾  Affected elements ($count)" else "▸  Affected elements ($count)"
                card.revalidate(); card.repaint()
            }
        })

        for (j in 0 until count) {
            val node           = nodesArray.getJSONObject(j)
            val html           = node.optString("html", "")
            val failureSummary = node.optString("failureSummary", "")

            val nodePanel = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                border = BorderFactory.createCompoundBorder(
                    MatteBorder(0, 3, 0, 0, accentColor),
                    EmptyBorder(6, 10, 6, 6)
                )
                alignmentX = Component.LEFT_ALIGNMENT
                maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                isOpaque = false
            }

            if (html.isNotBlank()) {
                nodePanel.add(JBLabel("<html><b>HTML:</b></html>").apply { alignmentX = Component.LEFT_ALIGNMENT })
                nodePanel.add(vStrut(3))
                nodePanel.add(JTextArea(html).apply {
                    isEditable    = false
                    lineWrap      = true
                    wrapStyleWord = true
                    font          = Font(Font.MONOSPACED, Font.PLAIN, 11)
                    background    = SNIPPET_BG
                    foreground    = JBColor(Color(0x22, 0x22, 0x22), Color(0xCC, 0xCC, 0xCC))
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(CARD_BORDER_COLOR),
                        EmptyBorder(4, 6, 4, 6)
                    )
                    alignmentX   = Component.LEFT_ALIGNMENT
                    maximumSize  = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                })
                nodePanel.add(vStrut(4))
            }

            if (failureSummary.isNotBlank()) {
                // Show only the first line of the failure summary to keep it readable
                val shortSummary = failureSummary.lines().firstOrNull { it.trim().isNotBlank() }?.trim() ?: failureSummary
                nodePanel.add(JBLabel("<html><b>Failure:</b> ${escapeHtml(shortSummary)}</html>").apply {
                    foreground  = JBColor(Color(0x55, 0x55, 0x55), Color(0xAA, 0xAA, 0xAA))
                    alignmentX  = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                })
            }

            affectedPanel.add(vStrut(6))
            affectedPanel.add(nodePanel)
        }

        val wrapper = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
        }
        wrapper.add(toggleLabel)
        wrapper.add(affectedPanel)
        return wrapper
    }

    /** Simplified card for inapplicable rules. */
    private fun createSimpleCard(number: Int, obj: org.json.JSONObject): JComponent {
        val title = obj.optString("help", obj.optString("id", "Unknown rule"))
        val desc  = obj.optString("description", "")

        return JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER_COLOR, 1),
                EmptyBorder(6, 14, 6, 14)
            )
            isOpaque   = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)

            add(JBLabel("$number.  $title").apply {
                font = font.deriveFont(Font.BOLD, 11f)
                alignmentX = Component.LEFT_ALIGNMENT
            })
            if (desc.isNotBlank()) {
                add(vStrut(2))
                add(JBLabel("<html>${escapeHtml(desc)}</html>").apply {
                    foreground  = JBColor(Color(0x77, 0x77, 0x77), Color(0x99, 0x99, 0x99))
                    alignmentX  = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                })
            }
        }
    }

    // ── Layout helpers ────────────────────────────────────────────────

    private fun centredMessagePanel(): JPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        alignmentX = Component.CENTER_ALIGNMENT
    }

    private fun wrapCentred(inner: JPanel) {
        val outer = JPanel(GridBagLayout()).apply { isOpaque = false }
        outer.add(inner)
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.add(outer)
        contentPanel.add(Box.createVerticalGlue())
        contentPanel.revalidate()
        contentPanel.repaint()
    }

    private fun makeLabel(html: String, color: Color? = null, size: Float = 12f): JBLabel =
        JBLabel(html, SwingConstants.CENTER).apply {
            if (color != null) foreground = color
            if (size != 12f) font = font.deriveFont(size)
            alignmentX = Component.CENTER_ALIGNMENT
        }

    private fun makeIcon(text: String, size: Float, color: Color): JBLabel =
        JBLabel(text, SwingConstants.CENTER).apply {
            font = font.deriveFont(size)
            foreground = color
            alignmentX = Component.CENTER_ALIGNMENT
        }

    private fun summaryChip(label: String, count: Int, color: Color): JComponent =
        JBLabel(" $count $label ").apply {
            foreground = Color.WHITE
            background = color
            isOpaque   = true
            font       = font.deriveFont(Font.BOLD, 12f)
            border     = EmptyBorder(4, 10, 4, 10)
        }

    private fun metaChip(key: String, value: String): JComponent =
        JBLabel("$key: $value").apply {
            foreground = JBColor(Color(0x77, 0x77, 0x77), Color(0x99, 0x99, 0x99))
            font = font.deriveFont(11f)
        }

    private fun separator(): JComponent = JSeparator().apply {
        alignmentX = Component.LEFT_ALIGNMENT
        maximumSize = Dimension(Int.MAX_VALUE, 1)
    }

    private fun vStrut(h: Int): Component = Box.createVerticalStrut(h)

    private fun impactColor(impact: String): Color = when (impact.lowercase()) {
        "critical" -> CRITICAL
        "serious"  -> SERIOUS
        "moderate" -> MODERATE
        "minor"    -> MINOR
        else       -> Color.GRAY
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}