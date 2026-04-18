package com.github.optimusgang.accessibility.parser.impl

import com.github.optimusgang.accessibility.dto.HTMLReportSections
import com.github.optimusgang.accessibility.parser.HTMLParser

class HTMLParserImpl : HTMLParser {
    override fun extractSections(html: String): HTMLReportSections {
        val violationsSection = extractViolationsSection(html)
        val incompleteChecksSection = extractSlice(
            html = html,
            startMarker = INCOMPLETE_MARKER,
            endMarker = INAPPLICABLE_MARKER
        )

        return HTMLReportSections(
            violationsSection = violationsSection,
            incompleteChecksSection = incompleteChecksSection
        )
    }

    private fun extractViolationsSection(html: String): String? {
        val startIndex = html.indexOf(VIOLATIONS_MARKER)
        if (startIndex < 0) {
            return null
        }

        val incompleteIndex = html.indexOf(INCOMPLETE_MARKER, startIndex)
        val inapplicableIndex = html.indexOf(INAPPLICABLE_MARKER, startIndex)
        val nextSectionIndex = listOf(incompleteIndex, inapplicableIndex)
            .filter { it >= 0 }
            .minOrNull()

        if (nextSectionIndex == null) {
            return html.substring(startIndex)
        }

        val endHeaderStart = html.lastIndexOf(HEADER_START_TAG, nextSectionIndex)
        if (endHeaderStart < 0 || endHeaderStart <= startIndex) {
            return null
        }

        return html.substring(startIndex, endHeaderStart)
    }

    private fun extractSlice(html: String, startMarker: String, endMarker: String): String? {
        val startIndex = html.indexOf(startMarker)
        val endMarkerIndex = html.indexOf(endMarker, startIndex.coerceAtLeast(0))

        if (startIndex < 0 || endMarkerIndex < 0 || startIndex >= endMarkerIndex) {
            return null
        }

        val endHeaderStart = html.lastIndexOf(HEADER_START_TAG, endMarkerIndex)
        if (endHeaderStart < 0 || endHeaderStart <= startIndex) {
            return null
        }

        return html.substring(startIndex, endHeaderStart)
    }

    companion object {
        private const val VIOLATIONS_MARKER = "Violations -"
        private const val INCOMPLETE_MARKER = "Incomplete Checks -"
        private const val INAPPLICABLE_MARKER = "Inapplicable Rules -"
        private const val HEADER_START_TAG = "<h2>"
    }
}
