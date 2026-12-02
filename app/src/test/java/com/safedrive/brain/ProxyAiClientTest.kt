package com.safedrive.brain

import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * Frontend ↔ backend contract (E2E at the HTTP boundary). The mock answers exactly like
 * backend/src/server.ts (types: backend/src/ai.ts). If you change the protocol, change both sides.
 */
class ProxyAiClientTest {

    private lateinit var server: MockWebServer
    private val mom = message() // SourceApp.WHATSAPP

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun client() = ProxyAiClient(server.url("/ai").toString(), "s3cret")

    @Test fun intentRequestAndResponseMatchTheBackend() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"intent":"reminder","contact":null,"text":"להתקשר לחשמלאי","time":"2026-11-14T08:00","confidence":0.9,"ms":412}"""
            )
        )
        val r = client().intent("תזכיר לי מחר בשמונה", dictation = true)
        assertEquals(IntentResult(Intents.REMINDER, null, "להתקשר לחשמלאי", "2026-11-14T08:00", 0.9), r)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/ai", req.path)
        assertEquals("s3cret", req.getHeader("x-safedrive-secret"))
        val body = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals("intent", body["task"]!!.jsonPrimitive.content)
        assertEquals("תזכיר לי מחר בשמונה", body["input"]!!.jsonPrimitive.content)
        val ctx = body["context"]!!.jsonObject
        assertEquals("dictation", ctx["mode"]!!.jsonPrimitive.content)
        assertTrue(ctx["now"]!!.jsonPrimitive.content.matches(Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}""")))
    }

    // Issue #21: only the driver's words + the question go out; later/no/garbage map safely.
    @Test fun answerSendsOnlyTheUtteranceAndTheQuestion() = runTest {
        for ((wire, expected) in listOf("yes" to OfferAnswer.YES, "later" to OfferAnswer.NO, "no" to OfferAnswer.NO, "send" to OfferAnswer.UNCLEAR)) {
            server.enqueue(MockResponse().setBody("""{"answer":"$wire","ms":400}"""))
            assertEquals(wire, expected, client().answer("נו תקריא כבר", Question.READ))
            val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertEquals("answer", body["task"]!!.jsonPrimitive.content)
            assertEquals("נו תקריא כבר", body["input"]!!.jsonPrimitive.content)
            assertEquals(setOf("question"), body["context"]!!.jsonObject.keys) // nothing about the message
            assertEquals("read", body["context"]!!.jsonObject["question"]!!.jsonPrimitive.content)
        }
    }

    @Test fun draftSendsMessageAsInputAndInstructionInContext() = runTest {
        server.enqueue(MockResponse().setBody("""{"text":"אני מגיע בעוד חצי שעה","ms":800}"""))
        assertEquals("אני מגיע בעוד חצי שעה", client().draftReply(mom, "תגיד לה שבעוד חצי שעה"))

        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("draft", body["task"]!!.jsonPrimitive.content)
        assertEquals(mom.text, body["input"]!!.jsonPrimitive.content)
        val ctx = body["context"]!!.jsonObject
        assertEquals("אמא", ctx["sender"]!!.jsonPrimitive.content)
        assertEquals("whatsapp", ctx["app"]!!.jsonPrimitive.content) // SourceApp enum → protocol string
        assertEquals("תגיד לה שבעוד חצי שעה", ctx["instruction"]!!.jsonPrimitive.content)
        assertEquals(false, ctx["isGroup"]!!.jsonPrimitive.boolean)
    }

    @Test fun backendErrorsBecomeIOException() = runTest {
        for (code in listOf(401, 422, 429, 502)) {
            server.enqueue(MockResponse().setResponseCode(code).setBody("""{"error":"x"}"""))
            try {
                client().summarize(mom)
                fail("expected IOException for $code")
            } catch (e: IOException) {
                assertTrue(e.message!!.contains("$code"))
            }
        }
    }

    @Test(expected = IOException::class)
    fun missingUrlMeansOffline() = runTest {
        ProxyAiClient("", "s").intent("x")
    }

    /** Optional full-stack check against a running backend: SAFEDRIVE_E2E_URL=https://<service>.up.railway.app/ai */
    @Test fun liveBackendIfConfigured() = runTest {
        val url = System.getenv("SAFEDRIVE_E2E_URL")
        assumeTrue("SAFEDRIVE_E2E_URL not set", !url.isNullOrBlank())
        val r = ProxyAiClient(url!!, System.getenv("SAFEDRIVE_SHARED_SECRET").orEmpty()).intent("תקרא לי הודעות")
        assertEquals(Intents.READ_MESSAGES, r.intent)
    }
}
