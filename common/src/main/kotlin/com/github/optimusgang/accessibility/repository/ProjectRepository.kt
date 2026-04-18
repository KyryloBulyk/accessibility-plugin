package com.github.optimusgang.accessibility.repository

import com.github.optimusgang.accessibility.dto.GetProjectResponse
import com.github.optimusgang.accessibility.dto.HTMLReportCreateRequest
import com.github.optimusgang.accessibility.dto.ProjectCreateRequest

interface ProjectRepository {
    fun saveProject(request: ProjectCreateRequest)
    fun getProjects(): List<GetProjectResponse>
    fun saveHTMLReport(request: HTMLReportCreateRequest)
}

