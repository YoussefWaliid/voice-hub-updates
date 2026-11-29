package com.example.data.remote

import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

class UnconfiguredHostException : IOException("ESP32 IP address is not configured.")

class DynamicBaseUrlInterceptor(
  private val baseUrlProvider: () -> String,
) : Interceptor {

  override fun intercept(chain: Interceptor.Chain): Response {
    val rawUrl = baseUrlProvider().trim()
    if (rawUrl.isEmpty()) throw UnconfiguredHostException()

    val targetBase = rawUrl.toHttpUrlOrNull()
      ?: throw IOException("Invalid ESP32 address: $rawUrl")

    val original = chain.request()
    val newUrl =
      original.url
        .newBuilder()
        .scheme(targetBase.scheme)
        .host(targetBase.host)
        .port(targetBase.port)
        .build()

    val newRequest =
      original
        .newBuilder()
        .url(newUrl)
        .header("Cache-Control", "no-store")
        .build()

    return chain.proceed(newRequest)
  }
}
