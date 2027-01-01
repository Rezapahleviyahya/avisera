package com.avisera

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.net.CookieManager
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertContains
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "avisera.password=test-password",
        "avisera.model.default-provider=ollama",
        "avisera.model.ollama.models=local-model",
        "avisera.model.cloud.gemini.api-key=test-key",
        "avisera.model.cloud.gemini.models=model-a,model-b",
        "avisera.model.cloud.deepseek.api-key=",
        "avisera.model.cloud.claude.api-key=",
        "avisera.model.cloud.openai.api-key=",
    ],
)
class ChatFlowTests(@Autowired val jdbc: JdbcTemplate) {
    @LocalServerPort
    var port = 0

    private val client: HttpClient = HttpClient.newBuilder().cookieHandler(CookieManager()).build()

    private fun login(password: String) = client.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/api/v1/auth/login"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("""{"password":"$password"}""")).build(),
        HttpResponse.BodyHandlers.discarding(),
    ).statusCode()

    @BeforeEach
    fun signIn() {
        assertEquals(200, login("test-password"))
    }

    private fun post(body: String): HttpResponse<String> = client.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/api/v1/chat"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
        HttpResponse.BodyHandlers.ofString(),
    )

    private fun stored() = jdbc.queryForList("select role || ':' || content from messages order by id", String::class.java)

    @Test
    fun `streams a reply, saves it, and does not save a truncated one`() {
        jdbc.execute("delete from conversations")
        reply = """{"message":{"content":"Hel"},"done":false}
{"message":{"content":"lo"},"done":true}
"""
        val ok = post("""{"message":"Hi"}""")
        assertEquals(200, ok.statusCode())
        assertContains(ok.body(), "Hel")
        assertContains(ok.body(), "event:done")
        assertEquals(listOf("USER:Hi", "ASSISTANT:Hello"), stored())

        reply = """{"message":{"content":"par"},"done":false}
"""
        assertContains(post("""{"message":"Again"}""").body(), "event:error")
        assertEquals(listOf("USER:Hi", "ASSISTANT:Hello", "USER:Again"), stored())

        assertEquals(400, post("""{"message":" "}""").statusCode())
        assertEquals(400, post("""{"message":"x","provider":"nope"}""").statusCode())
        assertEquals(400, post("""{"message":"x","provider":"gemini","model":"unlisted"}""").statusCode())
        assertEquals(400, post("""{"message":"x","provider":"deepseek"}""").statusCode())
        assertEquals(404, post("""{"message":"x","conversationId":"00000000-0000-0000-0000-000000000000"}""").statusCode())
    }

    @Test
    fun `sends the chosen cloud model and key, and accepts finish_reason as the end`() {
        reply = """data: {"choices":[{"delta":{"content":"Cloud"},"finish_reason":null}]}

data: {"choices":[{"delta":{},"finish_reason":"stop"}]}

"""
        val response = post("""{"message":"Hi","provider":"gemini","model":"model-b"}""")
        assertContains(response.body(), "Cloud")
        assertContains(response.body(), "event:done")
        assertEquals("Bearer test-key", authorization)
        assertContains(requestBody, "\"model\":\"model-b\"")
    }

    @Test
    fun `remembers on command across chats and keeps local memories away from cloud models`() {
        jdbc.execute("delete from memories")
        reply = """data: {"choices":[{"delta":{"content":"ok"},"finish_reason":"stop"}]}

"""
        val cloud = ""","provider":"gemini"}"""

        requestBody = ""
        assertContains(post("""{"message":"/remember I use Unity 6"}""").body(), "Saved to memory")
        post("""{"message":"/remember-local my salary is secret"}""")
        assertContains(post("""{"message":"/remembr-local typo"$cloud""").body(), "Unknown command")
        assertEquals("", requestBody)

        val first = post("""{"message":"The game is a hex autobattler"$cloud""").body()
        assertContains(requestBody, "I use Unity 6")
        assertEquals(false, "salary" in requestBody)

        val id = Regex("[0-9a-f-]{36}").find(first)!!.value
        post("""{"message":"/remember","conversationId":"$id"}""")
        post("""{"message":"/remember","conversationId":"$id"}""")
        assertEquals(3, jdbc.queryForObject("select count(*) from memories", Int::class.java))

        post("""{"message":"What do you know?"$cloud""")
        assertContains(requestBody, "hex autobattler")

        reply = """{"message":{"content":"ok"},"done":true}
"""
        post("""{"message":"And locally?"}""")
        assertContains(requestBody, "salary")
        jdbc.execute("delete from memories")
    }

    @Test
    fun `deletes a chat with its messages but keeps memory saved from it`() {
        jdbc.execute("delete from memories")
        reply = """{"message":{"content":"ok"},"done":true}
"""
        val id = Regex("[0-9a-f-]{36}").find(post("""{"message":"Delete me"}""").body())!!.value
        post("""{"message":"/remember","conversationId":"$id"}""")
        fun delete() = client.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/api/v1/conversations/$id")).DELETE().build(),
            HttpResponse.BodyHandlers.discarding(),
        ).statusCode()

        assertEquals(200, delete())
        assertEquals(0, jdbc.queryForObject("select count(*) from messages where conversation_id = '$id'", Int::class.java))
        assertEquals(1, jdbc.queryForObject("select count(*) from memories", Int::class.java))
        assertEquals(404, delete())
        jdbc.execute("delete from memories")
    }

    private fun call(method: String, path: String, body: String? = null) = api(method, "/finance$path", body)

    private fun api(method: String, path: String, body: String? = null): HttpResponse<String> =
        client.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/api/v1$path"))
                .header("Content-Type", "application/json")
                .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    @Test
    fun `money commands only propose, stay local, and totals come from the database`() {
        jdbc.execute("delete from conversations")
        reply = """{"message":{"content":"{\"kind\":\"expense\",\"amount\":\"35k\",\"category\":\"FOOD\",\"date\":\"today\"}"},"done":true}
"""
        val proposal = post("""{"message":"/money lunch 35k","provider":"gemini"}""").body()
        assertContains(proposal, "event:proposal")
        assertContains(proposal, "35000")
        assertContains(requestBody, "local-model")
        assertEquals(emptyList(), stored())
        assertEquals(0, jdbc.queryForObject("select count(*) from transactions", Int::class.java))

        // An amount that is not in the input is refused.
        assertContains(post("""{"message":"/money lunch"}""").body(), "could not read")
        requestBody = ""
        assertContains(post("""{"message":"/mony lunch 35k","provider":"gemini"}""").body(), "Unknown command")
        assertEquals("", requestBody)

        assertEquals(200, call("POST", "/accounts", """{"name":"Bank","openingBalance":100000}""").statusCode())
        assertEquals(409, call("POST", "/accounts", """{"name":"bank"}""").statusCode())
        val cash = jdbc.queryForObject("select id from financial_accounts where name='Cash'", Long::class.java)
        val bank = jdbc.queryForObject("select id from financial_accounts where name='Bank'", Long::class.java)
        fun add(type: String, amount: Int, category: String, from: Long?, to: Long? = null) = call(
            "POST", "/transactions",
            """{"type":"$type","amount":$amount,"category":"$category","description":"x","accountId":$from,"toAccountId":$to,"date":"2027-01-05"}""",
        ).statusCode()
        assertEquals(200, add("INCOME", 500000, "SALARY", bank))
        assertEquals(200, add("TRANSFER", 200000, "TRANSFER", bank, cash))
        assertEquals(200, add("EXPENSE", 35000, "FOOD", cash))
        assertEquals(400, add("EXPENSE", 35000, "SALARY", cash))
        assertEquals(400, add("TRANSFER", 1, "TRANSFER", cash, cash))
        assertEquals(400, add("EXPENSE", -5, "FOOD", cash))
        assertEquals(200, call("PUT", "/budgets/FOOD", """{"monthlyLimit":1000000}""").statusCode())

        val summary = call("GET", "/summary?month=2027-01").body()
        assertContains(summary, "\"income\":500000")
        assertContains(summary, "\"expense\":35000")
        assertContains(summary, "{\"category\":\"FOOD\",\"spent\":35000,\"limit\":1000000}")
        assertContains(summary, "\"name\":\"Cash\",\"balance\":165000")
        assertContains(summary, "\"name\":\"Bank\",\"balance\":400000")
        assertContains(call("GET", "/summary?month=2026-12").body(), "\"expense\":0")
    }

    @Test
    fun `saves notes directly and only proposes events`() {
        jdbc.execute("delete from conversations")
        requestBody = ""
        assertContains(post("""{"message":"/note Tank idea","provider":"gemini"}""").body(), "Saved to Notes")
        assertEquals("", requestBody)
        val id = jdbc.queryForObject("select id from notes", Long::class.java)
        assertEquals(200, api("PUT", "/notes/$id", """{"content":"Tank idea v2"}""").statusCode())
        assertContains(api("GET", "/notes").body(), "Tank idea v2")
        assertEquals(400, api("POST", "/notes", """{"content":" "}""").statusCode())
        assertEquals(200, api("DELETE", "/notes/$id").statusCode())
        assertEquals(404, api("PUT", "/notes/$id", """{"content":"x"}""").statusCode())

        reply = """{"message":{"content":"{\"title\":\"Study AWS\",\"date\":\"2027-01-02\",\"time\":\"20:00\"}"},"done":true}
"""
        val proposal = post("""{"message":"/schedule study AWS tomorrow 8pm","provider":"gemini"}""").body()
        assertContains(proposal, "event:eventProposal")
        assertContains(proposal, "\"time\":\"20:00\"")
        assertEquals(0, jdbc.queryForObject("select count(*) from calendar_events", Int::class.java))
        assertEquals(emptyList(), stored())

        assertEquals(200, api("POST", "/events", """{"title":"Study AWS","date":"2027-01-02","time":"20:00"}""").statusCode())
        assertContains(api("GET", "/events?month=2027-01").body(), "\"date\":\"2027-01-02\",\"time\":\"20:00\"")
        val event = jdbc.queryForObject("select id from calendar_events", Long::class.java)
        assertEquals(200, api("PUT", "/events/$event", """{"title":"All day","date":"2027-02-01","time":null}""").statusCode())
        assertContains(api("GET", "/events?month=2027-02").body(), "\"time\":null")
        assertEquals(200, api("DELETE", "/events/$event").statusCode())
    }

    @Test
    fun `shows note reminders on the calendar, keeps one journal per day, and enhances locally by default`() {
        jdbc.execute("delete from notes")
        val journal = """{"content":"Journal\nGood day","journalDate":"2027-03-01","remindDate":"2027-03-05","remindTime":"09:00"}"""
        assertEquals(200, api("POST", "/notes", journal).statusCode())
        assertEquals(409, api("POST", "/notes", journal).statusCode())
        assertEquals(400, api("POST", "/notes", """{"content":"x","remindTime":"09:00"}""").statusCode())
        val id = jdbc.queryForObject("select id from notes", Long::class.java)
        val month = api("GET", "/events?month=2027-03").body()
        assertContains(month, "\"title\":\"Journal\",\"date\":\"2027-03-05\",\"time\":\"09:00\"")
        assertContains(month, "\"noteId\":$id")
        assertEquals(200, api("PUT", "/notes/$id", """{"content":"Journal"}""").statusCode())
        assertEquals(false, "2027-03-05" in api("GET", "/events?month=2027-03").body())

        assertEquals(200, api("POST", "/events", """{"title":"t","date":"2027-03-02","description":"bring laptop"}""").statusCode())
        assertContains(api("GET", "/events?month=2027-03").body(), "bring laptop")
        jdbc.execute("delete from calendar_events")
        jdbc.execute("delete from notes")

        reply = """{"message":{"content":"Better text."},"done":true}
"""
        assertContains(api("POST", "/enhance", """{"text":"bad txt"}""").body(), "Better text.")
        assertContains(requestBody, "local-model")
        assertEquals(400, api("POST", "/enhance", """{"text":"${"a".repeat(12_001)}"}""").statusCode())
    }

    @Test
    fun `requires login for the api`() {
        val anonymous = HttpClient.newHttpClient()
        listOf("/api/v1/conversations", "/api/v1/projects", "/api/v1/notes", "/api/v1/auth/me").forEach {
            val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$it")).build()
            assertEquals(401, anonymous.send(request, HttpResponse.BodyHandlers.discarding()).statusCode(), it)
        }
        assertEquals(401, login("wrong-password"))
    }

    @Test
    fun `repeats events and edits the whole series`() {
        jdbc.execute("delete from calendar_events")
        val series = """{"title":"Standup","date":"2027-03-01","time":"09:00","repeat":"WEEKLY","repeatDays":[1,3],"repeatUntil":"2027-03-17"}"""
        assertEquals(200, api("POST", "/events", series).statusCode())
        fun dates(month: String) = Regex("\"date\":\"([0-9-]+)\"").findAll(api("GET", "/events?month=$month").body())
            .map { it.groupValues[1] }.toList()
        assertEquals(listOf("01", "03", "08", "10", "15", "17").map { "2027-03-$it" }, dates("2027-03"))
        assertEquals(emptyList(), dates("2027-04"))

        val id = jdbc.queryForObject("select id from calendar_events", Long::class.java)
        assertEquals(200, api("PUT", "/events/$id", """{"title":"Rent","date":"2027-03-05","repeat":"MONTHLY"}""").statusCode())
        assertEquals(listOf("2027-05-05"), dates("2027-05"))
        assertEquals(400, api("PUT", "/events/$id", """{"title":"x","date":"2027-03-05","repeat":"WEEKLY","repeatDays":[8]}""").statusCode())
        assertEquals(400, api("PUT", "/events/$id", """{"title":"x","date":"2027-03-05","repeat":"DAILY","repeatUntil":"2027-03-01"}""").statusCode())
        assertEquals(200, api("DELETE", "/events/$id").statusCode())
        assertEquals(emptyList(), dates("2027-05"))
    }

    companion object {
        @Volatile
        var reply = ""

        @Volatile
        var authorization: String? = null

        @Volatile
        var requestBody = ""

        // Left running for the JVM's lifetime because Spring caches the test context.
        private val fakeServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                authorization = exchange.requestHeaders.getFirst("Authorization")
                requestBody = exchange.requestBody.readAllBytes().decodeToString()
                val bytes = reply.toByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }

        @JvmStatic
        @DynamicPropertySource
        fun fakeServers(registry: DynamicPropertyRegistry) {
            registry.add("avisera.model.ollama.base-url") { "http://127.0.0.1:${fakeServer.address.port}" }
            registry.add("avisera.model.cloud.gemini.base-url") { "http://127.0.0.1:${fakeServer.address.port}" }
        }
    }
}
