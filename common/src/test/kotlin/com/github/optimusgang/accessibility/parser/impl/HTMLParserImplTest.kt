package com.github.optimusgang.accessibility.parser.impl

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HTMLParserImplTest {
    private val parser = HTMLParserImpl()

    @Test
    fun `extractSections returns violations and incomplete slices`() {
        val html = """
            <!DOCTYPE html><html><body>
            <div class="section"><h2>Violations - 2</h2><p>v-body</p></div>
            <div class="section"><h2>Incomplete Checks - 1</h2><p>i-body</p></div>
            <div class="section"><h2>Inapplicable Rules - 62</h2><p>na-body</p></div>
            </body></html>
        """.trimIndent()

        val result = parser.extractSections(html)

        assertTrue(result.violationsSection!!.startsWith("<h2>Violations - 2"))
        assertFalse(result.violationsSection.contains("<h2>Incomplete Checks - 1</h2>"))

        assertTrue(result.incompleteChecksSection!!.startsWith("<h2>Incomplete Checks - 1"))
        assertFalse(result.incompleteChecksSection.contains("<h2>Inapplicable Rules - 62</h2>"))
    }

    @Test
    fun `extractSections returns violations when incomplete checks are missing`() {
        val html = "<html><body><h2>Violations - 1</h2><p>v-body</p></body></html>"

        val result = parser.extractSections(html)

        assertTrue(result.violationsSection!!.startsWith("<h2>Violations - 1"))
        assertNull(result.incompleteChecksSection)
    }

    @Test
    fun `extractSections returns violations when incomplete section is missing but inapplicable exists`() {
        val html = """
            <html><body>
            <div class="section"><h2>Violations - 3</h2><p>v-body</p></div>
            <div class="section"><h2>Inapplicable Rules - 62</h2><p>na-body</p></div>
            </body></html>
        """.trimIndent()

        val result = parser.extractSections(html)

        assertTrue(result.violationsSection!!.startsWith("<h2>Violations - 3"))
        assertFalse(result.violationsSection.contains("<h2>Inapplicable Rules - 62</h2>"))
        assertNull(result.incompleteChecksSection)
    }
}
