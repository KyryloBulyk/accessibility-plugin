package com.github.optimusgang.accessibility.parser

import com.github.optimusgang.accessibility.dto.HTMLReportSections

interface HTMLParser {
    fun extractSections(html: String): HTMLReportSections
}

