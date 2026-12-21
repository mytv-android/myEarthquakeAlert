package com.github.mytv.myearthquakealert.update

import android.app.Activity
import android.app.ActivityManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.StrictMode
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.github.mytv.myearthquakealert.data.model.UpdateInfo
import com.github.mytv.myearthquakealert.service.ActiveAlertHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 安装 (design §8): PackageInstaller session install of a verified package. The session
 * result arrives at [InstallStatusReceiver]: the system's confirmation screen is launched
 * (or announced by a notification when the app is not in front), success needs nothing —
 * the process is replaced and MY_PACKAGE_REPLACED restores monitoring — and failures map to
 * [UpdateFailure] messages.
 */
object SessionInstaller {
    private const val TAG = "SessionInstaller"
    private const val APK_MIME = "application/vnd.android.package-archive"
    /** Cache subdirectory declared in res/xml/file_paths.xml. */
    private const val SHARE_DIR = "install"
    /** Suffix of the provider authority declared in AndroidManifest.xml. */
    private const val FILE_PROVIDER_SUFFIX = ".fileprovider"
    private val EXPORTED_APK = Regex("""myEarthquakeAlert-\d+\.apk""")
    const val ACTION_STATUS = "com.github.mytv.myearthquakealert.action.INSTALL_STATUS"
    const val EXTRA_VERSION_CODE = "version_code"
    const val EXTRA_VERSION_NAME = "version_name"
    const val EXTRA_APK_PATH = "apk_path"

    sealed interface Status {
        data object Idle : Status
        /** 安装未知应用 is not granted yet (Android 8+); the page explains it first. */
        data class NeedsPermission(val info: UpdateInfo) : Status
        /** The session is committed; [confirm] is the system confirmation screen once asked for. */
        data class Installing(val info: UpdateInfo, val confirm: Intent? = null) : Status
        /** The package went to the ROM's own installer, which installs it as itself. */
        data class WaitingExternal(val info: UpdateInfo, val automatic: Boolean = false) : Status
        data class Failed(val info: UpdateInfo?, val failure: UpdateFailure, val detail: String?) : Status
        data object Succeeded : Status
    }

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()
    private val sessionMutex = Mutex()

    /** The session this process is waiting on; status callbacks of any other session are ignored. */
    @Volatile private var activeSessionId: Int? = null

    /** 一次安装只兜底一次: set when the ROM installer replaced a failed session. */
    @Volatile private var fallbackTried = false
    /** A failed session that fell back while this app was in the background: launched on resume. */
    @Volatile private var fallbackPending: FallbackRequest? = null
    private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class FallbackRequest(val apk: File, val info: UpdateInfo)

    /**
     * Android 12 以下 PackageInstaller 会话必然要求用户确认，而部分电视 ROM 的安装包管理器
     * 不处理系统给出的确认 Intent（如 CONFIRM_INSTALL）；先交给 ROM 自带安装器更稳妥。
     */
    fun preferSystemInstallerBeforeSession(sdkInt: Int): Boolean =
        sdkInt < Build.VERSION_CODES.S

    /** A new download or a new 立即安装 starts a fresh fallback allowance. */
    fun resetFallback() {
        fallbackTried = false
        fallbackPending = null
    }

    /** Whether this app may install packages (always true before Android 8, where the system asks). */
    fun canRequestInstalls(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /**
     * Android 12+ can omit its confirmation only when this app is already the installer of
     * record. This is an expectation, not a guarantee: OEM policy may still ask the user.
     */
    @Suppress("DEPRECATION")
    fun silentInstallExpected(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()
        return installer == context.packageName
    }

    /**
     * Opens a page that grants 安装未知应用: this app's own page, the global 未知来源 switch
     * (the only one many TV ROMs register), or the app's details page. False when none opens.
     */
    fun openInstallPermissionSettings(context: Context): Boolean {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
        fun launch(intent: Intent): Boolean = runCatching {
            val launchIntent = if (context is Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        }.isSuccess
        return candidates.any { launch(it) }
    }

    /**
     * 兜底: hands the verified package to the ROM's own installer. Some TV ROMs never register
     * the 安装未知应用 pages, so this app can never hold the appop; their installer runs with
     * its own identity and installs the update anyway. The FileProvider content:// URI is tried
     * first, then a file:// URI for ROMs that reject the provider form. No package is exported
     * for a file manager, and a failed launch leaves the verified package ready for retry.
     */
    suspend fun installExternally(context: Context, apk: File, info: UpdateInfo, automatic: Boolean = false): Boolean {
        val app = context.applicationContext
        val versionLabel = "${info.versionName}.${info.versionCode}"
        if (!apk.isFile) {
            _status.value = Status.Failed(info, UpdateFailure.FILE_MISSING, null)
            UpdateNotifications.showInstallFailed(app, versionLabel, failureMessage(app, UpdateFailure.FILE_MISSING, null))
            return false
        }

        // STAGE_WAITING_INSTALLER: record the hand-off before launching, and dismiss the
        // 安装未知应用 notification (it uses ID_FAILED) now that permission is no longer the next step.
        _status.value = Status.WaitingExternal(info, automatic)
        UpdateNotifications.cancel(app, UpdateNotifications.ID_FAILED, UpdateNotifications.ID_READY)
        withContext(Dispatchers.IO) { deleteExportedCopy(app) }

        if (handOffToSystemInstaller(app, apk)) return true

        _status.value = Status.Failed(info, UpdateFailure.NO_INSTALLER, null)
        UpdateNotifications.showInstallFailed(app, versionLabel, failureMessage(app, UpdateFailure.NO_INSTALLER, null))
        return false
    }

    private suspend fun handOffToSystemInstaller(app: Context, apk: File): Boolean {
        val shared = withContext(Dispatchers.IO) { runCatching { stageForSharing(app, apk) }.getOrNull() }
        val uri = shared?.let {
            runCatching { FileProvider.getUriForFile(app, app.packageName + FILE_PROVIDER_SUFFIX, it) }.getOrNull()
        }
        if (uri != null && launchSystemInstaller(app, uri, grantReadUriPermission = true)) return true

        // Last resort for TV ROMs that do not accept content:// installer intents. Android N+
        // otherwise kills the process when a file URI leaves the app, so clear the VmPolicy first.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        }
        return launchSystemInstaller(app, Uri.fromFile(apk), grantReadUriPermission = false)
    }

    /**
     * Android 12 以下优先交给 ROM 安装器：会话必然要求确认，而个别电视 ROM 的安装器不处理
     * 系统给出的确认 Intent。拉起失败时返回 false，由调用方继续走 PackageInstaller 会话。
     */
    suspend fun installWithSystemInstallerFirst(context: Context, apk: File, info: UpdateInfo): Boolean {
        val app = context.applicationContext
        if (!preferSystemInstallerBeforeSession(Build.VERSION.SDK_INT)) return false
        if (!isInForeground() || !canRequestInstalls(app) || !apk.isFile) return false
        if (!handOffToSystemInstaller(app, apk)) return false
        _status.value = Status.WaitingExternal(info, automatic = false)
        UpdateNotifications.cancel(app, UpdateNotifications.ID_FAILED, UpdateNotifications.ID_READY)
        withContext(Dispatchers.IO) { deleteExportedCopy(app) }
        return true
    }

    /**
     * The system asked for confirmation but the returned Intent cannot be launched on this ROM.
     * Hand the verified package to the ROM installer instead; returns false when there is no
     * usable package/permission or a fallback was already spent.
     */
    fun startFallbackAfterConfirmationFailure(context: Context, apk: File?, info: UpdateInfo?): Boolean {
        if (info == null || apk == null || !apk.isFile || fallbackTried || !canRequestInstalls(context)) {
            return false
        }
        UpdateNotifications.cancel(context, UpdateNotifications.ID_CONFIRM)
        if (isInForeground() && ActiveAlertHolder.activeAlert.value == null) {
            startFallback(context.applicationContext, apk, info)
        } else {
            fallbackPending = FallbackRequest(apk, info)
            _status.value = Status.Installing(info)
        }
        return true
    }

    /** A copy in the declared cache directory, which is what the FileProvider exposes. */
    private fun stageForSharing(context: Context, apk: File): File {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val target = File(dir, apk.name)
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        if (!target.isFile || target.length() != apk.length()) apk.copyTo(target, overwrite = true)
        return target
    }

    /** Removes APK copies exported by older builds for the abandoned file-manager fallback. */
    private fun deleteExportedCopy(context: Context) {
        val dir = context.getExternalFilesDir(null) ?: return
        dir.listFiles()?.forEach { file -> if (EXPORTED_APK.matches(file.name)) file.delete() }
    }

    @Suppress("DEPRECATION")
    private fun launchSystemInstaller(context: Context, uri: Uri, grantReadUriPermission: Boolean): Boolean {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            if (grantReadUriPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0
        val intents = listOf(Intent(Intent.ACTION_VIEW), Intent(Intent.ACTION_INSTALL_PACKAGE)).map { intent ->
            intent.setDataAndType(uri, APK_MIME).addFlags(flags)
        }
        // startActivity itself is not filtered by Android 11 package visibility (resolveActivity
        // is), so the ActivityNotFoundException is the only reliable "nothing handles this".
        for (intent in intents) {
            val launched = runCatching { context.startActivity(intent) }
                .onFailure { Log.w(TAG, "cannot launch the system installer", it) }
                .isSuccess
            if (launched) return true
        }
        return false
    }

    /** Drops sessions left by an earlier attempt, e.g. after process death while confirming. */
    suspend fun abandonStaleSessions(context: Context) {
        sessionMutex.withLock {
            if (_status.value is Status.Installing) return
            abandonSessionsNow(context)
        }
    }

    private fun abandonSessionsNow(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val active = activeSessionId
        runCatching {
            val installer = context.packageManager.packageInstaller
            installer.mySessions.forEach {
                if (it.sessionId != active) runCatching { installer.abandonSession(it.sessionId) }
            }
        }
    }

    fun reset() {
        activeSessionId = null
        _status.value = Status.Idle
    }

    /** A failure found before a session was created (e.g. the stored package changed). */
    fun fail(context: Context, info: UpdateInfo, failure: UpdateFailure) {
        _status.value = Status.Failed(info, failure, null)
        UpdateNotifications.showInstallFailed(
            context,
            "${info.versionName}.${info.versionCode}",
            failureMessage(context, failure, null),
        )
    }

    /** Writes [apk] into a new session and commits it. */
    suspend fun install(context: Context, apk: File, info: UpdateInfo) {
        val app = context.applicationContext
        resetFallback()
        if (!canRequestInstalls(app)) {
            _status.value = Status.NeedsPermission(info)
            UpdateNotifications.showInstallPermission(app, "${info.versionName}.${info.versionCode}")
            return
        }
        if (_status.value is Status.Installing) return
        _status.value = Status.Installing(info)
        val result = withContext(Dispatchers.IO) {
            sessionMutex.withLock { runCatching { commit(app, apk, info) } }
        }
        result.exceptionOrNull()?.let { error ->
            Log.w(TAG, "session install failed", error)
            val failure = (error as? UpdateException)?.failure ?: UpdateFailure.INSTALL_FAILED
            val detail = (error as? UpdateException)?.detail ?: error.message
            _status.value = Status.Failed(info, failure, detail)
            UpdateNotifications.showInstallFailed(
                app,
                "${info.versionName}.${info.versionCode}",
                failureMessage(app, failure, detail),
            )
        }
    }

    private fun commit(context: Context, apk: File, info: UpdateInfo) {
        if (!apk.isFile) throw UpdateException(UpdateFailure.FILE_MISSING)
        val installer = context.packageManager.packageInstaller
        // Sessions left by an earlier attempt (process died while waiting for confirmation).
        abandonSessionsNow(context)

        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) setInstallReason(android.content.pm.PackageManager.INSTALL_REASON_USER)
            // Updating ourselves as installer of record needs no second confirmation (Android 12+).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
        }
        val sessionId = installer.createSession(params)
        activeSessionId = sessionId
        try {
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("base.apk", 0, apk.length()).use { output ->
                        input.copyTo(output, 64 * 1024)
                        session.fsync(output)
                    }
                }
                session.commit(statusSender(context, sessionId, info, apk))
            }
        } catch (error: Exception) {
            if (activeSessionId == sessionId) activeSessionId = null
            runCatching { installer.abandonSession(sessionId) }
            throw error
        }
    }

    private fun statusSender(context: Context, sessionId: Int, info: UpdateInfo, apk: File) =
        PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(context, InstallStatusReceiver::class.java)
                .setAction(ACTION_STATUS)
                .putExtra(EXTRA_VERSION_CODE, info.versionCode)
                .putExtra(EXTRA_VERSION_NAME, info.versionName)
                .putExtra(EXTRA_APK_PATH, apk.absolutePath),
            // The installer fills in the status extras, so the intent must stay mutable.
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
        ).intentSender

    /** Launches the pending confirmation screen again (「继续安装」). */
    fun launchConfirm(context: Context): Boolean {
        val confirm = (status.value as? Status.Installing)?.confirm ?: return false
        return runCatching { context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w(TAG, "cannot open the install confirmation", it) }
            .isSuccess
    }

    internal fun onStatus(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        // A session this process replaced (an earlier attempt abandoned by a new install) reports
        // ABORTED afterwards; taking it as the current result would fail the live session.
        if (sessionId >= 0 && sessionId != activeSessionId) {
            Log.i(TAG, "ignoring status $status of replaced session $sessionId")
            return
        }
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) activeSessionId = null

        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty()
        val versionCode = intent.getLongExtra(EXTRA_VERSION_CODE, 0L)
        val versionLabel = if (versionName.isNotBlank() && versionCode > 0L) "$versionName.$versionCode" else versionName
        val apk = intent.getStringExtra(EXTRA_APK_PATH)?.let(::File)?.takeIf { it.isFile }
        val info = when (val current = _status.value) {
            is Status.Installing -> current.info
            is Status.NeedsPermission -> current.info
            is Status.Failed -> current.info
            else -> null
        }?.takeIf { it.versionCode == versionCode }
        Log.i(TAG, "install status $status ${message.orEmpty()}")
        UpdateNotifications.cancel(context, UpdateNotifications.ID_CONFIRM)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = confirmIntent(intent) ?: run {
                    _status.value = Status.Failed(info, UpdateFailure.INSTALL_FAILED, message)
                    UpdateNotifications.showInstallFailed(
                        context,
                        versionLabel,
                        failureMessage(context, UpdateFailure.INSTALL_FAILED, message),
                    )
                    return
                }
                if (info != null) _status.value = Status.Installing(info, confirm)
                // Never put the installer over an alert; the page keeps 「继续安装」.
                if (ActiveAlertHolder.activeAlert.value != null) return
                // Keep a notification fallback even if a foreground launch is silently denied.
                UpdateNotifications.showConfirm(context, versionLabel, Intent(confirm))
                val launched = isInForeground() && runCatching {
                    context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                if (launched) {
                    UpdateNotifications.cancel(context, UpdateNotifications.ID_CONFIRM)
                    return
                }
                if (!startFallbackAfterConfirmationFailure(context, apk, info)) {
                    val detail = "系统安装确认界面无法打开"
                    _status.value = Status.Failed(info, UpdateFailure.INSTALL_FAILED, detail)
                    UpdateNotifications.showInstallFailed(
                        context,
                        versionLabel,
                        failureMessage(context, UpdateFailure.INSTALL_FAILED, detail),
                    )
                }
            }
            PackageInstaller.STATUS_SUCCESS -> _status.value = Status.Succeeded
            else -> {
                val failure = failureOf(status)
                when {
                    status == PackageInstaller.STATUS_FAILURE_BLOCKED && !canRequestInstalls(context) -> {
                        if (info != null) _status.value = Status.NeedsPermission(info)
                        UpdateNotifications.showInstallPermission(context, versionLabel)
                    }
                    shouldFallback(status, canRequestInstalls(context)) && info != null && apk != null && !fallbackTried -> {
                        if (isInForeground() && ActiveAlertHolder.activeAlert.value == null) {
                            startFallback(context, apk, info)
                        } else {
                            // startActivity from the background is refused: continue on resume.
                            fallbackPending = FallbackRequest(apk, info)
                            _status.value = Status.Installing(info)
                        }
                    }
                    else -> {
                        _status.value = Status.Failed(info, failure, message)
                        UpdateNotifications.showInstallFailed(context, versionLabel, failureMessage(context, failure, message))
                    }
                }
            }
        }
    }

    private fun startFallback(context: Context, apk: File, info: UpdateInfo) {
        if (fallbackTried) return
        fallbackTried = true
        fallbackScope.launch { installExternally(context.applicationContext, apk, info, automatic = true) }
    }

    /**
     * Back in the foreground (ON_RESUME): launches a fallback that the failure callback could
     * only record. Returns true when it took over, including while an alert holds it back.
     */
    fun resumePendingFallback(context: Context): Boolean {
        fallbackPending ?: return false
        if (ActiveAlertHolder.activeAlert.value != null) return true
        val pending = fallbackPending ?: return false
        fallbackPending = null
        if (!canRequestInstalls(context)) return false
        startFallback(context.applicationContext, pending.apk, pending.info)
        return true
    }

    /**
     * Which session results fall back to the ROM installer: a cancelled/generic failure or a
     * blocked one, while this app may still request installs (otherwise BLOCKED belongs on the
     * permission card). Package/device problems (INVALID, CONFLICT, STORAGE, INCOMPATIBLE)
     * would fail in every installer, so they keep their own message.
     */
    fun shouldFallback(status: Int, canRequestInstalls: Boolean): Boolean =
        canRequestInstalls && canFallbackOn(status)

    fun canFallbackOn(status: Int): Boolean = when (status) {
        PackageInstaller.STATUS_FAILURE_ABORTED, PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_FAILURE_BLOCKED -> true
        else -> false
    }

    private fun failureMessage(context: Context, failure: UpdateFailure, detail: String?): String =
        if (failure.hasArgument) {
            context.getString(failure.message, detail.orEmpty())
        } else {
            context.getString(failure.message)
        }

    fun failureOf(status: Int): UpdateFailure = when (status) {
        PackageInstaller.STATUS_FAILURE_BLOCKED -> UpdateFailure.INSTALL_BLOCKED
        PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateFailure.INSTALL_ABORTED
        PackageInstaller.STATUS_FAILURE_INVALID -> UpdateFailure.INSTALL_INVALID
        PackageInstaller.STATUS_FAILURE_CONFLICT -> UpdateFailure.INSTALL_CONFLICT
        PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateFailure.INSTALL_STORAGE
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> UpdateFailure.INSTALL_INCOMPATIBLE
        STATUS_FAILURE_TIMEOUT -> UpdateFailure.INSTALL_TIMEOUT
        else -> UpdateFailure.INSTALL_FAILED
    }

    /** PackageInstaller.STATUS_FAILURE_TIMEOUT (API 34). */
    private const val STATUS_FAILURE_TIMEOUT = 8

    @Suppress("DEPRECATION")
    private fun confirmIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    private fun isInForeground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}

/** Receives the PackageInstaller session result (manifest-registered, not exported). */
class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SessionInstaller.ACTION_STATUS) return
        SessionInstaller.onStatus(context.applicationContext, intent)
    }
}
