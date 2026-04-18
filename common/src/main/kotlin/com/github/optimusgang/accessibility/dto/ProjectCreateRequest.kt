package com.github.optimusgang.accessibility.dto

import java.time.LocalDateTime

data class ProjectCreateRequest(
    val projectId: String,
    val name: String,
    val description: String,
    val createdAt: LocalDateTime
)

