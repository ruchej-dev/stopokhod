package com.stopokhod.app.core.data.update

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Installed app version: semantic name for display/comparison plus the monotonic store code. */
data class AppVersion(
    val name: String,
    val code: Long,
) {
    /** Locale-independent display value, e.g. `1.2.0 (3)`. */
    val display: String get() = "$name ($code)"
}

/** Result of a successful update check against GitHub Releases. */
data class UpdateCheckResult(
    val currentVersion: String,
    val latestVersion: String,
    val releaseUrl: String,
    val updateAvailable: Boolean,
)

/**
 * In-app update check (docs/RELEASING.md).
 *
 * The app has no servers of its own; updates are published as GitHub Releases and this interface
 * isolates the network call so the settings screen can be tested without the internet.
 */
interface UpdateChecker {
    /** Installed version; reads PackageManager off the main thread. */
    suspend fun appVersion(): AppVersion

    /** Checks the latest GitHub release; returns a failure instead of throwing on the UI path. */
    suspend fun checkForUpdates(): Result<UpdateCheckResult>
}

internal const val GITHUB_REPOSITORY = "ruchej-dev/stopokhod"
internal const val GITHUB_RELEASES_PAGE = "https://github.com/$GITHUB_REPOSITORY/releases"
private const val LATEST_RELEASE_URL = "https://api.github.com/repos/$GITHUB_REPOSITORY/releases/latest"
private const val TAG = "UpdateChecker"
private const val UNKNOWN_VERSION = "?"
private const val TIMEOUT_MS = 10_000
private const val USER_AGENT_PREFIX = "Stopokhod/"

/** GitHub release metadata extracted from the API response. */
internal data class ReleaseInfo(
    val tag: String,
    val url: String,
)

/**
 * [UpdateChecker] over the public GitHub Releases API.
 *
 * Only called when the user explicitly taps "Check for updates"; the request carries no personal
 * data, only a User-Agent with the app version as GitHub requires.
 */
internal class GitHubUpdateChecker(
    private val currentVersion: () -> AppVersion,
    private val fetchReleaseJson: (String) -> String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : UpdateChecker {
    override suspend fun appVersion(): AppVersion = withContext(ioDispatcher) { currentVersion() }

    override suspend fun checkForUpdates(): Result<UpdateCheckResult> =
        try {
            val result =
                withContext(ioDispatcher) {
                    val current = currentVersion()
                    val release = parseRelease(fetchReleaseJson(current.name))
                    UpdateCheckResult(
                        currentVersion = current.name,
                        latestVersion = release.tag,
                        releaseUrl = release.url,
                        updateAvailable = isNewerVersion(release.tag, current.name),
                    )
                }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.e(TAG, "Cannot check for updates", e)
            Result.failure(e)
        } catch (e: JSONException) {
            Log.e(TAG, "Cannot parse the GitHub release response", e)
            Result.failure(e)
        }

    private companion object {
        const val TAG = "GitHubUpdateChecker"
    }
}

/** Parses `tag_name` and `html_url` from the GitHub `releases/latest` JSON response. */
internal fun parseRelease(json: String): ReleaseInfo {
    val root = JSONObject(json)
    val tag =
        root
            .optString("tag_name")
            .trim()
            .removePrefix("v")
            .removePrefix("V")
    val url = root.optString("html_url").trim()
    if (tag.isEmpty() || url.isEmpty()) {
        throw IOException("GitHub release response is missing tag_name or html_url")
    }
    return ReleaseInfo(tag = tag, url = url)
}

/** Compares dotted numeric versions; suffixes such as `-beta1` are ignored. */
internal fun isNewerVersion(
    latest: String,
    current: String,
): Boolean {
    val latestParts = parseVersion(latest) ?: return false
    val currentParts = parseVersion(current) ?: return false
    val size = maxOf(latestParts.size, currentParts.size)
    for (index in 0 until size) {
        val left = latestParts.getOrElse(index) { 0 }
        val right = currentParts.getOrElse(index) { 0 }
        if (left != right) return left > right
    }
    return false
}

private fun parseVersion(raw: String): List<Int>? {
    val parts =
        raw
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .split('.')
    if (parts.any { it.isEmpty() }) return null
    return parts.map { part -> part.toIntOrNull() ?: return null }
}

/** Reads the installed version from PackageManager; never throws at the UI boundary. */
internal fun readInstalledVersion(context: Context): AppVersion =
    try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        AppVersion(
            name = info.versionName ?: UNKNOWN_VERSION,
            code = PackageInfoCompat.getLongVersionCode(info),
        )
    } catch (e: PackageManager.NameNotFoundException) {
        Log.w(TAG, "Cannot read the installed app version", e)
        AppVersion(name = UNKNOWN_VERSION, code = 0L)
    }

/** Blocking HTTPS request; runs on the IO dispatcher through [GitHubUpdateChecker]. */
internal fun fetchLatestReleaseJson(currentVersion: String): String {
    val connection = URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", USER_AGENT_PREFIX + currentVersion)
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            throw IOException("GitHub API returned HTTP $code")
        }
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
