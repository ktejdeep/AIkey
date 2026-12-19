package com.aikey.keyboard.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

sealed interface ApiCallResult {
    data class Success(val text: String, val usedLiveSearch: Boolean = false) : ApiCallResult
    data class Error(val code: String, val message: String) : ApiCallResult
}

class AikeyApiClient(
    private val httpClient: OkHttpClient = defaultClient()
) {
    suspend fun generate(
        baseUrl: String,
        idToken: String?,
        appCheckToken: String?,
        prompt: String
    ): ApiCallResult {
        return postJson(baseUrl, "/v1/ai/generate", idToken, appCheckToken) {
            """{"prompt":${jsonQuote(prompt)}}"""
        }
    }

    suspend fun answer(
        baseUrl: String,
        idToken: String?,
        appCheckToken: String?,
        question: String
    ): ApiCallResult {
        return postJson(baseUrl, "/v1/ai/answer", idToken, appCheckToken) {
            """{"question":${jsonQuote(question)}}"""
        }
    }

    suspend fun rewrite(
        baseUrl: String,
        idToken: String?,
        appCheckToken: String?,
        selectedText: String,
        precedingContext: String,
        followingContext: String,
        instruction: String
    ): ApiCallResult {
        return postJson(baseUrl, "/v1/ai/rewrite", idToken, appCheckToken) {
            buildString {
                append('{')
                append("\"selectedText\":").append(jsonQuote(selectedText)).append(',')
                append("\"precedingContext\":").append(jsonQuote(precedingContext)).append(',')
                append("\"followingContext\":").append(jsonQuote(followingContext)).append(',')
                append("\"instruction\":").append(jsonQuote(instruction))
                append('}')
            }
        }
    }

    private suspend fun postJson(
        baseUrl: String,
        path: String,
        idToken: String?,
        appCheckToken: String?,
        jsonBodyProvider: () -> String
    ): ApiCallResult {
        val normalized = baseUrl.trim().trimEnd('/')
        if (normalized.isEmpty()) {
            return ApiCallResult.Error("BACKEND_NOT_CONFIGURED", "Set the HTTPS backend URL in AIKEY Settings.")
        }
        if (!normalized.startsWith("https://")) {
            return ApiCallResult.Error("INSECURE_URL", "Backend URL must use HTTPS.")
        }

        val jsonBody = jsonBodyProvider()

        val requestBuilder = Request.Builder()
            .url("$normalized$path")
            .header("Content-Type", "application/json")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))

        if (!idToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $idToken")
        }
        if (!appCheckToken.isNullOrBlank()) {
            requestBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }

        return withContext(Dispatchers.IO) {
            executeCancellable(httpClient.newCall(requestBuilder.build()))
        }
    }

    private suspend fun executeCancellable(call: Call): ApiCallResult =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }

            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!cont.isActive) return
                    val result = if (e is SocketTimeoutException) {
                        ApiCallResult.Error("TIMEOUT", "Request timed out. Please try again.")
                    } else {
                        ApiCallResult.Error("NETWORK_ERROR", e.message ?: "Network request failed.")
                    }
                    cont.resume(result)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!cont.isActive) return
                        val raw = res.body?.string().orEmpty()
                        if (res.isSuccessful) {
                            val json = runCatching { JSONObject(raw) }.getOrNull()
                            val text = json?.optString("text").orEmpty().trim()
                            val usedLiveSearch = json?.optBoolean("usedLiveSearch", false) ?: false
                            if (text.isNotEmpty()) {
                                cont.resume(ApiCallResult.Success(text = text, usedLiveSearch = usedLiveSearch))
                            } else {
                                cont.resume(ApiCallResult.Error("EMPTY_RESPONSE", "Empty response from backend."))
                            }
                        } else {
                            val json = runCatching { JSONObject(raw) }.getOrNull()
                            val code = json?.optString("error").orEmpty().ifBlank { "HTTP_${res.code}" }
                            val msg = json?.optString("message").orEmpty().ifBlank {
                                "Server returned HTTP ${res.code}"
                            }
                            cont.resume(ApiCallResult.Error(code = code, message = msg))
                        }
                    }
                }
            })
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun jsonQuote(value: String): String {
            val sb = StringBuilder(value.length + 2)
            sb.append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch < ' ') {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
            sb.append('"')
            return sb.toString()
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
