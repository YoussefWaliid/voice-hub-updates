package com.example.data.remote

import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@Immutable
data class AppUpdateInfo(
  val versionCode: Int? = null,
  val versionName: String,
  val downloadUrl: String,
  val releaseNotes: String = "",
  val isUpdateAvailable: Boolean,
)

@Immutable
data class UpdateCheckOutcome(
  val info: AppUpdateInfo,
  val etag: String = "",
  val rawJson: String = "",
  val fromCache: Boolean = false,
)

class UpdateRateLimitException(message: String) : IOException(message)

class AppUpdateChecker {

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(8_000L, TimeUnit.MILLISECONDS)
      .readTimeout(12_000L, TimeUnit.MILLISECONDS)
      .followRedirects(true)
      .build()

  suspend fun checkForUpdate(
    rawSourceUrl: String,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
  ): Result<AppUpdateInfo> =
    checkForUpdateWithCache(
      rawSourceUrl = rawSourceUrl,
      currentVersionCode = currentVersionCode,
      currentVersionName = currentVersionName,
    ).map { it.info }

  suspend fun checkForUpdateWithCache(
    rawSourceUrl: String,
    cachedEtag: String = "",
    cachedJson: String = "",
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
  ): Result<UpdateCheckOutcome> =
    withContext(Dispatchers.IO) {
      runCatching {
        val endpoint =
          normalizeUpdateEndpoint(rawSourceUrl)
            ?: throw IllegalArgumentException("Invalid update source URL")

        val reqBuilder =
          Request.Builder()
            .url(endpoint)
            .header("Accept", "application/vnd.github+json, application/json")
            .header("User-Agent", "VoiceHub-Android/$currentVersionName")
            .get()
        if (cachedEtag.isNotBlank() && cachedJson.isNotBlank()) {
          reqBuilder.header("If-None-Match", cachedEtag)
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
          if (resp.code == 304 && cachedJson.isNotBlank()) {
            val info =
              parseUpdateResponse(
                jsonBody = cachedJson,
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName,
              )
            return@use UpdateCheckOutcome(
              info = info,
              etag = resp.header("ETag").orEmpty().ifBlank { cachedEtag },
              rawJson = cachedJson,
              fromCache = true,
            )
          }
          if (resp.code == 403 || resp.code == 429) {
            val remaining = resp.header("X-RateLimit-Remaining")
            val bodyHint = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
            if (resp.code == 429 || remaining == "0" || bodyHint.contains("rate limit", ignoreCase = true)) {
              throw UpdateRateLimitException("GitHub API rate limit exceeded")
            }
          }
          if (!resp.isSuccessful) {
            throw HttpStatusException(resp.code, "HTTP ${resp.code}: ${resp.message}")
          }
          val body = resp.body?.string().orEmpty()
          if (body.isBlank()) {
            throw IOException("Empty update response")
          }
          val info =
            parseUpdateResponse(
              jsonBody = body,
              currentVersionCode = currentVersionCode,
              currentVersionName = currentVersionName,
            )
          UpdateCheckOutcome(
            info = info,
            etag = resp.header("ETag").orEmpty(),
            rawJson = body,
            fromCache = false,
          )
        }
      }
    }

  companion object {
    private val mapAdapter =
      Moshi.Builder()
        .build()
        .adapter<Map<String, Any?>>(
          Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java),
        )

    private val GITHUB_SHORTHAND_REGEX =
      Regex("""^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$""")
    private val GITHUB_REPO_URL_REGEX =
      Regex("""^https?://(?:www\.)?github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git|/releases(?:/latest)?)?/?$""", RegexOption.IGNORE_CASE)

    fun normalizeUpdateEndpoint(rawInput: String): String? {
      val trimmed = rawInput.trim()
      if (trimmed.isEmpty()) return null

      GITHUB_SHORTHAND_REGEX.matchEntire(trimmed)?.let { m ->
        val owner = m.groupValues[1]
        val repo = m.groupValues[2]
        if (!owner.contains('.')) {
          return "https://api.github.com/repos/$owner/$repo/releases/latest"
        }
      }

      GITHUB_REPO_URL_REGEX.matchEntire(trimmed)?.let { m ->
        val owner = m.groupValues[1]
        val repo = m.groupValues[2]
        return "https://api.github.com/repos/$owner/$repo/releases/latest"
      }

      val withScheme =
        when {
          trimmed.startsWith("https://", ignoreCase = true) -> trimmed
          trimmed.startsWith("http://", ignoreCase = true) -> trimmed
          trimmed.startsWith("localhost", ignoreCase = true) ||
            trimmed.firstOrNull()?.isDigit() == true -> "http://$trimmed"
          else -> "https://$trimmed"
        }

      return if (isSafeHttpUrl(withScheme)) withScheme else null
    }

    fun isSafeHttpUrl(url: String): Boolean {
      val trimmed = url.trim()
      return (trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true)) &&
        !trimmed.contains(" ")
    }

    fun compareVersions(remote: String, current: String): Int {
      val rParts = extractNumericParts(remote)
      val cParts = extractNumericParts(current)
      val maxLen = maxOf(rParts.size, cParts.size)
      for (i in 0 until maxLen) {
        val r = rParts.getOrElse(i) { 0 }
        val c = cParts.getOrElse(i) { 0 }
        if (r != c) return r.compareTo(c)
      }
      return 0
    }

    private fun extractNumericParts(version: String): List<Int> {
      val clean = version.trim()
      val firstDigitIdx = clean.indexOfFirst { it.isDigit() }
      if (firstDigitIdx < 0) return emptyList()
      val core = clean.substring(firstDigitIdx).takeWhile { it.isDigit() || it == '.' }
      return core.split('.').mapNotNull { it.toIntOrNull() }
    }

    private fun Map<String, Any?>.optTrimmedString(key: String): String =
      (this[key] as? String)?.trim().orEmpty()

    private fun Map<String, Any?>.optPositiveInt(key: String): Int? =
      when (val v = this[key]) {
        is Number -> v.toInt().takeIf { it > 0 }
        is String -> v.trim().toIntOrNull()?.takeIf { it > 0 }
        else -> null
      }

    fun parseUpdateResponse(
      jsonBody: String,
      currentVersionCode: Int,
      currentVersionName: String,
    ): AppUpdateInfo {
      val obj = mapAdapter.fromJson(jsonBody) ?: throw IOException("Invalid update JSON payload")

      // GitHub Releases payload detection (has tag_name or assets)
      if (obj.containsKey("tag_name") || obj.containsKey("assets")) {
        val tagName = obj.optTrimmedString("tag_name").ifEmpty { obj.optTrimmedString("name") }
        val cleanVersion = tagName.removePrefix("v").removePrefix("V").ifEmpty { currentVersionName }
        val notes = obj.optTrimmedString("body")
        val htmlUrl = obj.optTrimmedString("html_url")

        var apkUrl = ""
        val assets = obj["assets"] as? List<*>
        if (assets != null) {
          for (item in assets) {
            val asset = item as? Map<*, *> ?: continue
            val name = (asset["name"] as? String).orEmpty()
            val dl = (asset["browser_download_url"] as? String)?.trim().orEmpty()
            if (name.endsWith(".apk", ignoreCase = true) && isSafeHttpUrl(dl)) {
              apkUrl = dl
              break
            }
          }
        }
        val finalUrl =
          when {
            apkUrl.isNotEmpty() -> apkUrl
            isSafeHttpUrl(htmlUrl) -> htmlUrl
            else -> throw IOException("No valid download URL in GitHub release")
          }
        val isNewer = compareVersions(tagName, currentVersionName) > 0
        return AppUpdateInfo(
          versionCode = null,
          versionName = cleanVersion,
          downloadUrl = finalUrl,
          releaseNotes = notes,
          isUpdateAvailable = isNewer,
        )
      }

      // Custom update manifest JSON (update.json / version.json)
      val remoteCode =
        obj.optPositiveInt("versionCode") ?: obj.optPositiveInt("version_code")

      val rawName =
        listOf("versionName", "version_name", "version", "tag")
          .firstNotNullOfOrNull { key -> obj.optTrimmedString(key).takeIf { it.isNotEmpty() } }
          ?: remoteCode?.toString()
          ?: throw IOException("Missing version info in update JSON")

      val cleanName = rawName.removePrefix("v").removePrefix("V")
      val rawUrl =
        listOf("downloadUrl", "download_url", "apkUrl", "apk_url", "url", "html_url")
          .firstNotNullOfOrNull { key -> obj.optTrimmedString(key).takeIf { it.isNotEmpty() } }
          ?: throw IOException("Missing download URL in update JSON")

      if (!isSafeHttpUrl(rawUrl)) {
        throw IOException("Unsupported download URL scheme")
      }

      val notes =
        listOf("notes", "releaseNotes", "release_notes", "changelog", "body")
          .firstNotNullOfOrNull { key -> obj.optTrimmedString(key).takeIf { it.isNotEmpty() } }
          .orEmpty()

      val isNewer =
        when {
          remoteCode != null && remoteCode > currentVersionCode -> true
          remoteCode != null && remoteCode < currentVersionCode -> false
          else -> compareVersions(rawName, currentVersionName) > 0
        }

      return AppUpdateInfo(
        versionCode = remoteCode,
        versionName = cleanName,
        downloadUrl = rawUrl,
        releaseNotes = notes,
        isUpdateAvailable = isNewer,
      )
    }
  }
}
