package com.shnyak.viewpie.data

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiFactory {
    fun create(host: String, port: Int, token: String = ""): ViewpieApi {
        val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        require(cleanHost.isNotBlank()) { "Укажите IP или имя хоста" }
        require(port in 1..65535) { "Некорректный порт" }
        val auth = Interceptor { chain ->
            val request = chain.request().newBuilder().apply {
                if (token.isNotBlank()) header("Authorization", "Bearer $token")
                header("Accept", "application/json")
            }.build()
            chain.proceed(request)
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(auth)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl("http://$cleanHost:$port/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build().create(ViewpieApi::class.java)
    }
}
