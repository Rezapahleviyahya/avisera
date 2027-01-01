package com.avisera.model

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

private val client: HttpClient = HttpClient.newBuilder()
    .version(HttpClient.Version.HTTP_1_1)
    .connectTimeout(Duration.ofSeconds(10))
    .build()

class ModelHttpException(val status: Int, url: String) : RuntimeException("Model server returned HTTP $status for $url")

/** POSTs JSON and emits the response line by line. */
fun postForLines(url: String, body: String, headers: Map<String, String> = emptyMap()): Flow<String> = flow {
    val request = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofMinutes(5)) // a local model may need a while to load
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
    headers.forEach { (name, value) -> request.header(name, value) }
    val response = client.send(request.build(), HttpResponse.BodyHandlers.ofLines())
    response.body().use { lines ->
        if (response.statusCode() != 200) throw ModelHttpException(response.statusCode(), url)
        for (line in lines.iterator()) emit(line)
    }
}.flowOn(Dispatchers.IO)
