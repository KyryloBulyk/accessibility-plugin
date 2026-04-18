package com.github.optimusgang.accessibility.converter.impl;

import com.github.optimusgang.accessibility.converter.JSONConverter;
import com.github.optimusgang.accessibility.dto.HTMLReport;
import org.json.JSONArray;
import org.json.JSONObject;

public class JSONConverterImpl implements JSONConverter {
    @Override
    public HTMLReport convertToHTML(JSONObject jsonObject) {
        StringBuilder html = new StringBuilder();

        // Start the HTML report
        html.append("<!DOCTYPE html>")
                .append("<html lang=\"en\">")
                .append("<head>")
                .append("<meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
                .append("<title>Accessibility Report</title>")
                .append("<style>")
                .append("body { font-family: Arial, sans-serif; margin: 20px; line-height: 1.6; }")
                .append("h1, h2, h3 { color: #E20074; }")
                .append(".section { margin-bottom: 30px; }")
                .append(".violation, .incomplete, .inapplicable { border: 1px solid #E20074; padding: 15px; margin-bottom: 15px; border-radius: 5px; }")
                .append(".violation h4, .incomplete h4, .inapplicable h4 { margin-top: 0; }")
                .append(".node { margin-top: 10px; padding-left: 15px; border-left: 3px solid #E20074; }")
                .append(".node pre { background: #f9f9f9; padding: 10px; border: 1px solid #ddd; overflow-x: auto; }")
                .append("a { color: #E20074; text-decoration: none; }")
                .append("a:hover { text-decoration: underline; }")
                .append("</style>")
                .append("</head>")
                .append("<body>");

        // Add header
        html.append("<h1>Accessibility Report</h1>");

        // Add testEngine details
        JSONObject testEngine = jsonObject.optJSONObject("testEngine");
        if (testEngine != null) {
            html.append("<div class=\"section\"><h2>Test Engine</h2>")
                    .append("<ul>")
                    .append("<li><strong>Name:</strong> ").append(testEngine.optString("name", "N/A")).append("</li>")
                    .append("<li><strong>Version:</strong> ").append(testEngine.optString("version", "N/A")).append("</li>")
                    .append("</ul></div>");
        }

        // Add general metadata
        html.append("<div class=\"section\"><h2>Test Metadata</h2>")
                .append("<ul>")
                .append("<li><strong>URL:</strong> ").append(jsonObject.optString("url", "N/A").replace("host.docker.internal", "localhost")).append("</li>")
                .append("<li><strong>Timestamp:</strong> ").append(jsonObject.optString("timestamp", "N/A")).append("</li>")
                .append("</ul></div>");

        // Violations
        JSONArray violations = jsonObject.optJSONArray("violations");
        int violationsCount = (violations != null) ? violations.length() : 0;
        html.append("<div class=\"section\"><h2>Violations - ").append(violationsCount).append("</h2>");
        if (violationsCount > 0) {
            for (int i = 0; i < violationsCount; i++) {
                JSONObject violation = violations.getJSONObject(i);
                renderIssue(html, violation, i + 1, "violation");
            }
        } else {
            html.append("<p>No violations found!</p>");
        }
        html.append("</div>");

        // Incomplete checks
        JSONArray incomplete = jsonObject.optJSONArray("incomplete");
        int incompleteCount = (incomplete != null) ? incomplete.length() : 0;
        html.append("<div class=\"section\"><h2>Incomplete Checks - ").append(incompleteCount).append("</h2>");
        if (incompleteCount > 0) {
            for (int i = 0; i < incompleteCount; i++) {
                JSONObject check = incomplete.getJSONObject(i);
                renderIssue(html, check, i + 1, "incomplete");
            }
        } else {
            html.append("<p>No incomplete checks found!</p>");
        }
        html.append("</div>");

        // Inapplicable rules
        JSONArray inapplicable = jsonObject.optJSONArray("inapplicable");
        int inapplicableCount = (inapplicable != null) ? inapplicable.length() : 0;
        html.append("<div class=\"section\"><h2>Inapplicable Rules - ").append(inapplicableCount).append("</h2>");
        if (inapplicableCount > 0) {
            for (int i = 0; i < inapplicableCount; i++) {
                JSONObject rule = inapplicable.getJSONObject(i);
                renderInapplicable(html, rule, i + 1);
            }
        } else {
            html.append("<p>No inapplicable rules found!</p>");
        }
        html.append("</div>");

        // Close HTML
        html.append("</body></html>");

        return new HTMLReport(filterGeneratedHTML(html.toString()), inapplicableCount, incompleteCount, violationsCount);
    }

    private void renderIssue(StringBuilder html, JSONObject issue, int index, String cssClass) {
        html.append("<div class=\"").append(cssClass).append("\">");
        html.append("<h4>").append(index).append(". ").append(issue.optString("help", "No Help Available")).append("</h4>");
        html.append("<p><strong>Description:</strong> ").append(issue.optString("description", "N/A")).append("</p>");
        html.append("<p><strong>Impact:</strong> ").append(issue.optString("impact", "N/A")).append("</p>");
        html.append("<p><strong>Help:</strong> <a href=\"")
                .append(issue.optString("helpUrl", "#"))
                .append("\" target=\"_blank\">Learn more</a></p>");

        JSONArray nodes = issue.optJSONArray("nodes");
        if (nodes != null && nodes.length() > 0) {
            html.append("<h5>Affected Elements:</h5>");
            for (int i = 0; i < nodes.length(); i++) {
                JSONObject node = nodes.getJSONObject(i);
                html.append("<div class=\"node\">");
                html.append("<p><strong>HTML:</strong> <pre>")
                        .append(escapeHtml(node.optString("html", "No HTML provided")))
                        .append("</pre></p>");
                html.append("<p><strong>Failure Summary:</strong> ").append(node.optString("failureSummary", "N/A")).append("</p>");
                html.append("</div>");
            }
        }
        html.append("</div>");
    }

    private void renderInapplicable(StringBuilder html, JSONObject rule, int index) {
        html.append("<div class=\"inapplicable\">");
        html.append("<h4>").append(index).append(". ").append(rule.optString("help", "No Help Available")).append("</h4>");
        html.append("<p><strong>Description:</strong> ").append(rule.optString("description", "N/A")).append("</p>");
        html.append("<p><strong>Help:</strong> <a href=\"")
                .append(rule.optString("helpUrl", "#"))
                .append("\" target=\"_blank\">Learn more</a></p>");
        html.append("</div>");
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#x27;");
    }
    // Post-processing method to filter unwanted tags
    private String filterGeneratedHTML(String html) {
        return html.replaceAll("<script>", "")
                .replaceAll("</script>", "")
                .replaceAll("</template>", "")
                .replaceAll("<template>", "")
                .replaceAll("<marquee>", "")
                .replaceAll("</marquee>", "")
                .replaceAll("<iframe>", "iframe")
                .replaceAll("</iframe>", "iframe");
    }
}
