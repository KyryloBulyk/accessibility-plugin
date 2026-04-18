package org.jetbrains.plugins.template.axecore

import com.deque.axe.AXE
import io.github.bonigarcia.wdm.WebDriverManager
import org.json.JSONArray
import org.json.JSONObject
import org.openqa.selenium.chrome.ChromeDriver
import org.openqa.selenium.chrome.ChromeOptions
import org.openqa.selenium.support.ui.ExpectedConditions
import org.openqa.selenium.support.ui.WebDriverWait
import java.time.Duration

/**
 * Single violation item parsed from axe-core JSON response.
 */
data class AxeViolation(
    val id: String,
    val impact: String,
    val help: String,
    val helpUrl: String,
    val description: String,
    val affectedHtml: List<String>,    // HTML snippets of affected nodes
    val failureSummaries: List<String> // failure summaries per node
)

/**
 * Full result returned by AxeRunner.analyze().
 * Contains both structured data and the raw JSON for further use.
 */
data class AxeResult(
    val url: String,
    val timestamp: String,
    val violationCount: Int,
    val incompleteCount: Int,
    val inapplicableCount: Int,
    val violations: List<AxeViolation>,
    val pageSource: String,            // повний HTML сторінки
    val rawJson: JSONObject            // full axe-core response, stripped of metadata
)

/**
 * Runs axe-core accessibility analysis on a given URL using headless Chrome.
 * No MongoDB, no Spring — pure analysis, returns AxeResult.
 *
 * Usage:
 *   val result = AxeRunner.analyze("https://example.com")
 *   println(result.violationCount)
 *   println(result.rawJson.toString(2))
 */
object AxeRunner {

    /**
     * Analyze the given URL for accessibility violations.
     *
     * @param url        The URL to analyze. Use http://host.docker.internal/... when running in Docker.
     * @param chromePath Optional path to Chrome binary. Defaults to macOS path.
     *                   Linux: "/usr/bin/google-chrome"
     *                   macOS: "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
     * @throws IllegalStateException if axe.min.js is not found in resources
     * @throws Exception if Chrome fails to start or analysis fails
     */
    fun analyze(
        url: String,
        chromePath: String = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
    ): AxeResult {

        WebDriverManager.chromedriver().setup()

        val options = ChromeOptions().apply {
            addArguments("--headless")
            addArguments("--no-sandbox")
            addArguments("--disable-dev-shm-usage")
            addArguments("--disable-gpu")
            addArguments("--remote-allow-origins=*")
            setBinary(chromePath)
        }

        val driver = ChromeDriver(options)

        try {
            driver.get(url)

            // Wait for full page load
            WebDriverWait(driver, Duration.ofSeconds(10))
                .until(ExpectedConditions.jsReturnsValue("return document.readyState === 'complete'"))

            // Додаткова пауза для динамічного контенту
            Thread.sleep(2000)

            // Load axe.min.js from resources (must be present in axe-core/src/main/resources/)
            val axeScript = AxeRunner::class.java.getResource("/axe.min.js")
                ?: throw IllegalStateException(
                    "axe.min.js not found in resources. " +
                            "Copy it to axe-core/src/main/resources/axe.min.js"
                )

            // Run axe-core analysis — виключаємо iframe щоб уникнути StaleElementReferenceException
            val response: JSONObject = AXE.Builder(driver, axeScript)
                .options("{ \"iframes\": false }")
                .analyze().apply {
                    remove("testRunner")
                    remove("testEnvironment")
                    remove("toolOptions")
                }

            // Зберігаємо HTML сторінки поки driver ще відкритий
            val pageSource = driver.pageSource ?: ""

            return parseResult(url, response, pageSource)

        } finally {
            driver.quit()
        }
    }

    /**
     * Parse raw axe-core JSONObject into structured AxeResult.
     */
    private fun parseResult(url: String, response: JSONObject, pageSource: String = ""): AxeResult {
        val violationsArray  = response.optJSONArray("violations")  ?: JSONArray()
        val incompleteArray  = response.optJSONArray("incomplete")  ?: JSONArray()
        val inapplicableArray = response.optJSONArray("inapplicable") ?: JSONArray()

        val violations = parseViolations(violationsArray)

        return AxeResult(
            url             = response.optString("url", url),
            timestamp       = response.optString("timestamp", ""),
            violationCount  = violationsArray.length(),
            incompleteCount = incompleteArray.length(),
            inapplicableCount = inapplicableArray.length(),
            violations      = violations,
            pageSource      = pageSource,
            rawJson         = response
        )
    }

    /**
     * Parse violations array into list of AxeViolation.
     */
    private fun parseViolations(violationsArray: JSONArray): List<AxeViolation> {
        val result = mutableListOf<AxeViolation>()

        for (i in 0 until violationsArray.length()) {
            val v = violationsArray.getJSONObject(i)
            val nodesArray = v.optJSONArray("nodes") ?: JSONArray()

            val affectedHtml = mutableListOf<String>()
            val failureSummaries = mutableListOf<String>()

            for (j in 0 until nodesArray.length()) {
                val node = nodesArray.getJSONObject(j)
                node.optString("html").takeIf { it.isNotBlank() }?.let { affectedHtml.add(it) }
                node.optString("failureSummary").takeIf { it.isNotBlank() }?.let { failureSummaries.add(it) }
            }

            result.add(
                AxeViolation(
                    id          = v.optString("id", ""),
                    impact      = v.optString("impact", ""),
                    help        = v.optString("help", ""),
                    helpUrl     = v.optString("helpUrl", ""),
                    description = v.optString("description", ""),
                    affectedHtml     = affectedHtml,
                    failureSummaries = failureSummaries
                )
            )
        }

        return result
    }

    /**
     * Serialize AxeResult to a clean JSON string suitable for
     * sending to a backend, logging, or displaying in the plugin UI.
     */
    fun toJson(result: AxeResult): String {
        val output = JSONObject().apply {
            put("url", result.url)
            put("timestamp", result.timestamp)
            put("violationCount", result.violationCount)
            put("incompleteCount", result.incompleteCount)
            put("inapplicableCount", result.inapplicableCount)
            put("violations", JSONArray().also { arr ->
                result.violations.forEach { v ->
                    arr.put(JSONObject().apply {
                        put("id", v.id)
                        put("impact", v.impact)
                        put("help", v.help)
                        put("helpUrl", v.helpUrl)
                        put("description", v.description)
                        put("affectedHtml", JSONArray(v.affectedHtml))
                        put("failureSummaries", JSONArray(v.failureSummaries))
                    })
                }
            })
        }
        return output.toString(2)
    }
}