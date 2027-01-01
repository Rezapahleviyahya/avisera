package com.avisera.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest

private const val SIGNED_IN = "avisera.signedIn"
private const val LOGIN_PATH = "/api/v1/auth/login"

/** Single user: everything except login and the health check needs a signed-in session. */
@Component
class AuthFilter : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val path = request.requestURI
        val open = path == LOGIN_PATH || path == "/actuator/health"
        if (open || request.getSession(false)?.getAttribute(SIGNED_IN) == true) {
            chain.doFilter(request, response)
        } else {
            response.status = HttpStatus.UNAUTHORIZED.value()
        }
    }
}

data class LoginRequest(val password: String)

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(@Value("\${avisera.password}") private val password: String) {
    init {
        require(password.length >= 8) { "Set AVISERA_PASSWORD (at least 8 characters) in .env" }
    }

    @PostMapping("/login")
    fun login(@RequestBody body: LoginRequest, request: HttpServletRequest) {
        if (!MessageDigest.isEqual(body.password.toByteArray(), password.toByteArray())) {
            Thread.sleep(1000) // slows down guessing
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong password")
        }
        request.getSession(false)?.invalidate()
        request.getSession(true).setAttribute(SIGNED_IN, true)
    }

    @GetMapping("/me")
    fun me() = mapOf("signedIn" to true)

    @PostMapping("/logout")
    fun logout(request: HttpServletRequest) {
        request.getSession(false)?.invalidate()
    }
}
