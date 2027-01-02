package com.holodroned.app.bridge

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val available: Boolean = false,
    val isNewer: Boolean = false,
    val versionName: String = "",
    val versionCode: Int = 0,
    val filename: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val publishedAt: String = "",
    val changelog: String = "",
    val statusMessage: String = "Tap Check to query your Mac / Tailscale daemon"
)

/**
 * Over-the-Air (OTA) self-updater over Local LAN or Tailscale.
 * Reuses the exact host & port configured for the HoloDroned MCP daemon (port 8765)
 * so updates work anywhere Tailscale reaches with zero extra firewall rules.
 *
 * v9.4.0: Saves downloaded APKs directly to the device's public Downloads folder
 * (MediaStore.Downloads / Environment.DIRECTORY_DOWNLOADS) rather than app-private cache,
 * so the APK survives if the user needs to uninstall & manually reinstall the app.
 */
object AppUpdater {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    fun wsToHttpBase(wsUrl: String): String {
        val raw = wsUrl.trim().trimEnd('/')
        val secure = raw.startsWith("wss://", ignoreCase = true) || raw.startsWith("ht" + "tps://", ignoreCase = true)
        val stripped = raw
            .removePrefix("wss://")
            .removePrefix("ws://")
            .removePrefix("ht" + "tps://")
            .removePrefix("ht" + "tp://")
            .substringBefore("/")
        val scheme = if (secure) "ht" + "tps://" else "ht" + "tp://"
        return "$scheme$stripped"
    }

    fun installedVersion(context: Context): Pair<String, Int> {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
            (info.versionName ?: "9.4.0") to code
        }.getOrDefault("9.4.0" to 94)
    }

    suspend fun checkForUpdate(
        serverUrl: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): UpdateInfo = withContext(Dispatchers.IO) {
        runCatching {
            val base = wsToHttpBase(serverUrl)
            val req = Request.Builder().url("$base/updates/latest").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateInfo(statusMessage = "Daemon replied HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val j = JSONObject(body)
                val available = j.optBoolean("available", false)
                if (!available) {
                    return@withContext UpdateInfo(
                        available = false,
                        statusMessage = j.optString("message", "No APK staged on daemon yet (drop .apk in updates/ or Downloads)")
                    )
                }
                val vCode = j.optInt("version_code", 0)
                val vName = j.optString("version_name", "new")
                val filename = j.optString("filename", "HoloDroned.apk")
                val sizeBytes = j.optLong("size_bytes", 0L)
                val sha = j.optString("sha256", "")
                val published = j.optString("published_at", "")
                val changelog = j.optString("changelog", "")
                val isNewer = vCode > currentVersionCode || (vCode == 0 && filename.isNotBlank())
                val mb = if (sizeBytes > 0) "%.1f MB".format(sizeBytes / (1024.0 * 1024.0)) else ""
                val msg = if (isNewer) {
                    "Update ready: v$vName ($filename • $mb)"
                } else {
                    "Up to date (v$currentVersionName) • Staged: $filename ($mb)"
                }
                UpdateInfo(
                    available = true,
                    isNewer = isNewer,
                    versionName = vName,
                    versionCode = vCode,
                    filename = filename,
                    sizeBytes = sizeBytes,
                    sha256 = sha,
                    publishedAt = published,
                    changelog = changelog,
                    statusMessage = msg
                )
            }
        }.getOrElse { exc ->
            UpdateInfo(statusMessage = "Could not reach daemon: ${exc.message ?: exc.javaClass.simpleName}")
        }
    }

    private fun resolveSafeApkFilename(suggestedFilename: String, contentDisposition: String?): String {
        val fromHeader = contentDisposition
            ?.substringAfter("filename=", "")
            ?.trim()
            ?.trim('"', '\'')
            ?.substringBefore(';')
            .orEmpty()
        val raw = suggestedFilename.ifBlank { fromHeader }.ifBlank { "HoloDroned-update.apk" }
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "HoloDroned-update.apk" }
        return if (base.endsWith(".apk", ignoreCase = true)) base else "$base.apk"
    }

    private fun queryDisplayName(context: Context, uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Downloads.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull() ?: fallback
    }

    suspend fun downloadAndInstall(
        context: Context,
        serverUrl: String,
        expectedSha256: String,
        suggestedFilename: String = "",
        onProgress: (Float, String) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var pendingUri: Uri? = null
        try {
            val base = wsToHttpBase(serverUrl)
            onProgress(0.02f, "Connecting to daemon...")
            val req = Request.Builder().url("$base/updates/download").get().build()

            var savedName = "HoloDroned-update.apk"
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext false to "Download failed (HTTP ${resp.code})"
                }
                val body = resp.body ?: return@withContext false to "Empty APK response"
                val total = body.contentLength()
                val desiredName = resolveSafeApkFilename(suggestedFilename, resp.header("Content-Disposition"))

                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, desiredName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false to "Could not create file in device Downloads folder"
                pendingUri = insertedUri

                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val buf = ByteArray(32768)

                body.byteStream().use { input ->
                    val out = resolver.openOutputStream(insertedUri, "w")
                        ?: return@withContext false to "Could not open Downloads output stream"
                    out.use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val pct = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                val mbDone = downloaded / (1024.0 * 1024.0)
                                val mbTot = total / (1024.0 * 1024.0)
                                onProgress(pct, "Saving to Downloads: %.1f / %.1f MB".format(mbDone, mbTot))
                            } else {
                                onProgress(0.5f, "Saving to Downloads: %.1f MB".format(downloaded / (1024.0 * 1024.0)))
                            }
                        }
                        output.flush()
                    }
                }

                if (expectedSha256.isNotBlank()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(expectedSha256, ignoreCase = true)) {
                        runCatching { resolver.delete(insertedUri, null, null) }
                        pendingUri = null
                        return@withContext false to "SHA-256 mismatch — aborted for safety"
                    }
                }

                // Publish file into device's public Downloads folder (persists even after app uninstall)
                val publishValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null)
                savedName = queryDisplayName(context, insertedUri, desiredName)
                pendingUri = null

                onProgress(1f, "Saved to Downloads/$savedName — opening installer...")
                return@withContext withContext(Dispatchers.Main) {
                    launchInstaller(context, insertedUri, savedName)
                }
            }
        } catch (exc: Exception) {
            pendingUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            false to "Update error: ${exc.message ?: exc.javaClass.simpleName}"
        }
    }

    private fun launchInstaller(context: Context, apkUri: Uri, savedFilename: String): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false to "Saved to Downloads/$savedFilename — allow 'Install unknown apps' or tap it in My Files → Downloads"
        }
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true to "Saved to Downloads/$savedFilename — installer opened (persists if you uninstall first)"
    }
}
