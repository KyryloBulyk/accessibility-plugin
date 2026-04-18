package com.github.optimusgang.accessibility.dto

data class HTMLReport(
    val htmlValue: String,
    val inapplicableCount: Int,
    val incompleteCount: Int,
    val violations: Int
)

