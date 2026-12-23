package com.poohkids.calcime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateCheckResult(
    val hasUpdate: Boolean,
    val latestName: String,
    val downloadUrl: String?,
    val message: String
)

object AppUpdater {
    private const val PREFS_NAME = "keyboard_tan_updater_prefs"
    private const val KEY_REPO = "github_repo"
    private const val KEY_LAST_BUILD = "last_installed_build"

    fun getSavedRepo(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REPO, "")
            .orEmpty()
    }

    fun saveRepo(context: Context, repoInput: String): String {
        val cleaned = repoInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPO, cleaned)
            .apply()
        return cleaned
    }

    private fun extractBuildNumber(releaseName: String): Int {
        val match = Regex("Build\\s*#(\\d+)", RegexOption.IGNORE_CASE).find(releaseName)
        return match?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    suspend fun checkLatestRelease(context: Context, repoOverride: String? = null): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val repo = (repoOverride ?: getSavedRepo(context)).trim()
            if (repo.isEmpty() || !repo.contains("/")) {
                return@withContext UpdateCheckResult(
                    hasUpdate = false,
                    latestName = "",
                    downloadUrl = null,
                    message = "Vui lòng nhập repo GitHub dạng: ten_tai_khoan/ten_repo (ví dụ: user/banphim2)"
                )
            }
            try {
                val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "KeyboardTan-Android")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult(
                        hasUpdate = false,
                        latestName = "",
                        downloadUrl = null,
                        message = "Chưa có bản Release nào (hoặc repo đang để Private). Hãy chạy Actions build 1 lần trước."
                    )
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult(
                        hasUpdate = false,
                        latestName = "",
                        downloadUrl = null,
                        message = "Không kiểm tra được (HTTP $code)"
                    )
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val releaseName = json.optString("name", json.optString("tag_name", "latest"))
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifEmpty { null }
                            break
                        }
                    }
                }
                if (apkUrl == null) {
                    return@withContext UpdateCheckResult(
                        hasUpdate = false,
                        latestName = releaseName,
                        downloadUrl = null,
                        message = "Release mới nhất chưa có file .apk đính kèm."
                    )
                }

                val remoteBuild = extractBuildNumber(releaseName)
                val currentBuild = BuildConfig.VERSION_CODE
                val isNewer = if (remoteBuild > 0) remoteBuild > currentBuild else true

                UpdateCheckResult(
                    hasUpdate = isNewer,
                    latestName = releaseName,
                    downloadUrl = apkUrl,
                    message = if (isNewer) {
                        "Có bản mới: $releaseName (bản hiện tại: #$currentBuild)"
                    } else {
                        "Bạn đang dùng bản mới nhất ($releaseName)"
                    }
                )
            } catch (e: Exception) {
                UpdateCheckResult(
                    hasUpdate = false,
                    latestName = "",
                    downloadUrl = null,
                    message = "Lỗi kiểm tra cập nhật: ${e.message ?: "Không có mạng"}"
                )
            }
        }

    suspend fun downloadAndInstallApk(
        context: Context,
        downloadUrl: String,
        onStatus: (String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                withContext(Dispatchers.Main) {
                    onStatus("Hãy bật quyền 'Cài đặt ứng dụng không rõ nguồn gốc' cho Keyboard Tan rồi bấm lại.")
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
                return@withContext false
            }

            withContext(Dispatchers.Main) { onStatus("Đang tải bản cập nhật APK...") }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(dir, "keyboard-tan-latest.apk")
            if (apkFile.exists()) apkFile.delete()

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "KeyboardTan-Android")
                connectTimeout = 15000
                readTimeout = 30000
            }
            conn.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            conn.disconnect()

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            withContext(Dispatchers.Main) {
                onStatus("Đang mở trình cài đặt cập nhật...")
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
            }
            true
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                onStatus("Lỗi tải/cài APK: ${e.message ?: "Không xác định"}")
            }
            false
        }
    }
}
