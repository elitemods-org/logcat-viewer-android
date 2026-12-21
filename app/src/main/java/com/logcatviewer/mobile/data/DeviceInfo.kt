package com.logcatviewer.mobile.data

import android.os.Build

data class DeviceInfo(
    val model: String,
    val manufacturer: String,
    val release: String,
    val sdk: String,
    val fingerprint: String,
) {
    val label: String
        get() = listOf(manufacturer, model)
            .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            .joinToString(" ")
            .ifBlank { model.ifBlank { "device" } }

    fun toMap(): Map<String, String> = mapOf(
        "model" to model,
        "manufacturer" to manufacturer,
        "release" to release,
        "sdk" to sdk,
        "fingerprint" to fingerprint,
    )

    fun fileToken(): String {
        val base = model.ifBlank { label }
        val clean = base.replace(Regex("""[^A-Za-z0-9._-]+"""), "_").trim('_')
        return clean.take(32).ifEmpty { "device" }
    }

    companion object {
        fun current(): DeviceInfo = DeviceInfo(
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            release = Build.VERSION.RELEASE.orEmpty(),
            sdk = Build.VERSION.SDK_INT.toString(),
            fingerprint = Build.FINGERPRINT.orEmpty(),
        )
    }
}
