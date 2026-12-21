package com.logcatviewer.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logcatviewer.mobile.BuildConfig
import com.logcatviewer.mobile.data.BackendKind
import com.logcatviewer.mobile.ui.theme.Accent
import com.logcatviewer.mobile.ui.theme.Amber
import com.logcatviewer.mobile.ui.theme.Bg
import com.logcatviewer.mobile.ui.theme.Border
import com.logcatviewer.mobile.ui.theme.BorderStrong
import com.logcatviewer.mobile.ui.theme.Card
import com.logcatviewer.mobile.ui.theme.Green
import com.logcatviewer.mobile.ui.theme.Input
import com.logcatviewer.mobile.ui.theme.Muted
import com.logcatviewer.mobile.ui.theme.MutedDim
import com.logcatviewer.mobile.ui.theme.Red
import com.logcatviewer.mobile.ui.theme.TextPrimary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: LogcatViewModel) {
    var confirmClear by remember { mutableStateOf(false) }
    var tailDraft by remember { mutableStateOf(vm.settings.tailLines.toFloat()) }
    var bufferDraft by remember { mutableStateOf(vm.settings.bufferSize.toFloat()) }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                navigationIcon = {
                    IconButton(onClick = vm::closeSettings) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackendSection(vm)
            StreamSection(
                vm = vm,
                tailDraft = tailDraft,
                bufferDraft = bufferDraft,
                onTailDraft = { tailDraft = it },
                onBufferDraft = { bufferDraft = it },
                onTailCommit = {
                    vm.updateSettings { it.copy(tailLines = (tailDraft / 50).roundToInt() * 50) }
                },
                onBufferCommit = {
                    vm.updateSettings {
                        it.copy(bufferSize = (bufferDraft / 10_000).roundToInt() * 10_000)
                    }
                },
            )
            FilterDefaultsSection(vm)
            AppearanceSection(vm)
            DataSection(vm, onClear = { confirmClear = true })
        }
    }

    if (confirmClear) {
        ConfirmOverlay(
            title = "Clear local buffer?",
            text = "This removes ${vm.stats.total} buffered lines and the crash list " +
                "from this app. The device logcat buffers are not cleared. Any running " +
                "recording is not affected.",
            confirmLabel = "Clear",
            destructive = true,
            onConfirm = {
                confirmClear = false
                vm.clearLogs()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Card,
        border = BorderStroke(1.dp, Border),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = MutedDim, fontSize = 10.5.sp, lineHeight = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun BackendSection(vm: LogcatViewModel) {
    val status = vm.backendStatus
    val color = when (status.kind) {
        BackendKind.ROOT -> Amber
        BackendKind.SHIZUKU -> Green
        BackendKind.READ_LOGS -> Accent
        BackendKind.APP_ONLY -> Muted
    }
    SectionCard(
        title = "LOG ACCESS",
        subtitle = "Root, Shizuku or READ_LOGS is required to read logs from every application.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = color.copy(alpha = 0.13f),
                border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
            ) {
                Text(
                    if (status.detecting) "DETECTING" else status.kind.shortLabel,
                    color = color,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                status.detail,
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f),
            )
        }
        if (status.detecting) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = Accent,
                trackColor = Border,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = vm::redetectBackend,
                border = BorderStroke(1.dp, BorderStrong),
            ) { Text("Re-detect", fontSize = 11.sp) }
            if (status.needsShizukuPermission) {
                Button(onClick = vm::requestShizukuPermission) {
                    Text("Grant Shizuku", fontSize = 11.sp)
                }
            }
            if (vm.shizukuInstalled()) {
                OutlinedButton(
                    onClick = { vm.openShizuku() },
                    border = BorderStroke(1.dp, BorderStrong),
                ) { Text("Open Shizuku", fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = Border)
        Spacer(Modifier.height(10.dp))
        Text(
            "Backend order: root (su) → Shizuku shell/root → READ_LOGS granted via adb " +
                "→ this app only.",
            color = MutedDim,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "READ_LOGS can be granted once with adb:\n" +
                "adb shell pm grant ${BuildConfig.APPLICATION_ID} android.permission.READ_LOGS\n" +
                "On Android 13+ the system asks for one-time device-log access when a " +
                "stream starts; choose “Allow one-time access”. Root or Shizuku avoids " +
                "that prompt.",
            color = MutedDim,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Shizuku must be started again after a reboot on non-rooted devices.",
            color = MutedDim,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun StreamSection(
    vm: LogcatViewModel,
    tailDraft: Float,
    bufferDraft: Float,
    onTailDraft: (Float) -> Unit,
    onBufferDraft: (Float) -> Unit,
    onTailCommit: () -> Unit,
    onBufferCommit: () -> Unit,
) {
    SectionCard(
        title = "STREAM",
        subtitle = "Tail and crash preload apply to the next Start. Buffer size applies immediately.",
    ) {
        SettingsSwitch(
            "Start streaming automatically",
            "Stream as soon as the app opens",
            vm.settings.autoStart,
        ) { value -> vm.updateSettings { it.copy(autoStart = value) } }
        SettingsSwitch(
            "Preload the crash buffer",
            "Load the last 800 crash-buffer lines on Start",
            vm.settings.loadCrashBuffer,
        ) { value -> vm.updateSettings { it.copy(loadCrashBuffer = value) } }
        Spacer(Modifier.height(10.dp))
        SliderRow(
            label = "Initial tail",
            value = tailDraft,
            valueText = "${(tailDraft / 50).roundToInt() * 50} lines",
            range = 0f..2_000f,
            steps = 39,
            onValueChange = onTailDraft,
            onValueChangeFinished = onTailCommit,
        )
        SliderRow(
            label = "Buffer size",
            value = bufferDraft,
            valueText = "${((bufferDraft / 1_000).roundToInt() * 1_000) / 1_000}k entries",
            range = 20_000f..500_000f,
            steps = 47,
            onValueChange = onBufferDraft,
            onValueChangeFinished = onBufferCommit,
        )
    }
}

@Composable
private fun FilterDefaultsSection(vm: LogcatViewModel) {
    SectionCard(
        title = "FILTER DEFAULTS",
        subtitle = "These values are used by the filter bar and apply immediately.",
    ) {
        SettingsSwitch(
            "Smart app match",
            "Keep package death lines and PID mentions visible",
            vm.settings.smartMatch,
        ) { value -> vm.updateSettings { it.copy(smartMatch = value) } }
        SettingsSwitch(
            "Include system apps",
            "Show Android system packages in the app picker",
            vm.settings.includeSystemPackages,
        ) { value -> vm.updateSettings { it.copy(includeSystemPackages = value) } }
        Spacer(Modifier.height(10.dp))
        Text("TAGS +", color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(5.dp))
        OutlinedTextField(
            value = vm.includeTags,
            onValueChange = vm::onIncludeTagsChanged,
            singleLine = true,
            placeholder = {
                Text("Only show these tags, comma separated", color = MutedDim, fontSize = 11.sp)
            },
            textStyle = androidx.compose.ui.text.TextStyle(
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(9.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text("TAGS −", color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(5.dp))
        OutlinedTextField(
            value = vm.excludeTags,
            onValueChange = vm::onExcludeTagsChanged,
            singleLine = true,
            placeholder = {
                Text("Hide these tags, comma separated", color = MutedDim, fontSize = 11.sp)
            },
            textStyle = androidx.compose.ui.text.TextStyle(
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(9.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "The default exclusion is bauth, adbd (Samsung fingerprint noise and the " +
                "viewer's own shell polling). Clear the field to see everything.",
            color = MutedDim,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun AppearanceSection(vm: LogcatViewModel) {
    SectionCard(
        title = "APPEARANCE",
        subtitle = "The log list uses a monospace font. 12 sp matches the desktop default.",
    ) {
        SliderRow(
            label = "Log font size",
            value = vm.settings.fontSize.toFloat(),
            valueText = "${vm.settings.fontSize} sp",
            range = 9f..20f,
            steps = 10,
            onValueChange = { value ->
                vm.updateSettings { it.copy(fontSize = value.roundToInt()) }
            },
            onValueChangeFinished = {},
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Input,
            border = BorderStroke(1.dp, Border),
        ) {
            Text(
                "12:34:56.789  E  AndroidRuntime: FATAL EXCEPTION: main",
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = vm.settings.fontSize.sp,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

@Composable
private fun DataSection(vm: LogcatViewModel, onClear: () -> Unit) {
    SectionCard(title = "DATA") {
        Text(
            "${vm.stats.total} buffered lines · ${vm.stats.capacity} capacity · " +
                (if (vm.crashSummaries.size == 1) "1 crash" else "${vm.crashSummaries.size} crashes"),
            color = Muted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onClear,
            border = BorderStroke(1.dp, Color(0xFF5A2B35)),
        ) {
            Icon(
                Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = Red,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Clear local buffer", color = Red, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 12.5.sp)
            Text(subtitle, color = MutedDim, fontSize = 10.sp, lineHeight = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(valueText, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = range,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
    )
}

