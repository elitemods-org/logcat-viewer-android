package com.logcatviewer.mobile.data

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.logcatviewer.mobile.BuildConfig
import com.logcatviewer.mobile.LogcatUserService
import com.logcatviewer.mobile.ShizukuLogcatClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import java.util.UUID

/**
 * Logcat backend backed by a Shizuku user service. The service runs as shell
 * (uid 2000) or root, streams logcat through a pipe and executes short shell
 * commands such as ps/logcat -d.
 */
class ShizukuBackend private constructor(
    private val service: ShizukuLogcatClient,
    private val connection: ServiceConnection,
    private val args: Shizuku.UserServiceArgs,
    val remoteUid: Int,
) : ShellBackend {
    override val kind: BackendKind = BackendKind.SHIZUKU

    @Volatile
    private var closed = false

    override fun exec(command: String, timeoutMs: Long): ShellResult {
        ensureUsable()
        return try {
            val raw = service.exec(command)
            val newline = raw.indexOf('\n')
            if (newline < 0) {
                ShellResult(-1, raw)
            } else {
                val code = raw.substring(0, newline)
                    .removePrefix("EXIT:")
                    .toIntOrNull() ?: -1
                ShellResult(code, raw.substring(newline + 1))
            }
        } catch (exception: Exception) {
            throw ShellException("Shizuku command failed: ${exception.message}")
        }
    }

    override fun openStream(command: String): CloseableStream {
        ensureUsable()
        return try {
            val descriptor: ParcelFileDescriptor = service.startLogcat(command)
            val input = ParcelFileDescriptor.AutoCloseInputStream(descriptor)
            CloseableStream(input) {
                runCatching { service.stopLogcat() }
            }
        } catch (exception: Exception) {
            throw ShellException("Could not start logcat through Shizuku: ${exception.message}")
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { service.stopLogcat() }
        runCatching { Shizuku.unbindUserService(args, connection, true) }
    }

    override fun isHealthy(): Boolean {
        if (closed) return false
        return try {
            Shizuku.pingBinder() && service.pingBinder()
        } catch (_: Exception) {
            false
        }
    }

    private fun ensureUsable() {
        if (!isHealthy()) throw ShellException("Shizuku service is not available")
    }

    companion object {
        suspend fun connect(context: Context): ShizukuBackend? = withContext(Dispatchers.IO) {
            try {
                if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return@withContext null
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    return@withContext null
                }

                val binderResult = CompletableDeferred<IBinder?>()
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (binder != null && binder.pingBinder()) {
                            binderResult.complete(binder)
                        } else {
                            binderResult.complete(null)
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        if (!binderResult.isCompleted) binderResult.complete(null)
                    }
                }
                val args = Shizuku.UserServiceArgs(
                    ComponentName(context.packageName, LogcatUserService::class.java.name),
                )
                    .daemon(false)
                    .processNameSuffix("logcat")
                    .debuggable(false)
                    .tag("logcat-${UUID.randomUUID().toString().take(8)}")
                    .version(BuildConfig.VERSION_CODE)

                Shizuku.bindUserService(args, connection)
                val binder = withTimeout(12_000) { binderResult.await() }
                    ?: return@withContext null
                val service = ShizukuLogcatClient(binder)
                val uid = runCatching { service.uid }.getOrDefault(-1)
                ShizukuBackend(service, connection, args, uid)
            } catch (_: Exception) {
                null
            }
        }
    }
}
