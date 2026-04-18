package com.github.optimusgang.accessibility.dto

import java.time.Instant

data class HTMLReportCreateRequest(
    val html: String,
    val inapplicable: Int,
    val incomplete: Int,
    val violations: Int,
    val projectId: String,
    val createdAt: Instant
)

