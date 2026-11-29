package com.mlw.serieustracker.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    class StatusException(val code: Int, val path: String, val body: String) : IOException("HTTP $code for $path")

    /** A response that was read completely: status code, body and a way to look up headers (case does not matter). */
    class Reply(val code: Int, val path: String, val body: String, val header: (String) -> String?) {
        val isSuccessful: Boolean get() = code in 200..299

        /** The body, or a [StatusException] if the request failed. */
        fun text(): String = if (isSuccessful) body else throw StatusException(code, path, body.take(200))
    }

    suspend fun send(request: Request, http: OkHttpClient = client): Reply = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { response ->
            val headers = response.headers
            Reply(response.code, request.url.encodedPath, response.body?.string().orEmpty()) { headers[it] }
        }
    }

    suspend fun text(request: Request, http: OkHttpClient = client): String = send(request, http).text()
}
