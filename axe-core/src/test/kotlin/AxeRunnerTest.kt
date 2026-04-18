package org.jetbrains.plugins.template.axecore

import kotlin.test.Test

class AxeRunnerTest {

    @Test
    fun `analyze kpi ua and print result`() {
        val result = AxeRunner.analyze("https://kpi.ua/")
        val json = AxeRunner.toJson(result)

        println("=== AxeResult ===")
        println("violations: ${result.violationCount}")
        println("incomplete: ${result.incompleteCount}")
        println("inapplicable: ${result.inapplicableCount}")
        println("=== JSON ===")
        println(json)

        assert(result.violationCount >= 0)
    }
}