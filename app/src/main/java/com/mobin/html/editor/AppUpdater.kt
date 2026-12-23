package com.mobin.html.editor

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

private const val UPDATE_APP_NAME = "HTML Editor"

internal data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Long?,
    val packageName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val sha256: String
)

internal object AppUpdateClient {
    private const val REPOSITORY = "Mobinshr/HTML-Editor"
    private const val RELEASE_API = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest"
    private const val DOWNLOAD_PREFIX = "https://github.com/" + REPOSITORY + "/releases/download/"

    suspend fun checkForUpdate(context: Context): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", UPDATE_APP_NAME.replace(" ", "-") + "-Android-Updater")
        }

        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IOException(context.getString(R.string.update_http_error, responseCode))
            }

            val release = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val body = release.optString("body", "")
            val versionName = capture(body, Regex("""(?m)^\s*(?:[-*]\s*)?(?:\*\*)?App version:(?:\*\*)?\s*(\S+)\s*$"""))
                ?: throw IOException(context.getString(R.string.update_version_missing))
            val packageName = capture(body, Regex("""(?m)^\s*(?:[-*]\s*)?(?:\*\*)?Package:(?:\*\*)?\s*(\S+)\s*$"""))
                ?: throw IOException(context.getString(R.string.update_package_missing))

            if (packageName != context.packageName) {
                throw SecurityException(context.getString(R.string.update_wrong_package))
            }

            val remoteVersionCode = capture(body, Regex("""(?m)^\s*(?:[-*]\s*)?(?:\*\*)?Version code:(?:\*\*)?\s*(\d+)\s*$"""))
                ?.toLongOrNull()

            val assets = release.optJSONArray("assets") ?: throw IOException(context.getString(R.string.update_asset_missing))
            var apkAsset: JSONObject? = null
            for (index in 0 until assets.length()) {
                val item = assets.optJSONObject(index) ?: continue
                if (item.optString("name") == "app-release.apk") {
                    apkAsset = item
                    break
                }
            }
            val asset = apkAsset ?: throw IOException(context.getString(R.string.update_apk_missing))
            val downloadUrl = asset.optString("browser_download_url")
            if (!downloadUrl.startsWith(DOWNLOAD_PREFIX)) {
                throw SecurityException(context.getString(R.string.update_bad_url))
            }

            val sha256 = asset.optString("digest").removePrefix("sha256:").lowercase(Locale.US)
            if (!sha256.matches(Regex("[a-f0-9]{64}"))) {
                throw IOException(context.getString(R.string.update_digest_missing))
            }

            @Suppress("DEPRECATION")
            val installed = context.packageManager.getPackageInfo(context.packageName, 0)
            val installedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                installed.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                installed.versionCode.toLong()
            }
            val isNewer = if (remoteVersionCode != null) {
                remoteVersionCode > installedVersionCode
            } else {
                compareVersions(versionName, installed.versionName ?: "0") > 0
            }
            if (!isNewer) return@withContext null

            val language = context.resources.configuration.locales[0]?.language.orEmpty()
            val preferPersian = language in setOf("fa", "ar", "ku", "ckb")
            val notes = extractReleaseNotes(
                body,
                preferPersian = preferPersian,
                fallback = context.getString(R.string.update_default_notes)
            )

            AppUpdateInfo(
                versionName = versionName,
                versionCode = remoteVersionCode,
                packageName = packageName,
                releaseNotes = notes,
                downloadUrl = downloadUrl,
                sha256 = sha256
            )
        } finally {
            connection.disconnect()
        }
    }

    internal fun extractReleaseNotes(
        body: String,
        preferPersian: Boolean,
        fallback: String
    ): String {
        val lines = body.lineSequence().toList()
        val preferredPattern = if (preferPersian) {
            Regex("""#{1,6}\s*تغییرات\s*""", RegexOption.IGNORE_CASE)
        } else {
            Regex("""#{1,6}\s*(?:changes|what's changed)\s*""", RegexOption.IGNORE_CASE)
        }
        val headerIndex = lines.indexOfFirst { preferredPattern.matches(it.trim()) }
        if (headerIndex >= 0) {
            val section = lines.drop(headerIndex + 1)
                .takeWhile { line ->
                    val normalized = line.trim()
                        .removePrefix("- ")
                        .removePrefix("* ")
                        .replace("**", "")
                        .trim()
                    !line.trim().startsWith("#") &&
                        !normalized.startsWith("App version:") &&
                        !normalized.startsWith("Version code:") &&
                        !normalized.startsWith("Package:") &&
                        !normalized.startsWith("Minimum Android:") &&
                        !normalized.startsWith("Release tag:") &&
                        !normalized.startsWith("APK file:") &&
                        !normalized.startsWith("Commit:")
                }
                .joinToString("\n")
                .trim()
            if (section.isNotBlank()) return section
        }
        return lines.map { it.trim() }
            .filter { line ->
                val normalized = line.removePrefix("- ").removePrefix("* ").replace("**", "").trim()
                line.isNotBlank() &&
                    !line.startsWith("#") &&
                    normalized.isNotBlank() &&
                    !normalized.startsWith("App version:") &&
                    !normalized.startsWith("Version code:") &&
                    !normalized.startsWith("Package:") &&
                    !normalized.startsWith("Minimum Android:") &&
                    !normalized.startsWith("Release tag:") &&
                    !normalized.startsWith("APK file:") &&
                    !normalized.startsWith("Commit:") &&
                    !normalized.startsWith("Automatic build of ") &&
                    !normalized.startsWith("Latest Android APK") &&
                    !normalized.startsWith("HTML Editor Android release") &&
                    !normalized.startsWith("Scanner Android release") &&
                    !normalized.startsWith("File Manager Android release")
            }
            .joinToString("\n")
            .ifBlank { fallback }
    }

    private fun capture(source: String, pattern: Regex): String? =
        pattern.find(source)?.groupValues?.getOrNull(1)

    private fun compareVersions(first: String, second: String): Int {
        val a = Regex("""\d+""").findAll(first).mapNotNull { it.value.toLongOrNull() }.toList()
        val b = Regex("""\d+""").findAll(second).mapNotNull { it.value.toLongOrNull() }.toList()
        for (index in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(index) { 0L }
            val right = b.getOrElse(index) { 0L }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }
}

@Composable
internal fun AppUpdateControl() {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("app_update_preferences", Context.MODE_PRIVATE)
    }
    val scope = rememberCoroutineScope()
var checking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val performCheck: (Boolean) -> Unit = { showFeedback ->
        if (!checking) {
            scope.launch {
                checking = true
                try {
                    val available = AppUpdateClient.checkForUpdate(context)
                    preferences.edit().putLong("last_update_check", System.currentTimeMillis()).apply()
                    updateInfo = available
                    if (available == null && showFeedback) {
                        feedbackMessage = context.getString(R.string.update_current)
                    }
                } catch (error: Exception) {
                    if (showFeedback) {
                        feedbackMessage = error.message ?: context.getString(R.string.update_check_failed)
                    }
                } finally {
                    checking = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val lastCheck = preferences.getLong("last_update_check", 0L)
        val oneDay = 24L * 60L * 60L * 1000L
        if (System.currentTimeMillis() - lastCheck >= oneDay) performCheck(false)
    }

    IconButton(
        onClick = { performCheck(true) },
        enabled = !checking,
        modifier = Modifier.size(40.dp)
    ) {
        if (checking) {
            CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.update_check_button))
        }
    }

    updateInfo?.let { info ->
        AppUpdateDialog(
            info = info,
onDismiss = { updateInfo = null }
        )
    }

    feedbackMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { feedbackMessage = null },
            title = { Text(UPDATE_APP_NAME) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { feedbackMessage = null }) { Text(stringResource(R.string.ok)) }
            }
        )
    }
}

@Composable
private fun AppUpdateDialog(
    info: AppUpdateInfo,
onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember(info.versionName) { mutableStateOf(false) }
    var progress by remember(info.versionName) { mutableIntStateOf(-1) }
    var statusText by remember(info.versionName) { mutableStateOf("") }
    var errorText by remember(info.versionName) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text(stringResource(R.string.update_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(info.releaseNotes, style = MaterialTheme.typography.bodyMedium)
                if (downloading) {
                    Spacer(Modifier.height(4.dp))
                    if (progress in 0..100) {
                        LinearProgressIndicator(
                            progress = progress / 100f,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(stringResource(R.string.progress_percent, progress), style = MaterialTheme.typography.labelMedium)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(stringResource(R.string.download_in_progress))
                }
                if (statusText.isNotBlank()) {
                    Text(statusText, color = MaterialTheme.colorScheme.primary)
                }
                errorText?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        !context.packageManager.canRequestPackageInstalls()
                    ) {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + context.packageName)
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(settingsIntent)
                        statusText = context.getString(R.string.install_permission_prompt)
                        return@TextButton
                    }

                    downloading = true
                    progress = 0
                    errorText = null
                    statusText = ""
                    scope.launch {
                        try {
                            downloadAndInstall(context, info) { value -> progress = value }
                            statusText = context.getString(R.string.download_done)
                        } catch (error: Exception) {
                            errorText = error.message ?: context.getString(R.string.download_error)
                        } finally {
                            downloading = false
                        }
                    }
                }
            ) {
                Text(if (downloading) stringResource(R.string.downloading) else stringResource(R.string.download_install))
            }
        },
        dismissButton = {
            TextButton(enabled = !downloading, onClick = onDismiss) { Text(stringResource(R.string.later)) }
        }
    )
}

private data class DownloadSnapshot(
    val status: Int,
    val reason: Int,
    val progress: Int
)

private suspend fun downloadAndInstall(
    context: Context,
    info: AppUpdateInfo,
    onProgress: (Int) -> Unit
) {
    val manager = context.getSystemService(DownloadManager::class.java)
        ?: throw IOException(context.getString(R.string.download_manager_unavailable))
    val safeVersion = info.versionName.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
    val request = DownloadManager.Request(Uri.parse(info.downloadUrl))
        .setTitle(UPDATE_APP_NAME + " " + info.versionName)
        .setDescription(context.getString(R.string.download_description))
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .setDestinationInExternalFilesDir(
            context,
            Environment.DIRECTORY_DOWNLOADS,
            "app-update-" + safeVersion + "-" + System.currentTimeMillis() + ".apk"
        )

    var downloadId = -1L
    try {
        downloadId = withContext(Dispatchers.IO) { manager.enqueue(request) }
        context.getSharedPreferences("app_update_cleanup", Context.MODE_PRIVATE)
            .edit()
            .putLong("pending_update_download_id", downloadId)
            .apply()
        val startedAt = System.currentTimeMillis()
        while (true) {
            if (System.currentTimeMillis() - startedAt > 20L * 60L * 1000L) {
                throw IOException(context.getString(R.string.download_timeout))
            }
            val snapshot = queryDownload(context, manager, downloadId)
            onProgress(snapshot.progress)
            when (snapshot.status) {
                DownloadManager.STATUS_SUCCESSFUL -> break
                DownloadManager.STATUS_FAILED -> {
                    throw IOException(context.getString(R.string.download_failed, snapshot.reason))
                }
                else -> delay(450L)
            }
        }

        val apkUri = withContext(Dispatchers.IO) { manager.getUriForDownloadedFile(downloadId) }
            ?: throw IOException(context.getString(R.string.download_file_missing))
        val actualDigest = withContext(Dispatchers.IO) { calculateSha256(context, apkUri) }
        if (!actualDigest.equals(info.sha256, ignoreCase = true)) {
            throw SecurityException(context.getString(R.string.download_integrity_failed))
        }

        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) { context.startActivity(installIntent) }
        onProgress(100)
    } catch (error: Exception) {
        if (downloadId >= 0L) {
            withContext(Dispatchers.IO) { manager.remove(downloadId) }
        }
        context.getSharedPreferences("app_update_cleanup", Context.MODE_PRIVATE)
            .edit()
            .remove("pending_update_download_id")
            .apply()
        throw error
    }
}

private suspend fun queryDownload(
    context: Context,
    manager: DownloadManager,
    downloadId: Long
): DownloadSnapshot = withContext(Dispatchers.IO) {
    val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
        ?: throw IOException(context.getString(R.string.download_status_unavailable))
    cursor.use {
        if (!it.moveToFirst()) throw IOException(context.getString(R.string.download_record_missing))
        val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
        val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        val percent = if (total > 0L) {
            ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
        } else {
            -1
        }
        DownloadSnapshot(status, reason, percent)
    }
}

private fun calculateSha256(context: Context, uri: Uri): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException(context.getString(R.string.download_file_read_error))
    input.use {
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = it.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
