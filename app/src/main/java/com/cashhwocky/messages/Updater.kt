package com.cashhwocky.messages

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val tag: String,
    val version: String,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val apkSizeBytes: Long
)

class OtaInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(it)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "bitMessagesPlus updated!", Toast.LENGTH_SHORT).show()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed ($status)"
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}

object GitHubUpdater {
    private const val REPO_API = "https://api.github.com/repos/cashhwocky/bitMessagesPlus/releases/latest"

    fun isNewerVersion(remote: String, current: String): Boolean {
        val r = remote.trim().removePrefix("v").removePrefix("V").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val c = current.trim().removePrefix("v").removePrefix("V").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, c.size)) {
            val rv = r.getOrElse(i) { 0 }; val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    suspend fun checkLatest(): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(REPO_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "bitMessagesPlus-OTA")
            }
            val code = conn.responseCode
            if (code !in 200..299) { conn.disconnect(); return@withContext Result.failure(Exception("GitHub HTTP $code")) }
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            conn.disconnect()

            val tag = json.optString("tag_name")
            if (tag.isBlank() || !isNewerVersion(tag, BuildConfig.VERSION_NAME)) return@withContext Result.success(null)

            val assets = json.optJSONArray("assets")
            var apkUrl = ""; var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url")
                        apkSize = a.optLong("size", 0L)
                        break
                    }
                }
            }
            if (apkUrl.isBlank()) return@withContext Result.success(null)

            Result.success(
                UpdateInfo(
                    tag = tag,
                    version = tag.removePrefix("v"),
                    title = json.optString("name", tag).ifBlank { tag },
                    notes = json.optString("body", "M3E improvements, RCS updates, and bug fixes.").ifBlank { "M3E improvements, RCS updates, and bug fixes." },
                    apkUrl = apkUrl,
                    apkSizeBytes = apkSize
                )
            )
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun downloadApk(ctx: Context, apkUrl: String, onProgress: (Float) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        try {
            var urlStr = apkUrl
            var conn: HttpURLConnection
            var redirects = 0
            while (true) {
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false; connectTimeout = 15_000; readTimeout = 30_000
                    setRequestProperty("User-Agent", "bitMessagesPlus-OTA")
                }
                if (conn.responseCode in listOf(301, 302, 303, 307, 308) && redirects < 6) {
                    val loc = conn.getHeaderField("Location") ?: break
                    conn.disconnect(); urlStr = loc; redirects++
                } else break
            }
            if (conn.responseCode !in 200..299) {
                val c = conn.responseCode; conn.disconnect()
                return@withContext Result.failure(Exception("Download HTTP $c"))
            }
            val total = conn.contentLengthLong
            val outFile = File(File(ctx.cacheDir, "updates").apply { mkdirs() }, "bitMessagesPlus.apk")
            if (outFile.exists()) outFile.delete()
            conn.inputStream.use { inp ->
                FileOutputStream(outFile).use { out ->
                    val buf = ByteArray(16 * 1024); var got = 0L
                    while (true) {
                        val n = inp.read(buf); if (n <= 0) break
                        out.write(buf, 0, n); got += n
                        if (total > 0) onProgress((got.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect(); onProgress(1f)
            Result.success(outFile)
        } catch (e: Exception) { Result.failure(e) }
    }

    // Uses Session-based PackageInstaller (PACKAGE_SOURCE_STORE) instead of raw ACTION_VIEW sideloading
    fun installApk(ctx: Context, apkFile: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        return try {
            val pi = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
            }
            val sessionId = pi.createSession(params)
            val session = pi.openSession(sessionId)
            apkFile.inputStream().use { inp ->
                session.openWrite("base.apk", 0, apkFile.length()).use { out ->
                    inp.copyTo(out)
                    session.fsync(out)
                }
            }
            val cbIntent = Intent(ctx, OtaInstallReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val sender = PendingIntent.getBroadcast(ctx, sessionId, cbIntent, flags).intentSender
            session.commit(sender)
            session.close()
            true
        } catch (_: Exception) {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apkFile)
            ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }
    }
}