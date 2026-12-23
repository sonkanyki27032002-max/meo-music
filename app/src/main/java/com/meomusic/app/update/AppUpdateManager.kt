package com.meomusic.app.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.FileProvider
import com.meomusic.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val releaseDate: String,
    val releaseNotes: String,
    val apkUrl: String,
    val sha256: String,
    val minimumSupportedVersion: Int = 1
)

data class GitHubReleaseInfo(
    val tagName: String,
    val publishedAt: String,
    val releaseNotes: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
    val manifestAssetUrl: String?,
    val apkAssetUrl: String?,
    val sha256FromNotes: String,
    val inferredVersionCode: Int
)

sealed class UpdateStatus {
    object Idle : UpdateStatus()
    object Checking : UpdateStatus()
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int
    ) : UpdateStatus()

    data class UpdateAvailable(val manifest: UpdateManifest) : UpdateStatus()
    data class Downloading(
        val manifest: UpdateManifest,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateStatus()

    data class Verifying(val manifest: UpdateManifest) : UpdateStatus()
    data class ReadyToInstall(
        val manifest: UpdateManifest,
        val apkFile: File
    ) : UpdateStatus()

    data class PrivateRepoAuthRequired(
        val repoUrl: String,
        val message: String
    ) : UpdateStatus()

    data class Error(
        val message: String,
        val isOffline: Boolean = false
    ) : UpdateStatus()
}

class AppUpdateManager private constructor(private val context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    fun getLastUpdateCheckMs(): Long = prefs.getLong(KEY_LAST_CHECK_MS, 0L)

    fun getCustomManifestUrl(): String = prefs.getString(KEY_CUSTOM_MANIFEST_URL, "") ?: ""

    fun saveCustomManifestUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_MANIFEST_URL, url.trim()).apply()
    }

    fun getReleasesPageUrl(): String {
        return "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases"
    }

    fun resetStatus() {
        _status.value = UpdateStatus.Idle
    }

    suspend fun checkForUpdates(customManifestUrl: String = ""): UpdateStatus =
        withContext(Dispatchers.IO) {
            if (!isNetworkAvailable()) {
                return@withContext emitStatus(
                    UpdateStatus.Error(
                        message = "Không có kết nối Internet. Nhạc offline vẫn hoạt động bình thường.",
                        isOffline = true
                    )
                )
            }

            emitStatus(UpdateStatus.Checking)
            prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()

            try {
                val manifestUrlOverride = customManifestUrl.trim()
                val manifest: UpdateManifest? = if (manifestUrlOverride.isNotEmpty()) {
                    if (!isValidUpdateUrl(manifestUrlOverride)) {
                        return@withContext emitStatus(
                            UpdateStatus.Error("URL manifest không hợp lệ. Vui lòng dùng đường dẫn https://.")
                        )
                    }
                    val response = httpGetText(manifestUrlOverride, includeGitHubHeaders = false)
                    if (response.code !in 200..299) {
                        return@withContext emitStatus(
                            UpdateStatus.Error("Không thể tải tệp update-manifest.json (HTTP ${response.code}).")
                        )
                    }
                    parseUpdateManifestJson(response.body)
                } else {
                    val apiUrl =
                        "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"
                    val response = httpGetText(apiUrl, includeGitHubHeaders = true)
                    when (response.code) {
                        401, 403, 404 -> {
                            return@withContext emitStatus(
                                UpdateStatus.PrivateRepoAuthRequired(
                                    repoUrl = getReleasesPageUrl(),
                                    message = "Repository GitHub đang ở chế độ Private. Vì lý do bảo mật, APK không nhúng token truy cập. Bạn có thể tải bản mới trực tiếp từ GitHub Releases hoặc nhập URL update-manifest.json nội bộ."
                                )
                            )
                        }
                        !in 200..299 -> {
                            return@withContext emitStatus(
                                UpdateStatus.Error("Không thể kiểm tra cập nhật từ GitHub (HTTP ${response.code}).")
                            )
                        }
                    }

                    val release = parseGitHubReleaseJson(response.body)
                        ?: return@withContext emitStatus(
                            UpdateStatus.UpToDate(
                                currentVersionName = BuildConfig.VERSION_NAME,
                                currentVersionCode = BuildConfig.VERSION_CODE
                            )
                        )

                    if (!release.manifestAssetUrl.isNullOrBlank()) {
                        val manifestResp = httpGetText(
                            release.manifestAssetUrl,
                            includeGitHubHeaders = false
                        )
                        if (manifestResp.code !in 200..299) {
                            return@withContext emitStatus(
                                UpdateStatus.Error("Không thể tải update-manifest.json từ GitHub Release (HTTP ${manifestResp.code}).")
                            )
                        }
                        parseUpdateManifestJson(manifestResp.body)
                    } else {
                        buildFallbackManifestFromRelease(release, BuildConfig.VERSION_CODE)
                    }
                }

                if (manifest == null) {
                    return@withContext emitStatus(
                        UpdateStatus.UpToDate(
                            currentVersionName = BuildConfig.VERSION_NAME,
                            currentVersionCode = BuildConfig.VERSION_CODE
                        )
                    )
                }

                if (manifest.versionCode > BuildConfig.VERSION_CODE &&
                    BuildConfig.VERSION_CODE < manifest.minimumSupportedVersion
                ) {
                    return@withContext emitStatus(
                        UpdateStatus.Error(
                            "Phiên bản hiện tại (${BuildConfig.VERSION_NAME}) không hỗ trợ nâng cấp trực tiếp. Vui lòng tải bản mới thủ công từ GitHub Releases."
                        )
                    )
                }

                if (isUpdateEligible(BuildConfig.VERSION_CODE, manifest)) {
                    emitStatus(UpdateStatus.UpdateAvailable(manifest))
                } else {
                    emitStatus(
                        UpdateStatus.UpToDate(
                            currentVersionName = BuildConfig.VERSION_NAME,
                            currentVersionCode = BuildConfig.VERSION_CODE
                        )
                    )
                }
            } catch (e: IOException) {
                emitStatus(
                    UpdateStatus.Error(
                        message = "Lỗi kết nối mạng khi kiểm tra cập nhật: ${e.localizedMessage ?: "Không xác định"}",
                        isOffline = !isNetworkAvailable()
                    )
                )
            } catch (e: Exception) {
                emitStatus(
                    UpdateStatus.Error(
                        message = "Không thể phân tích dữ liệu cập nhật: ${e.localizedMessage ?: "Lỗi định dạng"}"
                    )
                )
            }
        }

    suspend fun downloadAndVerifyApk(manifest: UpdateManifest): UpdateStatus =
        withContext(Dispatchers.IO) {
            if (!isNetworkAvailable()) {
                return@withContext emitStatus(
                    UpdateStatus.Error(
                        message = "Không có kết nối Internet để tải bản cập nhật.",
                        isOffline = true
                    )
                )
            }

            if (!isValidUpdateUrl(manifest.apkUrl)) {
                return@withContext emitStatus(
                    UpdateStatus.Error("Đường dẫn tải APK không hợp lệ.")
                )
            }

            val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply {
                if (!exists()) mkdirs()
            }
            val safeVersion = manifest.versionName
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { manifest.versionCode.toString() }
            val targetApk = File(updatesDir, "MeoMusic-$safeVersion.apk")
            val tempPartFile = File(updatesDir, "MeoMusic-$safeVersion.apk.part")

            if (tempPartFile.exists()) tempPartFile.delete()
            if (targetApk.exists()) targetApk.delete()

            emitStatus(
                UpdateStatus.Downloading(
                    manifest = manifest,
                    progressPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = -1L
                )
            )

            try {
                val connection = openConnectionWithRedirects(
                    urlString = manifest.apkUrl,
                    includeGitHubHeaders = false
                )
                try {
                    val responseCode = connection.responseCode
                    if (responseCode !in 200..299) {
                        return@withContext emitStatus(
                            UpdateStatus.Error("Tải tệp APK thất bại (HTTP $responseCode).")
                        )
                    }

                    val totalBytes = connection.contentLengthLong
                    var downloadedBytes = 0L
                    var lastReportedPercent = -1

                    BufferedInputStream(connection.inputStream, DOWNLOAD_BUFFER_SIZE).use { input ->
                        BufferedOutputStream(FileOutputStream(tempPartFile), DOWNLOAD_BUFFER_SIZE).use { output ->
                            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val percent = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    0
                                }
                                if (percent != lastReportedPercent || totalBytes <= 0L) {
                                    lastReportedPercent = percent
                                    _status.value = UpdateStatus.Downloading(
                                        manifest = manifest,
                                        progressPercent = percent,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                } finally {
                    connection.disconnect()
                }

                if (!tempPartFile.exists() || tempPartFile.length() <= 0L) {
                    tempPartFile.delete()
                    return@withContext emitStatus(
                        UpdateStatus.Error("Tệp APK tải về rỗng hoặc không hoàn chỉnh.")
                    )
                }

                if (!tempPartFile.renameTo(targetApk)) {
                    tempPartFile.copyTo(targetApk, overwrite = true)
                    tempPartFile.delete()
                }

                emitStatus(UpdateStatus.Verifying(manifest))

                // 1. Verify file existence & non-zero size
                if (!targetApk.exists() || targetApk.length() <= 0L) {
                    targetApk.delete()
                    return@withContext emitStatus(
                        UpdateStatus.Error("Không tìm thấy tệp APK sau khi tải về.")
                    )
                }

                // 2. Verify SHA-256 checksum when provided by manifest
                if (manifest.sha256.isNotBlank()) {
                    val actualSha256 = computeSha256(targetApk)
                    if (!verifyChecksum(actualSha256, manifest.sha256)) {
                        targetApk.delete()
                        return@withContext emitStatus(
                            UpdateStatus.Error(
                                "Xác thực SHA-256 thất bại! Tệp APK có thể bị lỗi hoặc đã bị chỉnh sửa."
                            )
                        )
                    }
                }

                // 3. Verify APK package name, versionCode (no downgrade), and signing certificate
                val apkVerificationError = verifyDownloadedApkIntegrity(targetApk)
                if (apkVerificationError != null) {
                    targetApk.delete()
                    return@withContext emitStatus(UpdateStatus.Error(apkVerificationError))
                }

                emitStatus(UpdateStatus.ReadyToInstall(manifest, targetApk))
            } catch (e: Exception) {
                tempPartFile.delete()
                targetApk.delete()
                emitStatus(
                    UpdateStatus.Error(
                        message = "Tải và xác thực APK thất bại: ${e.localizedMessage ?: "Lỗi không xác định"}",
                        isOffline = !isNetworkAvailable()
                    )
                )
            }
        }

    fun createInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun verifyDownloadedApkIntegrity(apkFile: File): String? {
        val pm = context.packageManager

        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo: PackageInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return "Tệp APK không hợp lệ hoặc bị hỏng."

        if (archiveInfo.packageName != context.packageName) {
            return "Tên gói APK không khớp (${archiveInfo.packageName} ≠ ${context.packageName})."
        }

        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }

        if (archiveVersionCode <= BuildConfig.VERSION_CODE.toLong()) {
            return "Phiên bản APK ($archiveVersionCode) không mới hơn phiên bản đang cài đặt (${BuildConfig.VERSION_CODE})."
        }

        val installedInfo = runCatching {
            pm.getPackageInfo(context.packageName, flags)
        }.getOrNull() ?: return "Không thể đọc chứng chỉ chữ ký của ứng dụng hiện tại."

        val installedSigners = extractSignerSha256Set(installedInfo)
        val archiveSigners = extractSignerSha256Set(archiveInfo)

        if (installedSigners.isEmpty() || archiveSigners.isEmpty()) {
            return "Không thể xác minh chữ ký số của tệp APK."
        }

        if (installedSigners.intersect(archiveSigners).isEmpty()) {
            return "Chữ ký số APK không khớp với ứng dụng hiện tại. Đã hủy cài đặt để bảo vệ dữ liệu của bạn."
        }

        return null
    }

    private fun extractSignerSha256Set(packageInfo: PackageInfo): Set<String> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = packageInfo.signingInfo
            when {
                signingInfo == null -> {
                    @Suppress("DEPRECATION")
                    packageInfo.signatures
                }
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        }

        if (signatures.isNullOrEmpty()) return emptySet()
        return signatures.map { computeSha256(it.toByteArray()) }.toSet()
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun emitStatus(newStatus: UpdateStatus): UpdateStatus {
        _status.value = newStatus
        return newStatus
    }

    private data class HttpTextResponse(val code: Int, val body: String)

    private fun httpGetText(urlString: String, includeGitHubHeaders: Boolean): HttpTextResponse {
        val connection = openConnectionWithRedirects(urlString, includeGitHubHeaders)
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            HttpTextResponse(code, body)
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnectionWithRedirects(
        urlString: String,
        includeGitHubHeaders: Boolean
    ): HttpURLConnection {
        var currentUrl = urlString
        repeat(MAX_REDIRECTS) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                if (includeGitHubHeaders) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect response missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return connection
            }
        }
        throw IOException("Quá nhiều lần chuyển hướng HTTP khi tải dữ liệu cập nhật.")
    }

    companion object {
        private const val PREFS_NAME = "meo_app_update_prefs"
        private const val KEY_LAST_CHECK_MS = "last_update_check_ms"
        private const val KEY_CUSTOM_MANIFEST_URL = "custom_manifest_url"
        private const val UPDATES_DIR_NAME = "updates"
        private const val USER_AGENT = "MeoMusic-Android"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
        private const val MAX_REDIRECTS = 5

        @Volatile
        private var instance: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return instance ?: synchronized(this) {
                instance ?: AppUpdateManager(context.applicationContext).also {
                    instance = it
                }
            }
        }

        fun isValidUpdateUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 8
        }

        fun parseUpdateManifestJson(json: String): UpdateManifest {
            val obj = JSONObject(json)
            val versionCode = when {
                obj.has("versionCode") -> obj.getInt("versionCode")
                obj.has("version_code") -> obj.getInt("version_code")
                else -> throw IllegalArgumentException("Missing required field: versionCode")
            }
            if (versionCode <= 0) {
                throw IllegalArgumentException("versionCode must be positive")
            }

            val versionName = when {
                obj.has("versionName") -> obj.getString("versionName").trim()
                obj.has("version_name") -> obj.getString("version_name").trim()
                else -> throw IllegalArgumentException("Missing required field: versionName")
            }
            if (versionName.isBlank()) {
                throw IllegalArgumentException("versionName must not be blank")
            }

            val apkUrl = when {
                obj.has("apkUrl") -> obj.getString("apkUrl").trim()
                obj.has("apk_url") -> obj.getString("apk_url").trim()
                else -> throw IllegalArgumentException("Missing required field: apkUrl")
            }
            if (!isValidUpdateUrl(apkUrl)) {
                throw IllegalArgumentException("Invalid apkUrl scheme")
            }

            val releaseDate = obj.optString(
                "releaseDate",
                obj.optString("release_date", "")
            ).trim()
            val releaseNotes = obj.optString(
                "releaseNotes",
                obj.optString("release_notes", "")
            ).trim()
            val sha256 = obj.optString("sha256", "").trim().lowercase()
            val minSupported = when {
                obj.has("minimumSupportedVersion") -> obj.optInt("minimumSupportedVersion", 1)
                obj.has("minimum_supported_version") -> obj.optInt("minimum_supported_version", 1)
                else -> 1
            }.coerceAtLeast(1)

            return UpdateManifest(
                versionCode = versionCode,
                versionName = versionName,
                releaseDate = releaseDate,
                releaseNotes = releaseNotes,
                apkUrl = apkUrl,
                sha256 = sha256,
                minimumSupportedVersion = minSupported
            )
        }

        /**
         * Parses GitHub `/releases/latest` JSON payload.
         * Returns `null` when the release is marked as `draft` or `prerelease`.
         */
        fun parseGitHubReleaseJson(json: String): GitHubReleaseInfo? {
            val obj = JSONObject(json)
            val isDraft = obj.optBoolean("draft", false)
            val isPrerelease = obj.optBoolean("prerelease", false)
            if (isDraft || isPrerelease) {
                return null
            }

            val tagName = obj.optString("tag_name", "").trim()
            val publishedAt = obj.optString("published_at", "").trim()
            val releaseNotes = obj.optString("body", "").trim()

            var manifestAssetUrl: String? = null
            var apkAssetUrl: String? = null
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "").trim()
                    val downloadUrl = asset.optString("browser_download_url", "").trim()
                    if (downloadUrl.isBlank()) continue
                    if (name.equals("update-manifest.json", ignoreCase = true)) {
                        manifestAssetUrl = downloadUrl
                    } else if (name.endsWith(".apk", ignoreCase = true) && apkAssetUrl == null) {
                        apkAssetUrl = downloadUrl
                    }
                }
            }

            val sha256Regex = Regex("(?i)sha-?256\\s*[:=]?\\s*([a-f0-9]{64})")
            val sha256FromNotes = sha256Regex.find(releaseNotes)?.groupValues?.getOrNull(1)?.lowercase() ?: ""

            val versionCodeRegex = Regex("(?i)versionCode\\s*[:=]\\s*(\\d+)")
            val inferredVersionCode = versionCodeRegex.find(releaseNotes)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: inferVersionCodeFromTag(tagName)

            return GitHubReleaseInfo(
                tagName = tagName,
                publishedAt = publishedAt,
                releaseNotes = releaseNotes,
                isDraft = isDraft,
                isPrerelease = isPrerelease,
                manifestAssetUrl = manifestAssetUrl,
                apkAssetUrl = apkAssetUrl,
                sha256FromNotes = sha256FromNotes,
                inferredVersionCode = inferredVersionCode
            )
        }

        fun buildFallbackManifestFromRelease(
            release: GitHubReleaseInfo,
            currentVersionCode: Int,
            currentVersionName: String = BuildConfig.VERSION_NAME
        ): UpdateManifest? {
            val apkUrl = release.apkAssetUrl?.takeIf { isValidUpdateUrl(it) } ?: return null
            val cleanVersionName = release.tagName.removePrefix("v").removePrefix("V").ifBlank { "unknown" }
            val resolvedCode = when {
                release.inferredVersionCode > 0 -> release.inferredVersionCode
                compareSemanticVersions(cleanVersionName, currentVersionName) > 0 -> currentVersionCode + 1
                else -> currentVersionCode
            }
            return UpdateManifest(
                versionCode = resolvedCode,
                versionName = cleanVersionName,
                releaseDate = release.publishedAt,
                releaseNotes = release.releaseNotes,
                apkUrl = apkUrl,
                sha256 = release.sha256FromNotes,
                minimumSupportedVersion = 1
            )
        }

        fun compareSemanticVersions(a: String, b: String): Int {
            val partsA = a.removePrefix("v").removePrefix("V")
                .substringBefore("-").substringBefore("+")
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
            val partsB = b.removePrefix("v").removePrefix("V")
                .substringBefore("-").substringBefore("+")
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        private fun inferVersionCodeFromTag(tagName: String): Int {
            val cleaned = tagName.trim().removePrefix("v").removePrefix("V")
            val plusBuild = Regex("\\+(\\d+)$").find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (plusBuild != null && plusBuild > 0) return plusBuild
            return 0
        }

        fun isUpdateEligible(currentVersionCode: Int, manifest: UpdateManifest): Boolean {
            return manifest.versionCode > currentVersionCode &&
                currentVersionCode >= manifest.minimumSupportedVersion
        }

        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun computeSha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            return digest.digest(bytes).joinToString("") { "%02x".format(it) }
        }

        fun verifyChecksum(actualSha256: String, expectedSha256: String): Boolean {
            val expected = expectedSha256.trim()
            val actual = actualSha256.trim()
            if (expected.length != 64 || actual.length != 64) return false
            return actual.equals(expected, ignoreCase = true)
        }
    }
}
