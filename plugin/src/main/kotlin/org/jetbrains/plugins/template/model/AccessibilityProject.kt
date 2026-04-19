package org.jetbrains.plugins.template.model

/**
 * Domain model for a project managed by the plugin.
 */
data class AccessibilityProject(
    val id: String,
    val name: String,
    val description: String
)
