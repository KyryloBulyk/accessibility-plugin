package org.jetbrains.plugins.template.axecore

import kotlin.test.Test

class AxeRunnerTest {

    @Test
    fun `analyze kpi ua and print result`() {
        val result = AxeRunner.analyze(
            url       = "https://kpi.ua/",
            projectId = "kpiweb"
        )
        val json = AxeRunner.toJson(result)

        println("=== AxeResult ===")
        println("projectId:    ${result.projectId}")
        println("violations:   ${result.violationCount}")
        println("incomplete:   ${result.incompleteCount}")
        println("inapplicable: ${result.inapplicableCount}")
        println("=== JSON ===")
        println(json)

        assert(result.violationCount >= 0)
    }
}