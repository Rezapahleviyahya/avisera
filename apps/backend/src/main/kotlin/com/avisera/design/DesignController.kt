package com.avisera.design

import com.avisera.project.ProjectFiles
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

private const val IMAGE = "data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+"

data class NewDesign(
    @field:NotBlank @field:Size(max = 60) val name: String,
    @field:NotBlank @field:Size(max = 2_000) val request: String,
    @field:Size(max = 6_000_000) @field:Pattern(regexp = IMAGE) val image: String? = null,
)

data class Revision(
    val baseVersionId: Long,
    @field:NotBlank @field:Size(max = 2_000) val request: String,
    @field:Size(max = 6_000_000) @field:Pattern(regexp = IMAGE) val image: String? = null,
)

data class Export(
    val project: String,
    // Letters, digits, "-" and "_" only, so the name cannot become a path.
    @field:Pattern(regexp = "[A-Za-z0-9_-]{1,60}") val name: String,
    val overwrite: Boolean = false,
)

@RestController
@RequestMapping("/api/v1/designs")
class DesignController(private val service: DesignService, private val projects: ProjectFiles) {
    @GetMapping
    fun list() = service.list()

    @GetMapping("/unity-projects")
    fun unityProjects() = projects.projects().filter { projects.unityProject(it) != null }

    @PostMapping
    fun create(@Valid @RequestBody body: NewDesign) = mapOf("id" to service.create(body.name, body.request, body.image))

    @PostMapping("/{id}/versions")
    fun revise(@PathVariable id: Long, @Valid @RequestBody body: Revision) =
        mapOf("id" to service.revise(id, body.baseVersionId, body.request, body.image))

    @PostMapping("/versions/{id}/run")
    fun run(@PathVariable id: Long) = service.run(id)

    @GetMapping("/versions/{id}/preview", produces = [MediaType.IMAGE_PNG_VALUE])
    fun preview(@PathVariable id: Long) = service.preview(id)

    @PostMapping("/versions/{id}/export")
    fun export(@PathVariable id: Long, @Valid @RequestBody body: Export) =
        mapOf("path" to service.export(id, body.project, body.name, body.overwrite))

    @DeleteMapping("/{id}")
    fun delete(@PathVariable id: Long) = service.delete(id)
}
