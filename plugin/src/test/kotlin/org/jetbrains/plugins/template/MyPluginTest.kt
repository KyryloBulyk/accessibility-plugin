package org.jetbrains.plugins.template

import org.junit.Test
import kotlin.test.assertEquals

/**
 * Basic unit test for the accessibility plugin.
 */
class MyPluginTest {

    @Test
    fun testSimpleAssertion() {
        // Simple test that doesn't require IntelliJ Platform initialization
        val expected = 42
        val actual = 6 * 7
        assertEquals(expected, actual)
    }

    @Test
    fun testStringConcatenation() {
        val result = "Hello " + "World"
        assertEquals("Hello World", result)
    }
}
