package com.josh.kandong

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Public-build update check. When the phone is online, KanDong
 * fetches a tiny hosted version.json and, if a newer versionCode
 * exists, shows a dismissible in-app banner linking to the
 * release. Offline or any error = silent no-op; scanning never
 * waits on this.
 *
 * version.json shape (hosted in the public GitHub repo):
 *   { "versionCode": 11, "versionName": "0.11",
 *     "url": "https://github.com/Iooping/KanDong/releases",
 *     "notes": "What changed" }
 * Bump it there when a new public APK is released.
 */
object UpdateCheck {
    const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/Iooping/KanDong/main/version.json"
    const val DEFAULT_RELEASE_URL =
        "https://github.com/Iooping/KanDong/releases"

    data class UpdateInfo(
        val versionCode: Int,
        val versionName: String,
        val url: String,
        val notes: String
    )

    // Minimal field extraction (no org.json) so parsing stays
    // pure and unit-testable on the JVM.
    fun parse(json: String): UpdateInfo? {
        val code = Regex("\"versionCode\"\\s*:\\s*(\\d+)")
            .find(json)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null
        fun str(field: String): String =
            Regex("\"$field\"\\s*:\\s*\"([^\"]*)\"")
                .find(json)?.groupValues?.get(1)?.trim() ?: ""
        val url = str("url").ifBlank { DEFAULT_RELEASE_URL }
        if (!url.startsWith("https://")) return null
        return UpdateInfo(code, str("versionName"), url, str("notes"))
    }

    fun shouldShow(
        info: UpdateInfo?, currentVersionCode: Int, dismissedVersionCode: Int
    ): Boolean = info != null &&
        info.versionCode > currentVersionCode &&
        info.versionCode != dismissedVersionCode

    private const val PREFS = "kandong_update"

    fun dismissedVersionCode(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt("dismissed_vc", 0)

    fun dismiss(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt("dismissed_vc", versionCode).apply()
    }

    /** Fetch + compare; returns info only if a banner should show. */
    suspend fun check(context: Context): UpdateInfo? =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection =
                    URL(VERSION_JSON_URL).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 6_000
                    connection.readTimeout = 6_000
                    connection.setRequestProperty("Accept", "application/json")
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val text = connection.inputStream
                        .bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val info = parse(text)
                    val current = runCatching {
                        @Suppress("DEPRECATION")
                        context.packageManager
                            .getPackageInfo(context.packageName, 0).versionCode
                    }.getOrDefault(0)
                    if (shouldShow(info, current, dismissedVersionCode(context)))
                        info else null
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
}
