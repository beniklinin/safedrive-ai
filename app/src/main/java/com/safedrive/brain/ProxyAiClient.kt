package com.safedrive.brain

import com.safedrive.contract.IncomingMessage
import java.io.IOException
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Calls our proxy (backend/, deployed on Railway): POST {url} with {task, input, context}.
 * No API key in the app: only the proxy URL and a shared secret.
 */
class ProxyAiClient(
    private val url: String,
    private val secret: String,
    private val driverGender: String = "male",
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS) // a driver won't wait longer; the engine says "רגע..." after 3 s
        .build(),
) : AiClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    override suspend fun intent(utterance: String, dictation: Boolean): IntentResult {
        val res = post("intent", utterance, buildJsonObject {
            put("mode", if (dictation) "dictation" else "command")
            put("now", LocalDateTime.now().withSecond(0).withNano(0).toString())
        })
        return json.decodeFromJsonElement(IntentResult.serializer(), res)
    }

    override suspend fun draftReply(msg: IncomingMessage, instruction: String): String =
        post("draft", msg.text, buildJsonObject {
            put("sender", msg.sender)
            put("app", msg.app.name.lowercase()) // SourceApp.WHATSAPP → "whatsapp"
            put("isGroup", msg.isGroup)
            put("instruction", instruction)
            put("driverGender", driverGender)
        }).text()

    override suspend fun summarize(msg: IncomingMessage): String =
        post("summarize", msg.text, buildJsonObject {
            put("sender", msg.sender)
            put("isGroup", msg.isGroup)
        }).text()

    /** ~3 s budget (issue #21): a slow answer is worth less than asking the driver again. */
    private val answerHttp: OkHttpClient by lazy { http.newBuilder().callTimeout(ANSWER_TIMEOUT_S, TimeUnit.SECONDS).build() }

    override suspend fun answer(utterance: String, question: Question): OfferAnswer {
        val res = post("answer", utterance, buildJsonObject { put("question", question.wire) }, answerHttp)
        return OfferAnswer.fromWire(res["answer"]?.jsonPrimitive?.contentOrNull)
    }

    private fun JsonObject.text(): String =
        this["text"]?.jsonPrimitive?.contentOrNull ?: throw IOException("proxy response has no text")

    private suspend fun post(task: String, input: String, context: JsonObject, client: OkHttpClient = http): JsonObject =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) throw IOException("safedrive.proxyUrl not configured")
            val body = buildJsonObject {
                put("task", task)
                put("input", input)
                put("context", context)
            }.toString().toRequestBody(jsonType)

            val request = Request.Builder()
                .url(url)
                .post(body)
                .header("x-safedrive-secret", secret)
                .build()

            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("proxy ${resp.code}") // no body: errors end up in the log
                json.parseToJsonElement(text).jsonObject
            }
        }

    private companion object {
        const val ANSWER_TIMEOUT_S = 3L
    }
}
