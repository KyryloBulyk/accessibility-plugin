package org.jetbrains.plugins.template.toolWindow

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import org.jetbrains.plugins.template.axecore.AxeResult
import org.jetbrains.plugins.template.axecore.AxeViolation
import org.jetbrains.plugins.template.settings.AccessibilitySettingsService
import org.json.JSONArray
import org.json.JSONObject
import java.awt.*
import java.net.HttpURLConnection
import java.net.URL
import javax.swing.*
import javax.swing.border.EmptyBorder

/**
 * Suggestions tab UI.
 *
 * Reads the last AxeResult set via [updateResult], parses the HTML report
 * via [HTMLParserImpl] to extract per-section HTML context, then calls
 * the OpenAI API (key from [AccessibilitySettingsService]) to get real
 * accessibility fixes for each selected issue.
 *
 * Layout:
 *   TOP    – Category filter tabs + scrollable issue list
 *   BOTTOM – "Get AI Fix" / "Open in Diff" buttons + inline diff preview
 */
class SuggestionsPanel(private val project: Project) {

    // ── Colors ───────────────────────────────────────────────────────
    companion object {
        private val ACCENT_COLOR   = Color(0xE2, 0x00, 0x74)
        private val CRITICAL_COLOR = Color(0xCC, 0x00, 0x00)
        private val SERIOUS_COLOR  = Color(0xE6, 0x5C, 0x00)
        private val MODERATE_COLOR = Color(0xCC, 0x99, 0x00)
        private val MINOR_COLOR    = Color(0x66, 0x99, 0x00)
    }

    // ── Categories ───────────────────────────────────────────────────
    private enum class Category(val displayName: String) {
        VIOLATIONS("Violations"),
        INCOMPLETE("Incomplete Checks"),
        INAPPLICABLE("Inapplicable Rules")
    }

    // ── Data ─────────────────────────────────────────────────────────
    data class WcagInfo(
        val criterion: String,     // e.g. "WCAG 2.1 — 1.3.1 Info and Relationships (Level A)"
        val whoIsAffected: String, // e.g. "Screen reader users, keyboard-only users"
        val whyItMatters: String,  // 2-3 sentences
        val codeExample: String    // short before/after code snippet
    )

    data class SuggestionItem(
        val title: String,
        val impact: String,
        val affectedCount: Int,
        val originalHtml: String,
        val violation: AxeViolation?
    ) {
        var fixedHtml: String? = null
        var wcagInfo: WcagInfo? = null
    }

    // ── Mutable state ────────────────────────────────────────────────
    private var lastResult: AxeResult? = null

    // class-level so updateResult can trigger a reload
    private val listModel = DefaultListModel<SuggestionItem>()
    private var activeCategory: Category = Category.VIOLATIONS
    private var reloadCallback: ((Category) -> Unit)? = null

    // called by AnalysisPanel after analysis completes
    fun updateResult(result: AxeResult) {
        lastResult = result
        SwingUtilities.invokeLater {
            reloadCallback?.invoke(activeCategory)
        }
    }

    // ── Build UI ─────────────────────────────────────────────────────

    fun getContent(): JComponent {
        val splitter = JBSplitter(true, 0.5f).apply { dividerWidth = 4 }

        // ── TOP: category filter + issue list ────────────────────────
        val topPanel = JBPanel<JBPanel<*>>(BorderLayout(0, 8)).apply {
            border = EmptyBorder(10, 10, 4, 10)
        }

        val categoryPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 4, 0))
        val buttonGroup   = ButtonGroup()
        val violationsBtn  = JToggleButton(Category.VIOLATIONS.displayName,  true)
        val incompleteBtn  = JToggleButton(Category.INCOMPLETE.displayName)
        val inapplicableBtn = JToggleButton(Category.INAPPLICABLE.displayName)
        for (btn in listOf(violationsBtn, incompleteBtn, inapplicableBtn)) {
            buttonGroup.add(btn)
            categoryPanel.add(btn)
        }
        topPanel.add(categoryPanel, BorderLayout.NORTH)

        val issueList = JBList(listModel).apply {
            selectionMode = ListSelectionModel.SINGLE_SELECTION
            cellRenderer  = SuggestionCellRenderer()
        }
        topPanel.add(JBScrollPane(issueList), BorderLayout.CENTER)

        // no-result placeholder shown in the list area
        val noResultLabel = JBLabel(
            "<html><center>Run analysis first to load suggestions.</center></html>",
            SwingConstants.CENTER
        ).apply { foreground = Color.GRAY }

        // ── BOTTOM: fix area ─────────────────────────────────────────
        val bottomPanel = JBPanel<JBPanel<*>>(BorderLayout()).apply {
            border = EmptyBorder(4, 10, 10, 10)
        }

        val placeholderLabel = JBLabel(
            "<html><center>Select an issue above, then click <b>Get AI Fix</b>.</center></html>",
            SwingConstants.CENTER
        ).apply { foreground = Color.GRAY }
        bottomPanel.add(placeholderLabel, BorderLayout.CENTER)

        val statusLabel    = JBLabel(" ")
        val getFixButton   = JButton("Get AI Fix").apply { isEnabled = false }
        val openDiffButton = JButton("Open in Diff Viewer").apply { isEnabled = false }
        val wcagOnlyButton = JButton("Show WCAG Info").apply { isEnabled = false; isVisible = false }

        val buttonRow = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 6, 4))
        buttonRow.add(getFixButton)
        buttonRow.add(wcagOnlyButton)
        buttonRow.add(openDiffButton)
        buttonRow.add(statusLabel)
        bottomPanel.add(buttonRow, BorderLayout.NORTH)

        val diffPreviewArea = JTextArea().apply {
            isEditable    = false
            lineWrap      = true
            wrapStyleWord = true
            font          = Font(Font.MONOSPACED, Font.PLAIN, 12)
            border        = EmptyBorder(8, 8, 8, 8)
        }
        val diffScroll = JBScrollPane(diffPreviewArea)

        // ── Helper: swap centre component ────────────────────────────
        fun showCentre(comp: JComponent) {
            (bottomPanel.layout as BorderLayout).getLayoutComponent(BorderLayout.CENTER)
                ?.let { bottomPanel.remove(it) }
            bottomPanel.remove(placeholderLabel)
            bottomPanel.add(comp, BorderLayout.CENTER)
            bottomPanel.revalidate()
            bottomPanel.repaint()
        }

        // ── Helper: populate list from current result ─────────────────
        fun loadCategory(category: Category) {
            listModel.clear()
            getFixButton.isEnabled    = false
            wcagOnlyButton.isEnabled  = false
            wcagOnlyButton.isVisible  = category == Category.INAPPLICABLE
            getFixButton.isVisible    = category != Category.INAPPLICABLE
            openDiffButton.isEnabled  = false
            showCentre(placeholderLabel)
            statusLabel.text = " "

            val result = lastResult
            if (result == null) {
                listModel.addElement(
                    SuggestionItem("Run analysis first", "", 0, "", null)
                )
                return
            }

            val items: List<SuggestionItem> = when (category) {
                Category.VIOLATIONS -> result.violations.map { v ->
                    SuggestionItem(
                        title        = v.help,
                        impact       = v.impact,
                        affectedCount = v.affectedHtml.size,
                        originalHtml = v.affectedHtml.joinToString("\n\n"),
                        violation    = v
                    )
                }
                Category.INCOMPLETE -> result.rawJson
                    .optJSONArray("incomplete")
                    ?.let { arr ->
                        (0 until arr.length()).map { i ->
                            val obj = arr.getJSONObject(i)
                            val nodes = obj.optJSONArray("nodes")
                            val firstHtml = nodes?.optJSONObject(0)
                                ?.optString("html") ?: ""
                            SuggestionItem(
                                title        = obj.optString("help", "Incomplete check"),
                                impact       = obj.optString("impact", ""),
                                affectedCount = nodes?.length() ?: 0,
                                originalHtml = firstHtml,
                                violation    = AxeViolation(
                                    id              = obj.optString("id"),
                                    impact          = obj.optString("impact", ""),
                                    help            = obj.optString("help"),
                                    helpUrl         = obj.optString("helpUrl", ""),
                                    description     = obj.optString("description", ""),
                                    affectedHtml    = if (firstHtml.isNotBlank()) listOf(firstHtml) else emptyList(),
                                    failureSummaries = emptyList()
                                )
                            )
                        }
                    } ?: emptyList()
                Category.INAPPLICABLE -> result.rawJson
                    .optJSONArray("inapplicable")
                    ?.let { arr ->
                        (0 until arr.length()).map { i ->
                            val obj = arr.getJSONObject(i)
                            SuggestionItem(
                                title        = obj.optString("help", "Inapplicable rule"),
                                impact       = "",
                                affectedCount = 0,
                                originalHtml = "<!-- rule does not apply to this page -->",
                                violation    = null
                            )
                        }
                    } ?: emptyList()
            }

            if (items.isEmpty()) {
                listModel.addElement(SuggestionItem("No items in this category", "", 0, "", null))
            } else {
                items.forEach { listModel.addElement(it) }
            }
        }

        // ── Wiring: category switching ───────────────────────────────
        // register callback so updateResult() can reload the list
        reloadCallback = ::loadCategory

        violationsBtn.addActionListener   { activeCategory = Category.VIOLATIONS;  loadCategory(Category.VIOLATIONS)   }
        incompleteBtn.addActionListener   { activeCategory = Category.INCOMPLETE;   loadCategory(Category.INCOMPLETE)    }
        inapplicableBtn.addActionListener { activeCategory = Category.INAPPLICABLE; loadCategory(Category.INAPPLICABLE)  }

        // ── Wiring: issue selection ──────────────────────────────────
        issueList.addListSelectionListener { e ->
            if (!e.valueIsAdjusting) {
                val selected = issueList.selectedValue
                getFixButton.isEnabled   = selected?.violation != null
                wcagOnlyButton.isEnabled = selected != null && selected.violation == null
                openDiffButton.isEnabled = false
                // sync visibility with current category
                wcagOnlyButton.isVisible = activeCategory == Category.INAPPLICABLE
                getFixButton.isVisible   = activeCategory != Category.INAPPLICABLE
                showCentre(placeholderLabel)
                statusLabel.text = " "
            }
        }

        // ── Wiring: "Get AI Fix" ─────────────────────────────────────
        getFixButton.addActionListener {
            val item      = issueList.selectedValue ?: return@addActionListener
            val violation = item.violation          ?: return@addActionListener

            // Re-use cached fix if already fetched
            if (item.fixedHtml != null) {
                showCentre(buildResultTabs(project, item, diffPreviewArea))
                openDiffButton.isEnabled = true
                return@addActionListener
            }

            val settings = AccessibilitySettingsService.getInstance(project).state
            val apiKey   = settings.openAiApiKey.orEmpty().trim()
            if (apiKey.isEmpty()) {
                statusLabel.text = "⚠ No OpenAI API key — set it in Settings tab."
                return@addActionListener
            }

            getFixButton.isEnabled   = false
            openDiffButton.isEnabled = false
            statusLabel.text         = "Calling LLM…"
            showCentre(placeholderLabel)

            ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    val (fixedHtml, wcagInfo) = callOpenAiFixWithWcag(apiKey, violation)
                    item.fixedHtml = fixedHtml
                    item.wcagInfo  = wcagInfo

                    SwingUtilities.invokeLater {
                        showCentre(buildResultTabs(project, item, diffPreviewArea))
                        openDiffButton.isEnabled = true
                        getFixButton.isEnabled   = true
                        statusLabel.text         = "Fix ready."
                    }
                } catch (ex: Exception) {
                    SwingUtilities.invokeLater {
                        statusLabel.text       = "Error: ${ex.message}"
                        getFixButton.isEnabled = true
                        showCentre(placeholderLabel)
                    }
                }
            }
        }

        // ── Wiring: "Show WCAG Info" (inapplicable rules) ────────────
        wcagOnlyButton.addActionListener {
            val item = issueList.selectedValue ?: return@addActionListener

            if (item.wcagInfo != null) {
                showCentre(buildResultTabs(project, item, null))
                return@addActionListener
            }

            val apiKey = AccessibilitySettingsService.getInstance(project).state.openAiApiKey.orEmpty().trim()
            if (apiKey.isEmpty()) {
                statusLabel.text = "⚠ No OpenAI API key — set it in Settings tab."
                return@addActionListener
            }

            wcagOnlyButton.isEnabled = false
            statusLabel.text = "Loading WCAG info…"

            ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    val wcagPrompt = buildString {
                        appendLine("You are a WCAG accessibility expert.")
                        appendLine("Return ONLY a valid JSON object with no markdown fences:")
                        appendLine("""{
  "criterion": "WCAG 2.1 — X.X.X Name (Level A/AA/AAA)",
  "whoIsAffected": "one sentence listing affected user groups",
  "whyItMatters": "2-3 sentences explaining real-world impact",
  "codeExample": "short code comment showing what this rule checks"
}""")
                        appendLine()
                        appendLine("Rule: ${item.title}")
                    }
                    val raw = callOpenAi(apiKey, wcagPrompt,
                        "Return only valid JSON, no markdown fences, no explanation.")
                        .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                    val obj = JSONObject(raw)
                    item.wcagInfo = WcagInfo(
                        criterion     = obj.optString("criterion", ""),
                        whoIsAffected = obj.optString("whoIsAffected", ""),
                        whyItMatters  = obj.optString("whyItMatters", ""),
                        codeExample   = obj.optString("codeExample", "")
                    )
                    SwingUtilities.invokeLater {
                        showCentre(buildResultTabs(project, item, null))
                        wcagOnlyButton.isEnabled = true
                        statusLabel.text = "WCAG info loaded."
                    }
                } catch (e: Exception) {
                    SwingUtilities.invokeLater {
                        statusLabel.text = "Error: ${e.message}"
                        wcagOnlyButton.isEnabled = true
                    }
                }
            }
        }

        // ── Wiring: "Open in Diff Viewer" ────────────────────────────
        openDiffButton.addActionListener {
            val item     = issueList.selectedValue ?: return@addActionListener
            val original = prettyPrintHtml(item.originalHtml)
            val fixed    = item.fixedHtml ?: return@addActionListener

            val factory  = DiffContentFactory.getInstance()
            val request  = SimpleDiffRequest(
                "AccessForge: Suggested Fix — ${item.title}",
                factory.create(project, original),
                factory.create(project, fixed),
                "Original",
                "Suggested Fix"
            )
            DiffManager.getInstance().showDiff(project, request)
        }

        // Initial load
        loadCategory(Category.VIOLATIONS)

        splitter.firstComponent  = topPanel
        splitter.secondComponent = bottomPanel
        return splitter
    }

    // ── OpenAI call ──────────────────────────────────────────────────

    /**
     * Sends the violation + its affected HTML to GPT-4o and returns
     * the corrected HTML snippet as a plain string.
     *
     * Uses the HTML report section (parsed via [HTMLParserImpl]) as
     * additional context so the model sees the surrounding structure.
     */
    private fun callOpenAiFixWithWcag(
        apiKey: String,
        violation: AxeViolation
    ): Pair<String, WcagInfo?> {
        val landmarkViolationIds = setOf("region", "landmark-one-main",
            "landmark-no-duplicate-main", "landmark-no-duplicate-contentinfo",
            "landmark-unique", "bypass")
        val isLandmarkViolation = violation.id in landmarkViolationIds

        val fixPrompt = if (isLandmarkViolation) {
            val snippets = violation.affectedHtml.joinToString("\n\n")
            buildString {
                appendLine("You are an accessibility expert.")
                appendLine()
                appendLine("## Violation")
                appendLine("ID: ${violation.id}")
                appendLine("Rule: ${violation.help}")
                appendLine("Description: ${violation.description}")
                appendLine("Failure reason: ${violation.failureSummaries.firstOrNull() ?: "see rule description"}")
                appendLine()
                appendLine("## Your task")
                appendLine("Each snippet below is not contained in a landmark region. Wrap each one in the appropriate landmark element (<main>, <nav>, <section aria-label=\"...\">, <aside>, etc.).")
                appendLine("- Fix each snippet independently — do NOT merge them.")
                appendLine("- Return ONLY the fixed snippets separated by a blank line, in the same order.")
                appendLine("- Pretty-print the HTML with 2-space indentation — each tag on its own line.")
                appendLine("- No labels, no explanation, no markdown fences.")
                appendLine()
                appendLine("## Snippets")
                appendLine(snippets)
            }
        } else {
            val snippet = violation.affectedHtml.firstOrNull() ?: "(none)"
            buildString {
                appendLine("You are an accessibility expert performing a minimal HTML fix.")
                appendLine()
                appendLine("## RULES")
                appendLine("- Fix ONLY the snippet shown. Do not add any surrounding page structure.")
                appendLine("- Make the smallest possible change: add/fix an attribute, change a tag, add aria-* text.")
                appendLine("- Do NOT wrap in <html>, <body>, <main>, or any container not already present.")
                appendLine("- Return ONLY the fixed snippet. No explanation, no markdown fences.")
                appendLine("- Pretty-print the HTML with 2-space indentation — each tag on its own line.")
                appendLine()
                appendLine("## Violation")
                appendLine("ID: ${violation.id}")
                appendLine("Rule: ${violation.help}")
                appendLine("Description: ${violation.description}")
                appendLine("Impact: ${violation.impact}")
                appendLine("Failure reason: ${violation.failureSummaries.firstOrNull() ?: "see rule description"}")
                appendLine()
                appendLine("## Snippet to fix")
                appendLine(snippet)
            }
        }

        val wcagPrompt = buildString {
            appendLine("You are a WCAG accessibility expert.")
            appendLine("Return ONLY a valid JSON object with no markdown fences:")
            appendLine("""{
  "criterion": "WCAG 2.1 — X.X.X Name (Level A/AA/AAA)",
  "whoIsAffected": "one sentence listing affected user groups",
  "whyItMatters": "2-3 sentences explaining real-world impact",
  "codeExample": "short before/after code comment showing the fix pattern"
}""")
            appendLine()
            appendLine("Violation: ${violation.help}")
            appendLine("Description: ${violation.description}")
            appendLine("ID: ${violation.id}")
        }

        // Two parallel calls
        val fixedHtml = callOpenAi(apiKey, fixPrompt,
            "Return only the fixed HTML snippet, pretty-printed. Nothing else.")
            .removePrefix("```html").removePrefix("```").removeSuffix("```").trim()

        val wcagInfo = try {
            val wcagRaw = callOpenAi(apiKey, wcagPrompt,
                "Return only valid JSON, no markdown fences, no explanation.")
                .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val obj = JSONObject(wcagRaw)
            WcagInfo(
                criterion     = obj.optString("criterion", ""),
                whoIsAffected = obj.optString("whoIsAffected", ""),
                whyItMatters  = obj.optString("whyItMatters", ""),
                codeExample   = obj.optString("codeExample", "")
            )
        } catch (e: Exception) { null }

        return Pair(fixedHtml, wcagInfo)
    }

    private fun callOpenAi(apiKey: String, prompt: String, systemMsg: String): String {
        val requestBody = JSONObject().apply {
            put("model", "gpt-4o")
            put("max_tokens", 1024)
            put("messages", JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", systemMsg) })
                put(JSONObject().apply { put("role", "user");   put("content", prompt) })
            })
        }.toString()

        val conn = (URL("https://api.openai.com/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            doOutput = true; connectTimeout = 15_000; readTimeout = 60_000
        }
        conn.outputStream.use { it.write(requestBody.toByteArray()) }

        val body = if (conn.responseCode in 200..299)
            conn.inputStream.bufferedReader().readText()
        else
            throw RuntimeException("OpenAI ${conn.responseCode}: ${conn.errorStream?.bufferedReader()?.readText()}")

        return JSONObject(body).getJSONArray("choices")
            .getJSONObject(0).getJSONObject("message").optString("content", "")
    }

    /**
     * Builds a JTabbedPane with "Fix Preview" and "WCAG Info" tabs.
     */
    private fun buildResultTabs(project: Project, item: SuggestionItem, existingArea: JTextArea? = null): JComponent {
        val tabs = JTabbedPane()

        // ── Tab 1: Fix Preview — only if fix exists ─────────────────
        if (item.fixedHtml != null) {
            val diffArea = existingArea ?: JTextArea().apply {
                isEditable = false; lineWrap = true; wrapStyleWord = true
                font = Font(Font.MONOSPACED, Font.PLAIN, 12)
            }
            diffArea.text = buildPreviewText(item.originalHtml, item.fixedHtml!!)
            diffArea.caretPosition = 0
            tabs.addTab("Fix Preview", JBScrollPane(diffArea))
        }

        // ── Tab 2: WCAG Info ──────────────────────────────────────────
        val wcag = item.wcagInfo
        if (wcag != null) {
            val infoPanel = JBPanel<JBPanel<*>>().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                border = javax.swing.border.EmptyBorder(12, 12, 12, 12)
            }

            fun addRow(label: String, value: String, mono: Boolean = false) {
                val row = JBPanel<JBPanel<*>>().apply {
                    layout = BoxLayout(this, BoxLayout.Y_AXIS)
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 3, 0, 0, ACCENT_COLOR),
                        javax.swing.border.EmptyBorder(6, 8, 6, 4)
                    )
                    alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                }
                row.add(JBLabel("<html><b>$label</b></html>").apply { alignmentX = Component.LEFT_ALIGNMENT })
                row.add(Box.createVerticalStrut(4))
                if (mono) {
                    row.add(JTextArea(value).apply {
                        isEditable = false; lineWrap = true; wrapStyleWord = true
                        font = Font(Font.MONOSPACED, Font.PLAIN, 11)
                        background = UIManager.getColor("TextArea.background") ?: Color(0xF5, 0xF5, 0xF5)
                        border = BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(Color(0xDD, 0xDD, 0xDD)),
                            javax.swing.border.EmptyBorder(4, 6, 4, 6)
                        )
                        alignmentX = Component.LEFT_ALIGNMENT
                        maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                    })
                } else {
                    row.add(JBLabel("<html>${value.replace("\n", "<br/>")}</html>").apply {
                        alignmentX = Component.LEFT_ALIGNMENT
                        maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
                    })
                }
                infoPanel.add(row)
                infoPanel.add(Box.createVerticalStrut(8))
            }

            addRow("WCAG Criterion", wcag.criterion)
            addRow("Who is affected", wcag.whoIsAffected)
            addRow("Why it matters", wcag.whyItMatters)
            if (wcag.codeExample.isNotBlank()) addRow("Fix pattern", wcag.codeExample, mono = true)
            infoPanel.add(Box.createVerticalGlue())

            tabs.addTab("WCAG Info", JBScrollPane(infoPanel).apply { border = null })
        }

        return tabs
    }

    // ── Helpers ──────────────────────────────────────────────────────

    private fun buildPreviewText(original: String, fixed: String) = buildString {
        appendLine("── ORIGINAL ──────────────────────────────────────")
        appendLine(prettyPrintHtml(original))
        appendLine()
        appendLine("── SUGGESTED FIX ─────────────────────────────────")
        appendLine(fixed)
    }

    /**
     * Pretty-prints a single-line HTML snippet by splitting on tag boundaries.
     * Uses a regex that matches full tags (including attribute values that may
     * contain >) so it doesn't break on e.g. style="background: rgb(0,0,0)".
     */
    private fun prettyPrintHtml(html: String): String {
        if (html.lines().size > 1) return html  // already formatted
        val sb = StringBuilder()
        var indent = 0
        // Match either a full tag or a text node between tags
        val tagRegex = Regex("""<[^>]*(?:"[^"]*"[^>]*)*>|[^<]+""")
        for (token in tagRegex.findAll(html).map { it.value.trim() }.filter { it.isNotEmpty() }) {
            when {
                token.startsWith("</") -> {
                    indent = maxOf(0, indent - 1)
                    sb.appendLine("  ".repeat(indent) + token)
                }
                token.endsWith("/>") || Regex("""^<(br|hr|img|input|meta|link)[\s>]""", RegexOption.IGNORE_CASE).containsMatchIn(token) -> {
                    sb.appendLine("  ".repeat(indent) + token)
                }
                token.startsWith("<") -> {
                    sb.appendLine("  ".repeat(indent) + token)
                    indent++
                }
                else -> sb.appendLine("  ".repeat(indent) + token)
            }
        }
        return sb.toString().trimEnd()
    }

    // ── Cell Renderer ────────────────────────────────────────────────

    private inner class SuggestionCellRenderer : ListCellRenderer<SuggestionItem> {
        override fun getListCellRendererComponent(
            list: JList<out SuggestionItem>,
            value: SuggestionItem?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean
        ): Component {
            val panel = JBPanel<JBPanel<*>>(BorderLayout(8, 2)).apply {
                border     = EmptyBorder(6, 8, 6, 8)
                isOpaque   = true
                background = if (isSelected)
                    UIManager.getColor("List.selectionBackground") ?: Color(0x33, 0x66, 0xCC)
                else
                    UIManager.getColor("List.background") ?: Color.WHITE
            }

            val fgColor = if (isSelected)
                UIManager.getColor("List.selectionForeground") ?: Color.WHITE
            else
                UIManager.getColor("List.foreground") ?: Color.BLACK

            val cachedMark = if (value?.fixedHtml != null) "✓ " else ""
            val titleLabel = JBLabel("$cachedMark${index + 1}. ${value?.title ?: ""}").apply {
                font      = font.deriveFont(Font.BOLD, 12f)
                foreground = fgColor
            }
            panel.add(titleLabel, BorderLayout.CENTER)

            if (value != null && value.impact.isNotBlank()) {
                val impactColor = when (value.impact.lowercase()) {
                    "critical" -> CRITICAL_COLOR
                    "serious"  -> SERIOUS_COLOR
                    "moderate" -> MODERATE_COLOR
                    "minor"    -> MINOR_COLOR
                    else       -> Color.GRAY
                }
                val badge = JBLabel(" ${value.impact.uppercase()} ").apply {
                    foreground = Color.WHITE
                    isOpaque   = true
                    background = impactColor
                    font       = font.deriveFont(Font.BOLD, 10f)
                    border     = EmptyBorder(1, 4, 1, 4)
                }
                val infoPanel = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
                    isOpaque = false
                    add(badge)
                    add(JBLabel("(${value.affectedCount})").apply { foreground = if (isSelected) fgColor else Color.GRAY })
                }
                panel.add(infoPanel, BorderLayout.EAST)
            }

            return panel
        }
    }
}