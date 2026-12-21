package com.logcatviewer.mobile.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val REPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/**
 * Builds the same shareable crash report as the desktop app.
 *
 * [device] accepts model/manufacturer/release/sdk/fingerprint; [app] accepts
 * versionName/versionCode.
 */
fun buildCrashReport(
    block: CrashSnapshot,
    device: Map<String, String> = emptyMap(),
    app: Map<String, String> = emptyMap(),
): String {
    val manufacturer = device["manufacturer"].orEmpty()
    val model = device["model"].orEmpty()
    val release = device["release"].orEmpty()
    val sdk = device["sdk"].orEmpty()
    val fingerprint = device["fingerprint"].orEmpty()

    var deviceLine = listOf(manufacturer, model).filter { it.isNotEmpty() }
        .joinToString(" ")
        .ifEmpty { "unknown" }
    if (release.isNotEmpty()) {
        deviceLine += " (Android $release" + (if (sdk.isNotEmpty()) ", SDK $sdk)" else ")")
    }

    val lines = mutableListOf<String>()
    lines.add("===== LOGCAT VIEWER - CRASH REPORT =====")
    lines.add(
        if (block.time != null) {
            "Captured : " + REPORT_TIME.format(
                Instant.ofEpochMilli(block.time).atZone(ZoneId.systemDefault()),
            )
        } else {
            "Captured : unknown"
        },
    )
    lines.add("Type     : ${block.kind} crash")
    lines.add("Package  : ${block.packageName.ifEmpty { "unknown" }}")
    lines.add("PID      : ${block.pid ?: "unknown"}")
    lines.add("Device   : $deviceLine")
    if (fingerprint.isNotEmpty()) lines.add("Build    : $fingerprint")
    val versionName = app["versionName"].orEmpty()
    val versionCode = app["versionCode"].orEmpty()
    if (versionName.isNotEmpty() || versionCode.isNotEmpty()) {
        val appPackage = block.packageName.substringBefore(':')
        val suffix = if (versionCode.isNotEmpty()) " ($versionCode)" else ""
        lines.add("App      : ${"$appPackage $versionName$suffix".trim()}")
    }
    lines.add("Summary  : ${block.summary}")
    lines.add("Lines    : ${block.lineCount}")
    lines.add("")
    lines.add("----- CRASH LOG -----")
    lines.add("")
    for (entry in block.entries) {
        lines.add(formatEntry(entry, fullDate = true))
    }
    lines.add("")
    lines.add("===== END OF REPORT =====")
    lines.add("")
    return lines.joinToString("\n")
}
