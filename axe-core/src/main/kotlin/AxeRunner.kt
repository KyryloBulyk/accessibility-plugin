package org.jetbrains.plugins.template.axecore

import com.deque.axe.AXE
import com.github.optimusgang.accessibility.converter.impl.JSONConverterImpl
import com.github.optimusgang.accessibility.dto.HTMLReport
import com.github.optimusgang.accessibility.dto.HTMLReportCreateRequest
import com.github.optimusgang.accessibility.dto.ProjectCreateRequest
import com.github.optimusgang.accessibility.repository.impl.MongoProjectRepository
import io.github.bonigarcia.wdm.WebDriverManager
import org.json.JSONArray
import org.json.JSONObject
import org.openqa.selenium.chrome.ChromeDriver
import org.openqa.selenium.chrome.ChromeOptions
import org.openqa.selenium.support.ui.ExpectedConditions
import org.openqa.selenium.support.ui.WebDriverWait
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

data class AxeViolation(
    val id: String,
    val impact: String,
    val help: String,
    val helpUrl: String,
    val description: String,
    val affectedHtml: List<String>,
    val failureSummaries: List<String>
)

data class AxeResult(
    val url: String,
    val projectId: String,
    val timestamp: String,
    val violationCount: Int,
    val incompleteCount: Int,
    val inapplicableCount: Int,
    val violations: List<AxeViolation>,
    val pageSource: String,
    val htmlReport: HTMLReport,
    val rawJson: JSONObject
)

object AxeRunner {

    private val converter = JSONConverterImpl()

    /**
     * Analyze the given URL for accessibility violations.
     * Saves HTML report to MongoDB via MongoProjectRepository.
     *
     * @param url        URL to analyze
     * @param projectId  must already exist in registered-projects collection
     * @param chromePath path to Chrome binary
     * @param mongoUri   MongoDB connection string
     */
    fun analyze(
        url: String,
        projectId: String,
        chromePath: String = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
        mongoUri: String = "mongodb+srv://user1:user1@cluster0.msdpad0.mongodb.net"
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

            WebDriverWait(driver, Duration.ofSeconds(10))
                .until(ExpectedConditions.jsReturnsValue("return document.readyState === 'complete'"))

            Thread.sleep(2000)

            val axeScript = AxeRunner::class.java.getResource("/axe.min.js")
                ?: throw IllegalStateException("axe.min.js not found in resources.")

            val response: JSONObject = AXE.Builder(driver, axeScript)
                .options("{ \"iframes\": false }")
                .analyze().apply {
                    remove("testRunner")
                    remove("testEnvironment")
                    remove("toolOptions")
                }

            val pageSource = driver.pageSource ?: ""

            // Генеруємо HTML репорт через JSONConverterImpl з common
            val htmlReport = converter.convertToHTML(response)

            val result = parseResult(url, projectId, response, pageSource, htmlReport)

            // Зберігаємо в MongoDB через MongoProjectRepository з common
            saveToMongo(result, mongoUri)

            return result

        } finally {
            driver.quit()
        }
    }

    /**
     * Create a new project in MongoDB.
     * Потрібно викликати перед першим analyze() для цього projectId.
     */
    fun createProject(
        projectId: String,
        name: String,
        description: String,
        mongoUri: String = "mongodb+srv://user1:user1@cluster0.msdpad0.mongodb.net"
    ) {
        val repo = MongoProjectRepository(connectionString = mongoUri)
        repo.saveProject(
            ProjectCreateRequest(
                projectId   = projectId,
                name        = name,
                description = description,
                createdAt   = LocalDateTime.now()
            )
        )
    }

    /**
     * Get all projects from MongoDB.
     */
    fun getProjects(
        mongoUri: String = "mongodb+srv://user1:user1@cluster0.msdpad0.mongodb.net"
    ) = MongoProjectRepository(connectionString = mongoUri).getProjects()

    // ── private ───────────────────────────────────────────────────

    private fun saveToMongo(result: AxeResult, mongoUri: String) {
        try {
            val repo = MongoProjectRepository(connectionString = mongoUri)
            repo.saveHTMLReport(
                HTMLReportCreateRequest(
                    html         = result.htmlReport.htmlValue,
                    inapplicable = result.inapplicableCount,
                    incomplete   = result.incompleteCount,
                    violations   = result.violationCount,
                    projectId    = result.projectId,
                    createdAt    = Instant.now()
                )
            )
        } catch (e: Exception) {
            // MongoDB недоступна — не блокуємо аналіз
            println("Could not save to MongoDB: ${e.message}")
        }
    }

    private fun parseResult(
        url: String,
        projectId: String,
        response: JSONObject,
        pageSource: String,
        htmlReport: HTMLReport
    ): AxeResult {
        val violationsArray   = response.optJSONArray("violations")   ?: JSONArray()
        val incompleteArray   = response.optJSONArray("incomplete")   ?: JSONArray()
        val inapplicableArray = response.optJSONArray("inapplicable") ?: JSONArray()

        return AxeResult(
            url               = response.optString("url", url),
            projectId         = projectId,
            timestamp         = response.optString("timestamp", ""),
            violationCount    = violationsArray.length(),
            incompleteCount   = incompleteArray.length(),
            inapplicableCount = inapplicableArray.length(),
            violations        = parseViolations(violationsArray),
            pageSource        = pageSource,
            htmlReport        = htmlReport,
            rawJson           = response
        )
    }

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
                    id               = v.optString("id", ""),
                    impact           = v.optString("impact", ""),
                    help             = v.optString("help", ""),
                    helpUrl          = v.optString("helpUrl", ""),
                    description      = v.optString("description", ""),
                    affectedHtml     = affectedHtml,
                    failureSummaries = failureSummaries
                )
            )
        }
        return result
    }

    fun toJson(result: AxeResult): String {
        return JSONObject().apply {
            put("url",               result.url)
            put("projectId",         result.projectId)
            put("timestamp",         result.timestamp)
            put("violationCount",    result.violationCount)
            put("incompleteCount",   result.incompleteCount)
            put("inapplicableCount", result.inapplicableCount)
            put("violations",  serializeViolations(result.rawJson.optJSONArray("violations")  ?: JSONArray()))
            put("incomplete",  serializeViolations(result.rawJson.optJSONArray("incomplete")  ?: JSONArray()))
            put("inapplicable",serializeInapplicable(result.rawJson.optJSONArray("inapplicable") ?: JSONArray()))
        }.toString(2)
    }

    private fun serializeViolations(arr: JSONArray): JSONArray {
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val v = arr.getJSONObject(i)
            val nodes = v.optJSONArray("nodes") ?: JSONArray()
            val affectedHtml = JSONArray()
            val failureSummaries = JSONArray()
            for (j in 0 until nodes.length()) {
                val node = nodes.getJSONObject(j)
                node.optString("html").takeIf { it.isNotBlank() }?.let { affectedHtml.put(it) }
                node.optString("failureSummary").takeIf { it.isNotBlank() }?.let { failureSummaries.put(it) }
            }
            out.put(JSONObject().apply {
                put("id",               v.optString("id"))
                put("impact",           v.optString("impact"))
                put("help",             v.optString("help"))
                put("helpUrl",          v.optString("helpUrl"))
                put("description",      v.optString("description"))
                put("affectedHtml",     affectedHtml)
                put("failureSummaries", failureSummaries)
            })
        }
        return out
    }

    private fun serializeInapplicable(arr: JSONArray): JSONArray {
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val v = arr.getJSONObject(i)
            out.put(JSONObject().apply {
                put("id",          v.optString("id"))
                put("help",        v.optString("help"))
                put("helpUrl",     v.optString("helpUrl"))
                put("description", v.optString("description"))
            })
        }
        return out
    }
}