package com.example.updater

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

@JsonClass(generateAdapter = true)
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String = ""
)

enum class UpdateCheckStatus {
    IDLE,
    CHECKING,
    AVAILABLE,
    DOWNLOADING,
    NEEDS_INSTALL_PERMISSION,
    READY_TO_INSTALL,
    UP_TO_DATE,
    ERROR
}

data class UpdateUiState(
    val status: UpdateCheckStatus = UpdateCheckStatus.IDLE,
    val updateInfo: UpdateInfo? = null,
    val downloadProgressPercent: Int = 0,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 0f,
    val showDialog: Boolean = false,
    val isManualCheck: Boolean = false,
    val errorMessage: String? = null
)

class AppUpdateManager(
    private val appContext: Context,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var pendingInstallAfterPermission = false
    private var hasPerformedStartupCheck = false
    private var lastNotifiedVersionCode = -1

    fun checkOnStartupIfNeeded() {
        if (hasPerformedStartupCheck) return
        hasPerformedStartupCheck = true
        checkForUpdate(manual = false)
    }

    fun checkForUpdate(manual: Boolean) {
        val currentStatus = _uiState.value.status
        if (currentStatus == UpdateCheckStatus.CHECKING || currentStatus == UpdateCheckStatus.DOWNLOADING) {
            return
        }

        val url = BuildConfig.UPDATE_CHECK_URL.trim()
        if (!isConfiguredUpdateUrl(url)) {
            if (manual) {
                _uiState.update {
                    it.copy(
                        status = UpdateCheckStatus.UP_TO_DATE,
                        isManualCheck = true,
                        errorMessage = null
                    )
                }
            }
            return
        }

        checkJob?.cancel()
        checkJob = scope.launch {
            if (!hasInternetConnection()) {
                if (manual) {
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.ERROR,
                            isManualCheck = true,
                            errorMessage = "offline"
                        )
                    }
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.CHECKING,
                    isManualCheck = manual,
                    errorMessage = null
                )
            }

            val remote = fetchRemoteVersionInfo(url)
            if (remote == null) {
                _uiState.update {
                    if (manual) {
                        it.copy(
                            status = UpdateCheckStatus.ERROR,
                            isManualCheck = true,
                            errorMessage = "fetch_failed"
                        )
                    } else {
                        it.copy(status = UpdateCheckStatus.IDLE)
                    }
                }
                return@launch
            }

            if (isUpdateNewer(remote, BuildConfig.VERSION_CODE)) {
                postUpdateNotification(remote)
                _uiState.update {
                    it.copy(
                        status = UpdateCheckStatus.AVAILABLE,
                        updateInfo = remote,
                        downloadProgressPercent = 0,
                        downloadedMb = 0f,
                        totalMb = 0f,
                        showDialog = true,
                        isManualCheck = manual,
                        errorMessage = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        status = UpdateCheckStatus.UP_TO_DATE,
                        updateInfo = remote,
                        showDialog = false,
                        isManualCheck = manual,
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun startDownload(context: Context) {
        val info = _uiState.value.updateInfo ?: return
        if (_uiState.value.status == UpdateCheckStatus.DOWNLOADING) return

        downloadJob?.cancel()
        downloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.DOWNLOADING,
                    downloadProgressPercent = 0,
                    downloadedMb = 0f,
                    totalMb = 0f,
                    showDialog = true,
                    errorMessage = null
                )
            }

            val updatesDir = File(appContext.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
            updatesDir.listFiles()?.forEach { file -> file.delete() }

            val partFile = File(updatesDir, UPDATE_APK_PART_NAME)
            val finalFile = File(updatesDir, UPDATE_APK_NAME)

            val success = runCatching {
                val request = Request.Builder()
                    .url(info.apkUrl)
                    .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    val body = response.body ?: error("Empty response body")
                    val totalBytes = body.contentLength()
                    val totalMb = if (totalBytes > 0L) totalBytes / (1024f * 1024f) else 0f
                    var downloadedBytes = 0L
                    var lastPercent = -1

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read
                                val percent = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                } else {
                                    ((downloadedBytes / (512L * 1024L)).toInt() * 5).coerceIn(5, 95)
                                }
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    val downloadedMb = downloadedBytes / (1024f * 1024f)
                                    _uiState.update { state ->
                                        state.copy(
                                            status = UpdateCheckStatus.DOWNLOADING,
                                            downloadProgressPercent = percent,
                                            downloadedMb = downloadedMb,
                                            totalMb = totalMb
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    check(partFile.renameTo(finalFile)) { "Failed to finalize APK file" }

                    val finalMb = finalFile.length() / (1024f * 1024f)
                    _uiState.update { state ->
                        state.copy(
                            downloadProgressPercent = 100,
                            downloadedMb = finalMb,
                            totalMb = if (state.totalMb > 0f) state.totalMb else finalMb
                        )
                    }
                }
                true
            }.getOrElse { throwable ->
                if (throwable is CancellationException) throw throwable
                partFile.delete()
                finalFile.delete()
                false
            }

            if (success) {
                withContext(Dispatchers.Main) {
                    installDownloadedApk(context)
                }
            } else {
                _uiState.update {
                    it.copy(
                        status = UpdateCheckStatus.ERROR,
                        showDialog = true,
                        errorMessage = "download_failed"
                    )
                }
            }
        }
    }

    fun installDownloadedApk(context: Context) {
        val apkFile = File(File(appContext.cacheDir, UPDATES_DIR_NAME), UPDATE_APK_NAME)
        if (!apkFile.exists()) {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.AVAILABLE,
                    downloadProgressPercent = 0,
                    showDialog = true
                )
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallAfterPermission = true
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.NEEDS_INSTALL_PERMISSION,
                    showDialog = true
                )
            }
            openInstallPermissionSettings(context)
            return
        }

        pendingInstallAfterPermission = false
        _uiState.update {
            it.copy(
                status = UpdateCheckStatus.READY_TO_INSTALL,
                showDialog = true
            )
        }

        val apkUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launcherContext = context.findHostActivity() ?: appContext
        runCatching {
            launcherContext.startActivity(installIntent)
        }.onFailure {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.ERROR,
                    showDialog = true,
                    errorMessage = "install_launch_failed"
                )
            }
        }
    }

    fun onHostResumed(context: Context) {
        if (!pendingInstallAfterPermission) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            appContext.packageManager.canRequestPackageInstalls()
        ) {
            installDownloadedApk(context)
        }
    }

    fun dismissDialog() {
        if (_uiState.value.status == UpdateCheckStatus.DOWNLOADING) return
        pendingInstallAfterPermission = false
        _uiState.update {
            it.copy(showDialog = false)
        }
    }

    fun openDialogFromNotification() {
        val current = _uiState.value
        if (current.updateInfo != null && isUpdateNewer(current.updateInfo, BuildConfig.VERSION_CODE)) {
            _uiState.update { it.copy(showDialog = true) }
        } else {
            checkForUpdate(manual = true)
        }
    }

    private fun createUpdatesNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(UPDATES_CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    UPDATES_CHANNEL_ID,
                    appContext.getString(R.string.notification_channel_updates),
                    NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun postUpdateNotification(info: UpdateInfo) {
        if (lastNotifiedVersionCode == info.versionCode) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            createUpdatesNotificationChannel()
            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATE_DIALOG, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                UPDATE_NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(appContext, UPDATES_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_sonara_notification)
                .setContentTitle(appContext.getString(R.string.update_notification_title, info.versionName))
                .setContentText(appContext.getString(R.string.update_notification_body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            NotificationManagerCompat.from(appContext).notify(UPDATE_NOTIFICATION_ID, notification)
            lastNotifiedVersionCode = info.versionCode
        }
    }

    private fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}")
        )
        val hostActivity = context.findHostActivity()
        if (hostActivity != null) {
            runCatching { hostActivity.startActivity(intent) }
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(intent) }
        }
    }

    private fun fetchRemoteVersionInfo(url: String): UpdateInfo? {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val bodyStr = response.body?.string() ?: return@runCatching null
                parseUpdateInfo(bodyStr)
            }
        }.getOrNull()
    }

    private fun hasInternetConnection(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    companion object {
        const val UPDATES_CHANNEL_ID = "sonara_updates"
        const val EXTRA_OPEN_UPDATE_DIALOG = "com.example.sonara.OPEN_UPDATE_DIALOG"
        private const val UPDATE_NOTIFICATION_ID = 2042
        private const val UPDATES_DIR_NAME = "updates"
        private const val UPDATE_APK_NAME = "sonara-update.apk"
        private const val UPDATE_APK_PART_NAME = "sonara-update.apk.part"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val PLACEHOLDER_OWNER = "YOUR_GITHUB_USERNAME"

        private val moshi: Moshi by lazy {
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
        }

        private val updateInfoAdapter by lazy {
            moshi.adapter(UpdateInfo::class.java)
        }

        fun isConfiguredUpdateUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.isNotEmpty() &&
                !trimmed.contains(PLACEHOLDER_OWNER) &&
                trimmed.startsWith("https://")
        }

        fun parseUpdateInfo(rawJson: String): UpdateInfo? {
            return runCatching {
                updateInfoAdapter.fromJson(rawJson)?.takeIf {
                    it.versionCode > 0 && it.versionName.isNotBlank() && it.apkUrl.isNotBlank()
                }
            }.getOrNull()
        }

        fun isUpdateNewer(remote: UpdateInfo, currentVersionCode: Int): Boolean {
            return remote.versionCode > currentVersionCode && remote.apkUrl.startsWith("https://")
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
