package dev.freenerf.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import dev.freenerf.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class AppRelease(
    val tag: String,
    val version: String,
    val title: String,
    val releaseUrl: String,
    val changelog: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
)

data class UpdateState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val downloadingVersion: String? = null,
    val availableRelease: AppRelease? = null,
    val showAvailableReminder: Boolean = false,
    val pendingInstallFile: File? = null,
    val pendingVersionName: String? = null,
    val showPendingReminder: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    val downloadPercent: Int?
        get() = if (totalBytes <= 0L) null else {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        }
}

class UpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()
    private val downloadActive = AtomicBoolean(false)
    @Volatile
    private var waitingForInstallPermission = false
    @Volatile
    private var installerLaunched = false
    private val updateDirectory = File(appContext.filesDir, "updates")
    private val pendingAtStartup = preferences.getString(KEY_PENDING_APK, null)
        ?.let(::File)
        ?.takeIf(File::isFile)
    private val _state = MutableStateFlow(
        UpdateState(
            pendingInstallFile = pendingAtStartup,
            showPendingReminder = pendingAtStartup != null,
        ),
    )
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun checkForUpdatesOnLaunch(autoCheckEnabled: Boolean) {
        val hasDeferredUpdate = !preferences.getString(KEY_SKIPPED_TAG, null).isNullOrBlank()
        if (shouldCheckForUpdatesOnLaunch(autoCheckEnabled, hasDeferredUpdate)) {
            checkForUpdates(automatic = true)
        }
    }

    fun checkForUpdates(automatic: Boolean = false) {
        if (_state.value.pendingInstallFile != null) {
            _state.update {
                it.copy(
                    showPendingReminder = true,
                    message = "A downloaded update is waiting to be installed.",
                )
            }
            return
        }
        if (_state.value.checking) return
        _state.update { it.copy(checking = true, error = null, message = null) }
        scope.launch {
            try {
                checkMutex.withLock {
                    val release = fetchLatestRelease()
                    if (compareReleaseVersions(release.version, BuildConfig.VERSION_NAME) <= 0) {
                        preferences.edit().remove(KEY_SKIPPED_TAG).apply()
                        _state.update {
                            it.copy(
                                availableRelease = null,
                                showAvailableReminder = false,
                                message = if (automatic) null else "You’re up to date.",
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                availableRelease = release,
                                showAvailableReminder = true,
                                message = null,
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _state.update {
                    it.copy(
                        error = failure.message ?: "Could not check for updates.",
                        showAvailableReminder = false,
                    )
                }
            } finally {
                _state.update { it.copy(checking = false) }
            }
        }
    }

    fun skipAvailableUpdate() {
        val release = _state.value.availableRelease ?: return
        preferences.edit().putString(KEY_SKIPPED_TAG, release.tag).apply()
        _state.update {
            it.copy(
                showAvailableReminder = false,
                message = "Update skipped for now. It remains available in Settings and About.",
                error = null,
            )
        }
    }

    fun startDownload() {
        val release = _state.value.availableRelease ?: return
        if (!downloadActive.compareAndSet(false, true)) return
        preferences.edit().putString(KEY_SKIPPED_TAG, release.tag).apply()
        _state.update {
            it.copy(
                availableRelease = null,
                showAvailableReminder = false,
                downloading = true,
                downloadedBytes = 0,
                totalBytes = release.apkSize,
                downloadingVersion = release.version,
                message = null,
                error = null,
            )
        }
        scope.launch {
            try {
                val apk = downloadRelease(release)
                preferences.edit()
                    .putString(KEY_PENDING_APK, apk.absolutePath)
                    .remove(KEY_SKIPPED_TAG)
                    .apply()
                _state.update {
                    it.copy(
                        downloading = false,
                        downloadedBytes = apk.length(),
                        totalBytes = apk.length(),
                        downloadingVersion = null,
                        pendingInstallFile = apk,
                        pendingVersionName = archiveInfo(apk)?.versionName,
                        showPendingReminder = false,
                        message = null,
                    )
                }
                installPendingUpdate()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _state.update {
                    it.copy(
                        downloading = false,
                        downloadingVersion = null,
                        availableRelease = release,
                        showAvailableReminder = false,
                        error = failure.message ?: "Could not download the update.",
                    )
                }
            } finally {
                downloadActive.set(false)
            }
        }
    }

    fun installPendingUpdate() {
        val apk = _state.value.pendingInstallFile?.takeIf(File::isFile) ?: run {
            _state.update { it.copy(error = "The downloaded update file is missing.") }
            return
        }
        try {
            val packageInfo = archiveInfo(apk)
            if (packageInfo?.packageName != appContext.packageName) {
                throw IOException("The downloaded APK is not a valid FreeNerf update.")
            }
            val installed = installedPackageInfo()
                ?: throw IOException("Could not read the installed app version.")
            if (PackageInfoCompat.getLongVersionCode(packageInfo) <=
                PackageInfoCompat.getLongVersionCode(installed)
            ) {
                apk.delete()
                preferences.edit().remove(KEY_PENDING_APK).remove(KEY_SKIPPED_TAG).apply()
                _state.update {
                    it.copy(
                        pendingInstallFile = null,
                        pendingVersionName = null,
                        showPendingReminder = false,
                        message = "This update is already installed.",
                    )
                }
                return
            }
            if (signerDigests(packageInfo) != signerDigests(installed)) {
                throw IOException("The update APK was not signed with this app’s release key.")
            }
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !appContext.packageManager.canRequestPackageInstalls()
            ) {
                waitingForInstallPermission = true
                appContext.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${appContext.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                _state.update {
                    it.copy(
                        showPendingReminder = true,
                        message = "Allow FreeNerf to install this update, then return here.",
                    )
                }
                return
            }
            launchPackageInstaller(apk)
        } catch (failure: Exception) {
            _state.update {
                it.copy(
                    showPendingReminder = true,
                    error = failure.message ?: "Could not open the Android installer.",
                )
            }
        }
    }

    fun dismissPendingReminder() {
        _state.update { it.copy(showPendingReminder = false, message = null) }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun onAppResumed() {
        scope.launch { reconcilePendingUpdate() }
    }

    private fun reconcilePendingUpdate() {
        val pending = _state.value.pendingInstallFile ?: return
        val installedVersion = installedVersionCode() ?: return
        val pendingPackage = archiveInfo(pending)
        val pendingVersion = pendingPackage?.let { PackageInfoCompat.getLongVersionCode(it) }
        if (pendingVersion == null) {
            pending.delete()
            preferences.edit().remove(KEY_PENDING_APK).remove(KEY_SKIPPED_TAG).apply()
            _state.update {
                it.copy(
                    pendingInstallFile = null,
                    pendingVersionName = null,
                    showPendingReminder = false,
                    error = "The saved update file is invalid and has been removed.",
                )
            }
            return
        }
        _state.update { it.copy(pendingVersionName = pendingPackage.versionName) }
        if (installedVersion >= pendingVersion) {
            pending.delete()
            preferences.edit().remove(KEY_PENDING_APK).remove(KEY_SKIPPED_TAG).apply()
            waitingForInstallPermission = false
            installerLaunched = false
            _state.update {
                it.copy(
                    pendingInstallFile = null,
                    pendingVersionName = null,
                    showPendingReminder = false,
                    message = "FreeNerf is up to date.",
                    error = null,
                )
            }
            return
        }

        if (waitingForInstallPermission) {
            waitingForInstallPermission = false
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                appContext.packageManager.canRequestPackageInstalls()
            ) {
                installPendingUpdate()
            } else {
                _state.update {
                    it.copy(
                        showPendingReminder = true,
                        message = "Installation permission was not enabled.",
                    )
                }
            }
            return
        }

        if (installerLaunched) {
            installerLaunched = false
            _state.update { it.copy(showPendingReminder = true) }
        }
    }

    private fun launchPackageInstaller(apk: File) {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.updates",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME_TYPE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        appContext.startActivity(intent)
        installerLaunched = true
        _state.update { it.copy(showPendingReminder = false, message = null, error = null) }
    }

    private suspend fun fetchLatestRelease(): AppRelease {
        val json = JSONObject(readHttpsText(LATEST_RELEASE_URL, MAX_RELEASE_JSON_BYTES))
        val tag = json.optString("tag_name")
            .takeIf { it.matches(RELEASE_TAG_PATTERN) }
            ?: throw IOException("The latest release has an invalid version tag.")
        val version = tag.removePrefix("v")
        val assets = json.optJSONArray("assets")
            ?: throw IOException("The latest release does not include APK assets.")
        val assetList = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
        val apkAsset = assetList.firstOrNull {
            it.optString("name") == "FreeNerf-$version-arm64-v8a-release.apk"
        } ?: throw IOException("The latest release does not include the arm64 APK.")
        val apkUrl = trustedGithubUrl(apkAsset.optString("browser_download_url"))
        val assetName = apkAsset.optString("name")
        val checksumAsset = assetList.firstOrNull { it.optString("name") == "$assetName.sha256" }
        val digest = apkAsset.optString("digest")
            .takeIf { it.startsWith("sha256:", ignoreCase = true) }
            ?.substringAfter(':')
            ?: checksumAsset?.optString("browser_download_url")?.let(::trustedGithubUrl)?.let {
                readChecksum(it)
            }
            ?: throw IOException("The release does not provide an APK SHA-256 checksum.")
        if (!digest.matches(Regex("(?i)[0-9a-f]{64}"))) {
            throw IOException("The release APK checksum is invalid.")
        }
        val size = apkAsset.optLong("size").takeIf { it > 0L }
            ?: throw IOException("The release APK has an invalid file size.")
        if (size > MAX_APK_BYTES) throw IOException("The release APK is larger than 200 MB.")
        return AppRelease(
            tag = tag,
            version = version,
            title = json.optString("name").ifBlank { "FreeNerf $version" },
            releaseUrl = trustedGithubUrl(json.optString("html_url")),
            changelog = json.optString("body").trim().ifBlank { "No release notes were provided." },
            apkName = assetName,
            apkUrl = apkUrl,
            apkSize = size,
            sha256 = digest.lowercase(Locale.ROOT),
        )
    }

    private suspend fun readChecksum(url: String): String {
        val text = readHttpsText(url, MAX_CHECKSUM_BYTES)
        return text.trim().split(Regex("\\s+")).firstOrNull()
            ?.takeIf { it.matches(Regex("(?i)[0-9a-f]{64}")) }
            ?: throw IOException("The release SHA-256 file is malformed.")
    }

    private fun downloadRelease(release: AppRelease): File {
        updateDirectory.mkdirs()
        if (!updateDirectory.isDirectory) throw IOException("Could not create the update directory.")
        val destination = File(updateDirectory, release.apkName)
        val temporary = File(updateDirectory, "${release.apkName}.part")
        temporary.delete()

        val connection = openConnection(
            release.apkUrl,
            DOWNLOAD_READ_TIMEOUT_MS,
            mapOf("Accept" to APK_MIME_TYPE),
        )
        try {
            val response = connection.responseCode
            validateFinalUrl(connection.url.toString())
            if (response !in 200..299) throw IOException("APK download failed (HTTP $response).")
            val responseLength = connection.contentLengthLong
            if (responseLength > MAX_APK_BYTES) throw IOException("The APK is larger than 200 MB.")
            val expectedSize = if (responseLength > 0L) responseLength else release.apkSize
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastPublish = 0L
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        downloaded += count
                        if (downloaded > MAX_APK_BYTES || downloaded > expectedSize) {
                            throw IOException("The downloaded APK exceeded its expected size.")
                        }
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        if (downloaded - lastPublish >= PROGRESS_UPDATE_BYTES) {
                            lastPublish = downloaded
                            _state.update {
                                it.copy(downloadedBytes = downloaded, totalBytes = expectedSize)
                            }
                        }
                    }
                }
            }
            if (downloaded != expectedSize) throw IOException("The APK download was incomplete.")
            val actualHash = digest.digest().joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }
            if (!actualHash.equals(release.sha256, ignoreCase = true)) {
                throw IOException("The downloaded APK failed its SHA-256 check.")
            }
            val packageInfo = archiveInfo(temporary)
                ?: throw IOException("Android could not read the downloaded APK.")
            if (packageInfo.packageName != appContext.packageName) {
                throw IOException("The downloaded APK is not a FreeNerf update.")
            }
            if (packageInfo.versionName != release.version) {
                throw IOException("The downloaded APK version does not match the release tag.")
            }
            val installedVersion = installedVersionCode()
                ?: throw IOException("Could not read the installed app version.")
            if (PackageInfoCompat.getLongVersionCode(packageInfo) <= installedVersion) {
                throw IOException("The downloaded APK is not newer than the installed app.")
            }
            val installedInfo = installedPackageInfo()
                ?: throw IOException("Could not read the installed app signing information.")
            if (signerDigests(packageInfo) != signerDigests(installedInfo)) {
                throw IOException("The update APK was not signed with this app’s release key.")
            }
            destination.delete()
            if (!temporary.renameTo(destination)) {
                throw IOException("Could not save the downloaded APK.")
            }
            return destination
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }

    private fun installedVersionCode(): Long? = try {
        val info = installedPackageInfo() ?: return null
        PackageInfoCompat.getLongVersionCode(info)
    } catch (failure: Exception) {
        _state.update { it.copy(error = failure.message ?: "Could not read the installed app version.") }
        null
    }

    private fun archiveInfo(file: File): PackageInfo? = try {
        @Suppress("DEPRECATION")
        appContext.packageManager.getPackageArchiveInfo(file.absolutePath, signingInfoFlags())
    } catch (_: Exception) {
        null
    }

    private fun installedPackageInfo(): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= 33) {
            appContext.packageManager.getPackageInfo(
                appContext.packageName,
                PackageManager.PackageInfoFlags.of(signingInfoFlags().toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(
                appContext.packageName,
                signingInfoFlags(),
            )
        }
    } catch (failure: Exception) {
        _state.update { it.copy(error = failure.message ?: "Could not read installed package information.") }
        null
    }

    private fun signerDigests(packageInfo: PackageInfo): Set<String> {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= 28) {
            packageInfo.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures ?: emptyArray()
        }
        if (signatures.isEmpty()) throw IOException("Could not verify the APK signing certificate.")
        return signatures.mapTo(mutableSetOf()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
    }

    @Suppress("DEPRECATION")
    private fun signingInfoFlags(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES

    private fun readHttpsText(url: String, maxBytes: Int): String {
        val connection = openConnection(
            url,
            API_READ_TIMEOUT_MS,
            mapOf(
                "Accept" to "application/vnd.github+json",
                "X-GitHub-Api-Version" to "2022-11-28",
                "User-Agent" to "FreeNerf-Android",
            ),
        )
        try {
            val response = connection.responseCode
            validateFinalUrl(connection.url.toString())
            if (response !in 200..299) {
                throw IOException("GitHub update check failed (HTTP $response).")
            }
            val declaredLength = connection.contentLengthLong
            if (declaredLength > maxBytes) throw IOException("GitHub returned an oversized response.")
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) throw IOException("GitHub returned an oversized response.")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(
        rawUrl: String,
        readTimeout: Int,
        headers: Map<String, String>,
    ): HttpURLConnection {
        var currentUrl = trustedGithubUrl(rawUrl)
        repeat(MAX_REDIRECTS + 1) { redirect ->
            val connection = (URL(currentUrl).openConnection() as? HttpURLConnection)
                ?: throw IOException("Could not open the GitHub connection.")
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = readTimeout
            connection.instanceFollowRedirects = false
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            val response = try {
                connection.responseCode
            } catch (failure: Exception) {
                connection.disconnect()
                throw failure
            }
            if (response !in REDIRECT_STATUS_CODES) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (redirect == MAX_REDIRECTS || location.isNullOrBlank()) {
                throw IOException("GitHub redirected the update request too many times.")
            }
            currentUrl = trustedGithubUrl(URL(URL(currentUrl), location).toString())
        }
        throw IOException("GitHub redirected the update request too many times.")
    }

    private fun trustedGithubUrl(rawUrl: String): String {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull()
            ?: throw IOException("GitHub returned an invalid download URL.")
        if (
            uri.scheme != "https" ||
            uri.host !in TRUSTED_GITHUB_HOSTS ||
            uri.userInfo != null ||
            uri.port !in setOf(-1, 443)
        ) {
            throw IOException("GitHub returned an untrusted update URL.")
        }
        return uri.toString()
    }

    private fun validateFinalUrl(rawUrl: String) {
        trustedGithubUrl(rawUrl)
    }

    private companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/IAmTerika/freenerf/releases/latest"
        const val PREFERENCES = "freenerf_updates"
        const val KEY_PENDING_APK = "pending_apk_path"
        const val KEY_SKIPPED_TAG = "skipped_release_tag"
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        const val CONNECT_TIMEOUT_MS = 15_000
        const val API_READ_TIMEOUT_MS = 20_000
        const val DOWNLOAD_READ_TIMEOUT_MS = 60_000
        const val DOWNLOAD_BUFFER_BYTES = 32 * 1024
        const val PROGRESS_UPDATE_BYTES = 256 * 1024
        const val MAX_RELEASE_JSON_BYTES = 2 * 1024 * 1024
        const val MAX_CHECKSUM_BYTES = 4096
        const val MAX_APK_BYTES = 200L * 1024 * 1024
        const val MAX_REDIRECTS = 5
        val REDIRECT_STATUS_CODES = 300..399
        val RELEASE_TAG_PATTERN = Regex("v?\\d{1,4}(?:\\.\\d{1,4}){1,3}")
        val TRUSTED_GITHUB_HOSTS = setOf(
            "api.github.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "github-releases.githubusercontent.com",
        )
    }
}

internal fun shouldCheckForUpdatesOnLaunch(
    autoCheckEnabled: Boolean,
    hasDeferredUpdate: Boolean,
): Boolean = autoCheckEnabled || hasDeferredUpdate

internal fun compareReleaseVersions(left: String, right: String): Int {
    val leftParts = left.split('.').map { it.toIntOrNull() ?: 0 }
    val rightParts = right.split('.').map { it.toIntOrNull() ?: 0 }
    for (index in 0 until maxOf(leftParts.size, rightParts.size)) {
        val comparison = leftParts.getOrElse(index) { 0 }
            .compareTo(rightParts.getOrElse(index) { 0 })
        if (comparison != 0) return comparison
    }
    return 0
}
