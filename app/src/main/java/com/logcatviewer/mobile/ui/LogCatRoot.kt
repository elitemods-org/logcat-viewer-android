package com.logcatviewer.mobile.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.logcatviewer.mobile.ui.theme.TextPrimary
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun LogCatRoot(vm: LogcatViewModel) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            snackbar.showSnackbar(message)
        }
    }

    var exportFull by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) vm.exportTo(uri, exportFull)
    }
    val recordLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-log"),
    ) { uri ->
        if (uri != null) vm.startRecording(uri)
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbar.showSnackbar(
                    "Notification permission denied — the stream still runs in the foreground",
                )
            }
        }
    }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(Unit) {
        ensureNotificationPermission()
    }

    val deviceToken = vm.stats.device.fileToken()
    val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    fun defaultExportName(full: Boolean): String {
        val now = LocalDateTime.now().format(stamp)
        return if (full) {
            "logcat_${deviceToken}_${now}_full.txt"
        } else {
            "logcat_${deviceToken}_${now}.txt"
        }
    }
    fun defaultRecordName(): String =
        "record_${deviceToken}_${LocalDateTime.now().format(stamp)}.log"

    fun launchExport(full: Boolean) {
        exportFull = full
        exportLauncher.launch(defaultExportName(full))
    }

    fun launchRecording() {
        recordLauncher.launch(defaultRecordName())
    }

    val hasOverlay = vm.showSettings || vm.showAbout || vm.showPackages || vm.showFilters ||
        vm.showCrashes || vm.contextEntry != null || vm.crashDetailId != null
    BackHandler(enabled = hasOverlay) {
        when {
            vm.crashDetailId != null -> vm.closeCrashDetail()
            vm.contextEntry != null -> vm.closeContextMenu()
            vm.showCrashes -> vm.closeCrashPanel()
            vm.showFilters -> vm.closeFilters()
            vm.showPackages -> vm.closePackagePicker()
            vm.showAbout -> vm.closeAbout()
            vm.showSettings -> vm.closeSettings()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (vm.showAbout) {
            AboutScreen(vm)
        } else if (vm.showSettings) {
            SettingsScreen(vm)
        } else {
            LogcatScreen(
                vm = vm,
                onStart = {
                    ensureNotificationPermission()
                    vm.startStreaming()
                },
                onStop = vm::stopStreaming,
                onExportVisible = { launchExport(false) },
                onExportFull = { launchExport(true) },
                onRecord = {
                    if (vm.stats.recording) vm.stopRecording() else launchRecording()
                },
            )
        }

        if (vm.showPackages) {
            PackagePickerScreen(vm)
        }

        if (vm.crashDetailId != null) {
            CrashDetailOverlay(vm)
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(12.dp),
        ) { data ->
            androidx.compose.material3.Snackbar(
                snackbarData = data,
                containerColor = com.logcatviewer.mobile.ui.theme.Card,
                contentColor = TextPrimary,
            )
        }

        vm.pendingHiddenCrash?.let {
            ConfirmOverlay(
                title = "Crash hidden by filters",
                text = "This crash is hidden by the current filters. Reset all filters " +
                    "and jump to it?",
                confirmLabel = "Reset and jump",
                onConfirm = vm::confirmJumpToHiddenCrash,
                onDismiss = vm::dismissHiddenCrashDialog,
            )
        }
    }
}
