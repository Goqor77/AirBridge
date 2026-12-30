package io.github.jqssun.airplay.miracast

import java.util.Locale

/** A candidate is only a hint, never evidence of Wi-Fi Display sink support. */
object MiracastPolicy {
    fun candidate(label: String, packageName: String, className: String): Boolean {
        val value = "$label $packageName $className".lowercase(Locale.ROOT)
        return listOf("miracast", "wifidisplaysink", "wifi display sink", "wi-fi display sink", "wfdsink", "wireless display sink", "screen mirroring", "screen mirror", "screen share", "wireless display", "беспроводной дисплей", "дублирование экрана").any(value::contains)
    }
    fun eligible(system: Boolean, exported: Boolean, enabled: Boolean, permissionGranted: Boolean, ownPackage: Boolean) =
        system && exported && enabled && permissionGranted && !ownPackage
}
