package com.opus.piano.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

const val UPDATE_RELEASES_URL = "https://api.github.com/repos/stokonn/Gould/releases?per_page=20"
const val OFFICIAL_RELEASE_PAGE_PREFIX = "https://github.com/stokonn/Gould/releases/tag/"
internal const val MAX_UPDATE_BODY_BYTES = 512 * 1024

data class UpdateHttpResponse(val statusCode: Int, val body: String)
fun interface UpdateHttpTransport {
    suspend fun get(url: String): UpdateHttpResponse
}

class UpdateResponseTooLargeException(message: String) : IOException(message)

/** The only network call used by the checker: one HTTPS GET to the fixed official GitHub API URL. */
class HttpsUpdateTransport : UpdateHttpTransport {
    override suspend fun get(url: String): UpdateHttpResponse = withContext(Dispatchers.IO) {
        require(url == UPDATE_RELEASES_URL) { "Unexpected update endpoint" }
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Gould-Android")
            val status = connection.responseCode
            if (status != 200) return@withContext UpdateHttpResponse(status, "")
            val body = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_UPDATE_BODY_BYTES) throw UpdateResponseTooLargeException("Update response is too large")
                    output.write(buffer, 0, read)
                }
                output.toString(Charsets.UTF_8.name())
            }
            UpdateHttpResponse(status, body)
        } finally {
            connection.disconnect()
        }
    }
}

data class AvailableUpdate(
    val installedVersion: String,
    val releaseTag: String,
    val releaseUrl: String,
)

sealed interface UpdateOutcome {
    data class UpToDate(val installedVersion: String) : UpdateOutcome
    data class Available(val update: AvailableUpdate) : UpdateOutcome
    data object Offline : UpdateOutcome
    data object InvalidInstalledVersion : UpdateOutcome
    data object Error : UpdateOutcome
}

/**
 * Pure release selector. It ignores drafts, validates official release URLs and tags, and returns
 * only a release newer than the installed version under the Gould pre-1.0 pre-release policy.
 */
fun selectUpdate(installed: SemanticVersion, releasesBody: String, installedLabel: String = installed.toString()): UpdateOutcome {
    if (releasesBody.length > MAX_UPDATE_BODY_BYTES) return UpdateOutcome.Error
    val array = try {
        JSONArray(releasesBody)
    } catch (_: Exception) {
        return UpdateOutcome.Error
    }
    val allowPrerelease = installed.isPrerelease || (installed.prerelease.isEmpty() && installed.major == 0)
    data class Candidate(val version: SemanticVersion, val tag: String, val url: String, val prerelease: Boolean)
    val candidates = mutableListOf<Candidate>()
    var nonDraftEntries = 0
    for (index in 0 until array.length()) {
        val row = array.optJSONObject(index) ?: return UpdateOutcome.Error
        if (row.optBoolean("draft", false)) continue
        nonDraftEntries++
        val tag = row.optString("tag_name", "").trim()
        val version = parseSemanticVersion(tag) ?: continue
        val url = row.optString("html_url", "").trim()
        if (!isOfficialReleaseUrl(tag, url)) continue
        val prerelease = row.optBoolean("prerelease", false) || version.isPrerelease
        if (version <= installed) continue
        if (prerelease && !allowPrerelease) continue
        candidates += Candidate(version, tag, url, prerelease)
    }
    if (nonDraftEntries > 0 && candidates.isEmpty()) {
        // No invalid entry may mask a real older release; only report an error when no release
        // in the response was usable at all and none was simply too old.
        val anyUsable = (0 until array.length()).any { index ->
            val row = array.optJSONObject(index) ?: return@any false
            if (row.optBoolean("draft", false)) return@any false
            val tag = row.optString("tag_name", "").trim()
            parseSemanticVersion(tag) != null && isOfficialReleaseUrl(tag, row.optString("html_url", "").trim())
        }
        if (!anyUsable) return UpdateOutcome.Error
    }
    val best = candidates.maxWithOrNull(
        compareBy<Candidate> { it.version }.thenBy { if (it.prerelease) 0 else 1 }
    ) ?: return UpdateOutcome.UpToDate(installedLabel)
    return UpdateOutcome.Available(AvailableUpdate(installedLabel, best.tag, best.url))
}

private fun isOfficialReleaseUrl(tag: String, url: String): Boolean {
    if (tag.isEmpty() || tag.length > 100 || tag.any { !(it.isLetterOrDigit() || it in ".-+_") }) return false
    if (url != OFFICIAL_RELEASE_PAGE_PREFIX + tag) return false
    return try {
        val uri = java.net.URI(url)
        uri.scheme == "https" && uri.host == "github.com" && uri.port == -1 &&
            uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null
    } catch (_: Exception) {
        false
    }
}

class UpdateChecker(
    private val installedVersion: String,
    private val transport: UpdateHttpTransport = HttpsUpdateTransport(),
) {
    suspend fun check(): UpdateOutcome {
        val installed = parseSemanticVersion(installedVersion) ?: return UpdateOutcome.InvalidInstalledVersion
        val response = try {
            transport.get(UPDATE_RELEASES_URL)
        } catch (c: CancellationException) {
            throw c
        } catch (_: UpdateResponseTooLargeException) {
            return UpdateOutcome.Error
        } catch (_: IOException) {
            return UpdateOutcome.Offline
        } catch (_: Exception) {
            return UpdateOutcome.Error
        }
        if (response.statusCode != 200) return UpdateOutcome.Error
        return selectUpdate(installed, response.body, installedVersion)
    }
}
