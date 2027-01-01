package com.avisera.project

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class ProjectController(private val files: ProjectFiles) {
    @GetMapping("/api/v1/projects")
    fun projects() = files.projects()
}
