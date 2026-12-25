package com.eyely.app.reasoning

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

/** Reads real device capabilities; no device-name based decisions. */
object DeviceCapabilityProbe {
    fun probe(context: Context): DeviceCapability {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val stat = StatFs(context.filesDir.absolutePath)
        return DeviceCapability(
            totalRamMb = info.totalMem / (1024 * 1024),
            availableRamMb = info.availMem / (1024 * 1024),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            abis = Build.SUPPORTED_ABIS.toList(),
            freeStorageMb = stat.availableBytes / (1024 * 1024),
            androidSdk = Build.VERSION.SDK_INT,
            isLowRamDevice = am.isLowRamDevice
        )
    }
}
