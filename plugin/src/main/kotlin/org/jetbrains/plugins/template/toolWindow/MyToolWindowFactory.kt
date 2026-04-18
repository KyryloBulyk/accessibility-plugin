package org.jetbrains.plugins.template.toolWindow

import com.github.optimusgang.accessibility.converter.JSONConverter
import com.github.optimusgang.accessibility.converter.impl.JSONConverterImpl
import com.github.optimusgang.accessibility.dto.HTMLReport
import com.intellij.diff.DiffManager
import com.intellij.diff.DiffContentFactory
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTabbedPane
import com.intellij.ui.content.ContentFactory
import org.jetbrains.plugins.template.axecore.AxeRunner
import org.jetbrains.plugins.template.axecore.AxeResult
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.*

class MyToolWindowFactory : ToolWindowFactory {

    init {
        thisLogger().warn("Don't forget to remove all non-needed sample code files with their corresponding registration entries in `plugin.xml`.")
    }

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val content = ContentFactory.getInstance().createContent(
            AccessibilityToolWindow(project).getContent(),
            null,
            false
        )
        toolWindow.contentManager.addContent(content)
    }

    override fun shouldBeAvailable(project: Project) = true
}

class AccessibilityToolWindow(private val project: Project) {

    private var lastResult: AxeResult? = null
    private var lastFixedHtml: String? = null
    private var lastOriginalHtml: String? = null

    fun getContent(): JComponent {
        val tabs = JBTabbedPane()
        tabs.addTab("Analysis", buildAnalysisTab())
        tabs.addTab("Fix", buildFixTab())
        return tabs
    }

    // ── ANALYSIS TAB ──────────────────────────────────────────────

    private fun buildAnalysisTab(): JComponent {
        val panel = JBPanel<JBPanel<*>>(BorderLayout(8, 8))
        panel.border = BorderFactory.createEmptyBorder(10, 10, 10, 10)

        // URL input row
        val urlField = JTextField("https://")
        val runButton = JButton("Run Analysis")

        val topPanel = JBPanel<JBPanel<*>>(BorderLayout(4, 4))
        val urlRow = JBPanel<JBPanel<*>>(BorderLayout(4, 0))
        urlRow.add(JBLabel("URL:"), BorderLayout.WEST)
        urlRow.add(urlField, BorderLayout.CENTER)
        topPanel.add(urlRow, BorderLayout.CENTER)
        topPanel.add(runButton, BorderLayout.SOUTH)
        topPanel.border = BorderFactory.createEmptyBorder(0, 0, 6, 0)
        panel.add(topPanel, BorderLayout.NORTH)

        // Results area
        val resultsArea = JTextArea()
        resultsArea.isEditable = false
        resultsArea.lineWrap = true
        resultsArea.wrapStyleWord = true
        resultsArea.font = resultsArea.font.deriveFont(12f)
        resultsArea.text = "Enter a URL and click Run Analysis."
        val scroll = JBScrollPane(resultsArea)
        panel.add(scroll, BorderLayout.CENTER)

        // Status label
        val statusLabel = JBLabel(" ")
        panel.add(statusLabel, BorderLayout.SOUTH)

        runButton.addActionListener {
            val url = urlField.text.trim()
            if (url.isEmpty() || url == "https://") {
                statusLabel.text = "Please enter a valid URL."
                return@addActionListener
            }

            runButton.isEnabled = false
            statusLabel.text = "Running axe-core analysis..."
            resultsArea.text = ""

            ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    val result = AxeRunner.analyze(url)
                    //JSON Converter => HTML



                } catch (e: Exception) {
                    SwingUtilities.invokeLater {
                        resultsArea.text = "Error: ${e.message}"
                        statusLabel.text = "Analysis failed."
                        runButton.isEnabled = true
                    }
                }
            }
        }

        return panel
    }

    // ── FIX TAB ───────────────────────────────────────────────────

    private fun buildFixTab(): JComponent {
        val panel = JBPanel<JBPanel<*>>(BorderLayout(8, 8))
        panel.border = BorderFactory.createEmptyBorder(10, 10, 10, 10)

        // API key input row
        val apiKeyField = JPasswordField()
        val topPanel = JBPanel<JBPanel<*>>(BorderLayout(4, 0))
        topPanel.add(JBLabel("OpenAI key:"), BorderLayout.WEST)
        topPanel.add(apiKeyField, BorderLayout.CENTER)
        topPanel.border = BorderFactory.createEmptyBorder(0, 0, 6, 0)
        panel.add(topPanel, BorderLayout.NORTH)

        // Fix description area
        val fixArea = JTextArea()
        fixArea.isEditable = false
        fixArea.lineWrap = true
        fixArea.wrapStyleWord = true
        fixArea.font = fixArea.font.deriveFont(12f)
        fixArea.text = "Run Analysis first, then click 'Get Fix' to see LLM suggestions."
        val scroll = JBScrollPane(fixArea)
        panel.add(scroll, BorderLayout.CENTER)

        // Bottom buttons
        val statusLabel = JBLabel(" ")
        val fixButton = JButton("Get Fix")
        val diffButton = JButton("Open Diff")
        diffButton.isEnabled = false

        val bottomRow = JBPanel<JBPanel<*>>(FlowLayout(FlowLayout.LEFT, 6, 0))
        bottomRow.add(fixButton)
        bottomRow.add(diffButton)
        bottomRow.add(statusLabel)

        val south = JBPanel<JBPanel<*>>(BorderLayout())
        south.add(bottomRow, BorderLayout.CENTER)
        panel.add(south, BorderLayout.SOUTH)

        // Get Fix — calls OpenAI API per violation
        fixButton.addActionListener {
            val result = lastResult
            if (result == null) {
                statusLabel.text = "Run Analysis first."
                return@addActionListener
            }
            if (result.violations.isEmpty()) {
                statusLabel.text = "No violations to fix."
                return@addActionListener
            }

            val apiKey = String(apiKeyField.password).trim()
            if (apiKey.isEmpty()) {
                statusLabel.text = "Enter OpenAI API key."
                return@addActionListener
            }

            fixButton.isEnabled = false
            diffButton.isEnabled = false
            statusLabel.text = "Calling LLM..."
            fixArea.text = ""

            ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    // Беремо тільки перший affected HTML фрагмент кожного violation
                    val blocks = result.violations.mapNotNull { v ->
                        val html = v.affectedHtml.firstOrNull() ?: return@mapNotNull null
                        mapOf("violation" to v.help, "html" to html)
                    }

                    val prompt = """
Fix each HTML snippet below to resolve its accessibility violation.
Return ONLY a JSON array in the same order, each item: {"original": "...", "fixed": "..."}
No explanation, no markdown fences.

${org.json.JSONArray(blocks)}
""".trimIndent()

                    val requestBody = org.json.JSONObject().apply {
                        put("model", "gpt-4o")
                        put("messages", org.json.JSONArray().apply {
                            put(org.json.JSONObject().apply {
                                put("role", "system")
                                put("content", "You are an accessibility expert. Return only valid JSON, nothing else.")
                            })
                            put(org.json.JSONObject().apply {
                                put("role", "user")
                                put("content", prompt)
                            })
                        })
                    }.toString()

                    val url = java.net.URL("https://api.openai.com/v1/chat/completions")
                    val connection = url.openConnection() as java.net.HttpURLConnection
                    connection.requestMethod = "POST"
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("Authorization", "Bearer $apiKey")
                    connection.doOutput = true
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 60_000
                    connection.outputStream.use { it.write(requestBody.toByteArray()) }

                    val responseBody = connection.inputStream.bufferedReader().readText()
                    val content = org.json.JSONObject(responseBody)
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content")
                        .trim()

                    val fixes = org.json.JSONArray(content)

                    // original = всі оригінальні фрагменти, fixed = всі виправлені
                    val originals = StringBuilder()
                    val fixeds = StringBuilder()
                    for (i in 0 until fixes.length()) {
                        val fix = fixes.getJSONObject(i)
                        originals.appendLine(fix.optString("original"))
                        originals.appendLine()
                        fixeds.appendLine(fix.optString("fixed"))
                        fixeds.appendLine()
                    }

                    lastOriginalHtml = originals.toString()
                    lastFixedHtml = fixeds.toString()

                    SwingUtilities.invokeLater {
                        fixArea.text = "Got ${fixes.length()} fix(es). Click 'Open Diff' to review."
                        diffButton.isEnabled = true
                        statusLabel.text = "Ready."
                        fixButton.isEnabled = true
                    }

                } catch (e: Exception) {
                    SwingUtilities.invokeLater {
                        fixArea.text = "Error: ${e.message}"
                        statusLabel.text = "Fix failed."
                        fixButton.isEnabled = true
                    }
                }
            }
        }

        // Open Diff — shows IntelliJ diff window
        diffButton.addActionListener {
            val original = lastOriginalHtml ?: return@addActionListener
            val fixed = lastFixedHtml ?: return@addActionListener

            val factory = DiffContentFactory.getInstance()
            val originalContent = factory.create(project, original)
            val fixedContent = factory.create(project, fixed)

            val request = SimpleDiffRequest(
                "AccessForge: Accessibility Fix",
                originalContent,
                fixedContent,
                "Original",
                "Fixed"
            )

            DiffManager.getInstance().showDiff(project, request)
        }

        return panel
    }

}