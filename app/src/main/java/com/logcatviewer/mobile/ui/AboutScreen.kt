package com.logcatviewer.mobile.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logcatviewer.mobile.BuildConfig
import com.logcatviewer.mobile.ui.theme.Accent
import com.logcatviewer.mobile.ui.theme.Bg
import com.logcatviewer.mobile.ui.theme.Border
import com.logcatviewer.mobile.ui.theme.Card
import com.logcatviewer.mobile.ui.theme.Muted
import com.logcatviewer.mobile.ui.theme.MutedDim
import com.logcatviewer.mobile.ui.theme.TextPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(vm: LogcatViewModel) {
    val context = LocalContext.current
    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                navigationIcon = {
                    IconButton(onClick = vm::closeAbout) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text("About", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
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
            AboutHero()
            AboutCard(title = "ABOUT ELITEMODS.ORG", subtitle = "VIP Android game mods") {
                Text(
                    "elitemods.org is a VIP Android game mods site: exclusive modded games, " +
                        "VIP resources, early releases and community support for Android gamers.",
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { openUrl(context, "https://elitemods.org") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Visit elitemods.org", fontSize = 12.sp)
                }
            }
            AboutCard(title = "THIS APP") {
                Text(
                    "A native Android logcat viewer and crash inspector: live stream from " +
                        "main, system and crash buffers, app and PID filters, Java/native/ANR " +
                        "crash inspector, crash-buffer preload, filtered recording, export, " +
                        "pause/resume and automatic reconnect.",
                    color = Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Border)
                Spacer(Modifier.height(8.dp))
                AboutInfo("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                AboutInfo("Package", BuildConfig.APPLICATION_ID)
                AboutInfo("Backend", vm.backendStatus.kind.shortLabel)
                AboutInfo("Device", vm.stats.device.label)
            }
            AboutCard(title = "LINKS") {
                LinkRow("elitemods.org", "VIP Android game mods", "https://elitemods.org", context)
                HorizontalDivider(color = Border)
                LinkRow("Shizuku", "shizuku.rikka.app", "https://shizuku.rikka.app/", context)
                HorizontalDivider(color = Border)
                LinkRow(
                    "Shizuku setup guide",
                    "How to start Shizuku",
                    "https://shizuku.rikka.app/guide/setup/",
                    context,
                )
                HorizontalDivider(color = Border)
                LinkRow(
                    "Android platform-tools",
                    "ADB for READ_LOGS setup",
                    "https://developer.android.com/tools/releases/platform-tools",
                    context,
                )
            }
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = MutedDim,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Logs can contain passwords, tokens and personal data. Only share what you need.",
                    color = MutedDim,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun AboutHero() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Card,
        border = BorderStroke(1.dp, Border),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LogoBadge(64)
            Spacer(Modifier.height(12.dp))
            Text(
                "Logcat Viewer - elitemods.org",
                color = TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "Android logcat viewer & crash inspector",
                color = Muted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Accent.copy(alpha = 0.4f)),
            ) {
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    color = Color(0xFF9CC0FF),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AboutCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Card,
        border = BorderStroke(1.dp, Border),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = MutedDim, fontSize = 10.5.sp)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun AboutInfo(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.width(64.dp))
        Text(
            value,
            color = TextPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, url: String, context: Context) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { openUrl(context, url) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MutedDim, fontSize = 10.5.sp)
        }
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
