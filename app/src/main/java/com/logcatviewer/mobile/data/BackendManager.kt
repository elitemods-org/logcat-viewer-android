package com.logcatviewer.mobile.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku

data class BackendStatus(
    val kind: BackendKind = BackendKind.APP_ONLY,
    val detail: String = "Detecting log access…",
    val needsShizukuPermission: Boolean = false,
    val shizukuRunning: Boolean = false,
    val uid: Int = -1,
    val detecting: Boolean = false,
)

/**
 * Chooses the best available logcat backend:
 *   1. root (`su`)
 *   2. Shizuku user service (shell or root)
 *   3. READ_LOGS granted through adb
 *   4. app-only fallback
 */
object BackendManager {
    private const val TAG = "LogCatViewer"
    private const val SHIZUKU_PERMISSION_REQUEST = 4242
    private const val SHIZUKU_PACKAGE = "moe.shizuku.manager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _status = MutableStateFlow(
        BackendStatus(detail = "Detecting log access…", detecting = true),
    )
    val status: StateFlow<BackendStatus> = _status.asStateFlow()

    @Volatile
    private var backend: ShellBackend? = null

    @Volatile
    private var rootProbe: Boolean? = null

    @Volatile
    private var initialized = false

    private lateinit var appContext: Context

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        scope.launch { detect(appContext) }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        val current = backend
        if (current is ShizukuBackend) {
            runCatching { current.close() }
            backend = null
        }
        _status.value = _status.value.copy(
            detail = "Shizuku stopped. Start Shizuku again to read all logs.",
            shizukuRunning = false,
            needsShizukuPermission = false,
            detecting = false,
        )
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            scope.launch { detect(appContext) }
        } else {
            _status.value = _status.value.copy(
                detail = "Shizuku permission denied",
                needsShizukuPermission = true,
                detecting = false,
            )
        }
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        } catch (_: Throwable) {
            // Shizuku/sui is not installed; the app still runs in app-only mode.
        }
    }

    suspend fun detect(context: Context, forceRoot: Boolean = false): BackendStatus =
        mutex.withLock {
            Log.i(
                TAG,
                "detect start forceRoot=$forceRoot cachedRoot=$rootProbe " +
                    "kind=${_status.value.kind}",
            )
            _status.value = _status.value.copy(
                detail = "Detecting log access…",
                detecting = true,
            )
            val previous = backend

            // 1. root. Use the cached result to select RootBackend as well;
            // otherwise a second detect (application callback + session start)
            // skips the probe and overwrites a working ROOT backend with the
            // app-only fallback.
            val rootAvailable = if (forceRoot) {
                RootBackend.probe().also { rootProbe = it }
            } else {
                val cached = rootProbe
                if (cached != null) cached else RootBackend.probe().also { rootProbe = it }
            }
            if (rootAvailable) {
                if (previous !is RootBackend) previous?.close()
                val root = RootBackend()
                backend = root
                Log.i(TAG, "detect -> ROOT")
                return@withLock BackendStatus(
                    kind = BackendKind.ROOT,
                    detail = "su available — full logcat access",
                    uid = 0,
                ).also { _status.value = it }
            }
            Log.i(TAG, "detect: root not available")

            // 2. Shizuku
            val shizukuRunning = shizukuIsRunning()
            var needsShizukuPermission = false
            if (shizukuRunning) {
                val granted = shizukuPermissionGranted()
                if (!granted) {
                    // Keep using READ_LOGS/app-only until the user grants
                    // Shizuku access; the banner offers the Grant action.
                    needsShizukuPermission = true
                } else {
                    val shizuku = ShizukuBackend.connect(context)
                    if (shizuku != null) {
                        if (previous !== shizuku) runCatching { previous?.close() }
                        backend = shizuku
                        val identity = if (shizuku.remoteUid == 0) "root" else "shell"
                        return@withLock BackendStatus(
                            kind = BackendKind.SHIZUKU,
                            detail = "Shizuku ($identity) — full logcat access",
                            shizukuRunning = true,
                            uid = shizuku.remoteUid,
                        ).also { _status.value = it }
                    }
                }
            }

            // 3. READ_LOGS granted through adb
            val readLogsGranted = context.checkSelfPermission(Manifest.permission.READ_LOGS) ==
                PackageManager.PERMISSION_GRANTED
            if (readLogsGranted) {
                if (previous !is LocalBackend || previous.kind != BackendKind.READ_LOGS) {
                    previous?.close()
                }
                val local = LocalBackend(BackendKind.READ_LOGS)
                backend = local
                return@withLock BackendStatus(
                    kind = BackendKind.READ_LOGS,
                    detail = "READ_LOGS granted via adb — full logcat access",
                    shizukuRunning = shizukuRunning,
                    needsShizukuPermission = needsShizukuPermission,
                ).also { _status.value = it }
            }

            // 4. app-only fallback
            if (previous !is LocalBackend || previous.kind != BackendKind.APP_ONLY) {
                previous?.close()
            }
            val local = LocalBackend(BackendKind.APP_ONLY)
            backend = local
            Log.i(TAG, "detect -> APP_ONLY")
            BackendStatus(
                kind = BackendKind.APP_ONLY,
                detail = "No root or Shizuku. Only this app's own logs are visible. " +
                    "Install Shizuku or grant READ_LOGS through adb.",
                shizukuRunning = shizukuRunning,
                needsShizukuPermission = needsShizukuPermission,
            ).also { _status.value = it }
        }

    /**
     * Returns a usable backend, re-detecting when the current one (for example
     * a Shizuku user service) died.
     */
    suspend fun get(context: Context): ShellBackend? {
        val current = backend
        if (current != null && current.isHealthy()) return current
        repeat(3) {
            detect(context)
            val candidate = backend
            if (candidate != null && candidate.isHealthy()) return candidate
            delay(350)
        }
        return backend?.takeIf { it.isHealthy() }
    }

    fun reset() {
        backend?.let { runCatching { it.close() } }
        backend = null
        rootProbe = null
    }

    fun requestShizukuPermission() {
        _status.value = _status.value.copy(
            detail = "Waiting for Shizuku permission…",
            needsShizukuPermission = true,
        )
        try {
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST)
        } catch (exception: Throwable) {
            _status.value = _status.value.copy(
                detail = "Could not request Shizuku permission: ${exception.message}",
                detecting = false,
            )
        }
    }

    fun shizukuIsRunning(): Boolean = try {
        Shizuku.pingBinder() && !Shizuku.isPreV11()
    } catch (_: Throwable) {
        false
    }

    private fun shizukuPermissionGranted(): Boolean = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun shizukuInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: Exception) {
        false
    }

    fun openShizuku(context: Context): Boolean = try {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (intent == null) {
            false
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }
    } catch (_: Exception) {
        false
    }
}
