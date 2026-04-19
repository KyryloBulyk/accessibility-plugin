package com.github.optimusgang.accessibility.repository.impl

import com.github.optimusgang.accessibility.dto.GetProjectResponse
import com.github.optimusgang.accessibility.dto.HTMLReportCreateRequest
import com.github.optimusgang.accessibility.dto.ProjectCreateRequest
import com.github.optimusgang.accessibility.repository.ProjectRepository
import com.mongodb.client.MongoClient
import com.mongodb.client.MongoClients
import org.bson.Document
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Date

class MongoProjectRepository(
    connectionString: String = "mongodb+srv://user1:user1@cluster0.msdpad0.mongodb.net",
    databaseName: String = "analysis",
    projectCollectionName: String = "registered-projects",
    htmlReportCollectionName: String = "project-reports",
    mongoClient: MongoClient = MongoClients.create(connectionString)
) : ProjectRepository {

    private val database = mongoClient.getDatabase(databaseName)
    private val projects = database.getCollection(projectCollectionName)
    private val htmlReports = database.getCollection(htmlReportCollectionName)

    override fun saveProject(request: ProjectCreateRequest) {
        val document = Document()
            .append("projectId",   request.projectId)
            .append("name",        request.name)
            .append("description", request.description)
            .append("createdAt",   request.createdAt.toDateUtc())
            .append("_class",      "com.telekom.backend.model.dao.Project") // ← додати
        projects.insertOne(document)
    }

    override fun getProjects(): List<GetProjectResponse> {
        return projects.find().map { document ->
            GetProjectResponse(
                id = document.getObjectId("_id").toHexString(),
                projectId = document.getString("projectId") ?: "",
                description = document.getString("description") ?: "",
                name = document.getString("name") ?: "",
                createdAt = document.getDate("createdAt")?.toInstant() ?: Instant.EPOCH
            )
        }.toList()
    }

    override fun saveHTMLReport(request: HTMLReportCreateRequest) {
        val document = Document()
            .append("html", request.html)
            .append("inapplicable", request.inapplicable)
            .append("incomplete", request.incomplete)
            .append("violations", request.violations)
            .append("projectId", request.projectId)
            .append("createdAt", Date.from(request.createdAt))

        htmlReports.insertOne(document)
    }

    private fun LocalDateTime.toDateUtc(): Date =
        Date.from(this.toInstant(ZoneOffset.UTC))
}
