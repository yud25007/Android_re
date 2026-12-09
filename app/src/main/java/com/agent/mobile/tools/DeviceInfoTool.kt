package com.agent.mobile.tools

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import com.agent.mobile.data.ToolSpec

class DeviceInfoTool : Tool {
    override val spec = toolSpec(
        name = "device_info",
        description = "读取当前 Android 设备信息：厂商、型号、系统版本、屏幕分辨率与密度、电量、内存、语言地区。",
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String {
        val dm = ctx.resources.displayMetrics
        val battery = runCatching {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (pct != null && pct >= 0) "电量 $pct%" else "电量未知"
        }.getOrDefault("电量未知")

        val mem = runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            "内存 可用 ${info.availMem / 1048576}MB / 共 ${info.totalMem / 1048576}MB"
        }.getOrDefault("内存未知")

        return buildString {
            appendLine("厂商 ${Build.MANUFACTURER}")
            appendLine("型号 ${Build.MODEL} (${Build.BRAND}/${Build.PRODUCT})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("屏幕 ${dm.widthPixels}x${dm.heightPixels}，density ${dm.density}")
            appendLine("语言地区 ${java.util.Locale.getDefault()}")
            appendLine(battery)
            append(mem)
        }
    }
}
