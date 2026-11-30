package com.shnyak.viewpie.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

object TransactionalConfigBridge {
    private val client = OkHttpClient.Builder()
        .callTimeout(180, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun apply(bridgeUrl: String, token: String, yaml: String): String =
        withContext(Dispatchers.IO) {
            val base = bridgeUrl.trim().trimEnd('/')
            val secret = token.trim()
            require(base.isNotBlank()) { "Укажите URL apply bridge" }
            require(secret.isNotBlank()) { "Укажите токен apply bridge" }
            require(yaml.isNotBlank()) { "YAML-конфигурация пуста" }
            require(yaml.toByteArray(Charsets.UTF_8).size <= 1024 * 1024) { "Размер YAML превышает 1 МиБ" }
            val uri = URI(base)
            require(uri.scheme == "http" || uri.scheme == "https") { "URL должен начинаться с http:// или https://" }
            require(uri.host != null && uri.rawQuery == null && uri.rawFragment == null) { "URL должен быть базовым адресом без query/fragment" }
            val loopback = uri.host.equals("localhost", true) || uri.host == "127.0.0.1" || uri.host == "::1"
            require(uri.scheme == "https" || loopback) { "Для удалённого apply bridge требуется HTTPS" }

            val request = Request.Builder()
                .url("$base/apply")
                .header("Authorization", "Bearer $secret")
                .header("Content-Type", "application/yaml")
                .post(yaml.toRequestBody("application/yaml".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                val status = json?.optString("status", "ERROR") ?: "ERROR"
                val output = json?.optString("output")?.takeIf { it.isNotBlank() }
                    ?: json?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: body.ifBlank { "HTTP ${response.code}" }
                if (response.isSuccessful && status == "OK") return@withContext output
                if (status == "ROLLED_BACK") {
                    throw IOException("Viewpie отклонил конфигурацию и восстановил предыдущий YAML. $output")
                }
                throw IOException("Apply bridge вернул $status (HTTP ${response.code}). $output")
            }
        }
}
