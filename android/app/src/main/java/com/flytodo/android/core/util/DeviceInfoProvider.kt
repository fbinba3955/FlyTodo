package com.flytodo.android.core.util

import android.os.Build
import java.util.TimeZone

object DeviceInfoProvider {
    const val DEVICE_TYPE: String = "android"

    fun readableDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        if (model.isEmpty()) return "Android 设备"
        return if (manufacturer.isNotEmpty() && !model.startsWith(manufacturer, ignoreCase = true)) {
            "${manufacturer.replaceFirstChar { it.uppercaseChar() }} $model"
        } else {
            model
        }.take(120)
    }

    fun defaultTimezone(): String = TimeZone.getDefault().id.ifBlank { "Asia/Shanghai" }
}
