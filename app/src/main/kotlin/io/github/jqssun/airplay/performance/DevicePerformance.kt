package io.github.jqssun.airplay.performance

import android.app.ActivityManager
import android.content.Context
import android.os.Process

internal data class DevicePerformance(val lowRam: Boolean, val process64Bit: Boolean) {
    fun lite(mode: String) = PerformancePolicy.lite(mode, lowRam, process64Bit)
    companion object {
        fun read(context: Context): DevicePerformance {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            return DevicePerformance(manager?.isLowRamDevice == true, Process.is64Bit())
        }
    }
}
