package com.github.optimusgang.accessibility.converter.impl

import com.github.optimusgang.accessibility.converter.JSONConverter
import com.github.optimusgang.accessibility.dto.HTMLReport
import org.json.JSONObject

class JSONConverterImpl : JSONConverter {
    override fun convertToHTML(jsonObject: JSONObject): HTMLReport {
        val html = StringBuilder()
//        E44859
        // Start the HTML report
        html.append("<!DOCTYPE html>")
            .append("<html lang=\"en\">")
            .append("<head>")
            .append("<meta charset=\"UTF-8\">")
            .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
            .append("<title>Accessibility Report</title>")
            .append("<style>")
            .append("body { font-family: Arial, sans-serif; margin: 20px; line-height: 1.6; }")
            .append("h1, h2, h3 { color: #E44859; }")
            .append(".section { margin-bottom: 30px; }")
            .append(".violation, .incomplete, .inapplicable { border: 1px solid #E44859; padding: 15px; margin-bottom: 15px; border-radius: 5px; }")
            .append(".violation h4, .incomplete h4, .inapplicable h4 { margin-top: 0; }")
            .append(".node { margin-top: 10px; padding-left: 15px; border-left: 3px solid #E44859; }")
            .append(".node pre { background: #f9f9f9; padding: 10px; border: 1px solid #ddd; overflow-x: auto; }")
            .append("a { color: #E44859; text-decoration: none; }")
            .append("a:hover { text-decoration: underline; }")
            .append("</style>")
            .append("</head>")
            .append("<body>")

        // Add header
        html.append("<h1>Accessibility Report</h1>")

        // Add testEngine details
        val testEngine = jsonObject.optJSONObject("testEngine")
        if (testEngine != null) {
            html.append("<div class=\"section\"><h2>Test Engine</h2>")
                .append("<ul>")
                .append("<li><strong>Name:</strong> ").append(testEngine.optString("name", "N/A")).append("</li>")
                .append("<li><strong>Version:</strong> ").append(testEngine.optString("version", "N/A")).append("</li>")
                .append("</ul></div>")
        }

        // Add general metadata
        html.append("<div class=\"section\"><h2>Test Metadata</h2>")
            .append("<ul>")
            .append("<li><strong>URL:</strong> ").append(jsonObject.optString("url", "N/A").replace("host.docker.internal", "localhost")).append("</li>")
            .append("<li><strong>Timestamp:</strong> ").append(jsonObject.optString("timestamp", "N/A")).append("</li>")
            .append("</ul></div>")

        // Violations
        val violations = jsonObject.optJSONArray("violations")
        val violationsCount = violations?.length() ?: 0
        html.append("<div class=\"section\"><h2>Violations - ").append(violationsCount).append("</h2>")
        if (violationsCount > 0) {
            for (i in 0 until violationsCount) {
                val violation = violations!!.getJSONObject(i)
                renderIssue(html, violation, i + 1, "violation")
            }
        } else {
            html.append("<p>No violations found!</p>")
        }
        html.append("</div>")

        // Incomplete checks
        val incomplete = jsonObject.optJSONArray("incomplete")
        val incompleteCount = incomplete?.length() ?: 0
        html.append("<div class=\"section\"><h2>Incomplete Checks - ").append(incompleteCount).append("</h2>")
        if (incompleteCount > 0) {
            for (i in 0 until incompleteCount) {
                val check = incomplete!!.getJSONObject(i)
                renderIssue(html, check, i + 1, "incomplete")
            }
        } else {
            html.append("<p>No incomplete checks found!</p>")
        }
        html.append("</div>")

        // Inapplicable rules
        val inapplicable = jsonObject.optJSONArray("inapplicable")
        val inapplicableCount = inapplicable?.length() ?: 0
        html.append("<div class=\"section\"><h2>Inapplicable Rules - ").append(inapplicableCount).append("</h2>")
        if (inapplicableCount > 0) {
            for (i in 0 until inapplicableCount) {
                val rule = inapplicable!!.getJSONObject(i)
                renderInapplicable(html, rule, i + 1)
            }
        } else {
            html.append("<p>No inapplicable rules found!</p>")
        }
        html.append("</div>")

        // Close HTML
        html.append("</body></html>")

        return HTMLReport(filterGeneratedHTML(html.toString()), inapplicableCount, incompleteCount, violationsCount)
    }

    private fun renderIssue(html: StringBuilder, issue: JSONObject, index: Int, cssClass: String) {
        html.append("<div class=\"").append(cssClass).append("\">")
        html.append("<h4>").append(index).append(". ").append(issue.optString("help", "No Help Available")).append("</h4>")
        html.append("<p><strong>Description:</strong> ").append(issue.optString("description", "N/A")).append("</p>")
        html.append("<p><strong>Impact:</strong> ").append(issue.optString("impact", "N/A")).append("</p>")
        html.append("<p><strong>Help:</strong> <a href=\"")
            .append(issue.optString("helpUrl", "#"))
            .append("\" target=\"_blank\">Learn more</a></p>")

        val nodes = issue.optJSONArray("nodes")
        if (nodes != null && nodes.length() > 0) {
            html.append("<h5>Affected Elements:</h5>")
            for (i in 0 until nodes.length()) {
                val node = nodes.getJSONObject(i)
                html.append("<div class=\"node\">")
                html.append("<p><strong>HTML:</strong> <pre>")
                    .append(escapeHtml(node.optString("html", "No HTML provided")))
                    .append("</pre></p>")
                html.append("<p><strong>Failure Summary:</strong> ").append(node.optString("failureSummary", "N/A")).append("</p>")
                html.append("</div>")
            }
        }
        html.append("</div>")
    }

    private fun renderInapplicable(html: StringBuilder, rule: JSONObject, index: Int) {
        html.append("<div class=\"inapplicable\">")
        html.append("<h4>").append(index).append(". ").append(rule.optString("help", "No Help Available")).append("</h4>")
        html.append("<p><strong>Description:</strong> ").append(rule.optString("description", "N/A")).append("</p>")
        html.append("<p><strong>Help:</strong> <a href=\"")
            .append(rule.optString("helpUrl", "#"))
            .append("\" target=\"_blank\">Learn more</a></p>")
        html.append("</div>")
    }

    private fun escapeHtml(input: String?): String {
        if (input == null) return ""
        return input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#x27;")
    }

    private fun filterGeneratedHTML(html: String): String {
        return html.replace("<script>", "")
            .replace("</script>", "")
            .replace("</template>", "")
            .replace("<template>", "")
            .replace("<marquee>", "")
            .replace("</marquee>", "")
            .replace("<iframe>", "iframe")
            .replace("</iframe>", "iframe")
    }
}


