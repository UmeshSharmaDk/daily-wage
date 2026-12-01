package com.dailywage.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Self-update from the public `android-app` GitHub release, which CI refreshes on every main build:
 * latest.json names the newest APK; the app downloads it, checks its SHA-256, and hands it to
 * Android's installer. Same signing key every build, so it installs over the current app.
 */
object Updater {
    private const val RELEASE = "https://github.com/UmeshSharmaDk/daily-wage/releases/download/android-app"

    data class Release(val versionCode: Long, val versionName: String, val apkFile: String, val sha256: String)

    fun installedVersion(ctx: Context): Long {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }

    /** The newer release, or null when up to date, offline, or nothing is published. */
    suspend fun check(ctx: Context): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("$RELEASE/latest.json").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.useCaches = false
            val o = conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            Release(o.getLong("versionCode"), o.getString("versionName"), o.getString("apkFile"), o.getString("sha256"))
        }.getOrNull()?.takeIf { it.versionCode > installedVersion(ctx) }
    }

    /**
     * Downloads the APK, reporting progress 0..1, verifies it and opens the installer.
     * Returns an error message for the user, or null once the installer is open.
     */
    suspend fun install(ctx: Context, r: Release, progress: (Float) -> Unit): String? {
        val dm = ctx.getSystemService(DownloadManager::class.java)
        val name = "dailywage-${r.versionCode}.apk"
        ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.resolve(name)?.delete() // no stale half-download
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse("$RELEASE/${r.apkFile}"))
                .setTitle("Daily Wage update")
                .setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, name)
        )
        while (true) {
            val c = dm.query(DownloadManager.Query().setFilterById(id)) ?: return "The download could not start."
            val (status, done, total) = c.use {
                if (!it.moveToFirst()) return "The download was cancelled."
                Triple(
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                )
            }
            if (total > 0) progress(done.toFloat() / total)
            if (status == DownloadManager.STATUS_SUCCESSFUL) break
            if (status == DownloadManager.STATUS_FAILED) return "The download failed. Check your internet and try again."
            delay(400)
        }
        val uri = dm.getUriForDownloadedFile(id) ?: return "The downloaded file is missing."
        val hash = withContext(Dispatchers.IO) {
            val md = MessageDigest.getInstance("SHA-256")
            ctx.contentResolver.openInputStream(uri)?.use { s ->
                val buf = ByteArray(64 * 1024)
                while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
        if (!hash.equals(r.sha256, ignoreCase = true)) {
            dm.remove(id)
            return "The download was damaged. Try again."
        }
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return null
    }
}
