package com.github.optimusgang.accessibility.dto

import java.time.Instant

data class GetProjectResponse(
    val id: String,
    val projectId: String,
    val description: String,
    val name: String,
    val createdAt: Instant
)

