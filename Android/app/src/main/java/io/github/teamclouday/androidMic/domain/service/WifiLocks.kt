package io.github.teamclouday.androidMic.domain.service

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build

internal class WifiLocks(private val context: Context) {
    private val locks = mutableListOf<WifiManager.WifiLock>()

    // wifi power saving holds packets back, sometimes for hundreds of ms
    fun acquire() {
        release()
        val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager

        @Suppress("DEPRECATION")
        val modes = mutableListOf(WifiManager.WIFI_MODE_FULL_HIGH_PERF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            modes.add(WifiManager.WIFI_MODE_FULL_LOW_LATENCY)
        }

        for (mode in modes) {
            locks += wifiManager.createWifiLock(mode, "AndroidMic:stream").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    fun release() {
        locks.forEach { if (it.isHeld) it.release() }
        locks.clear()
    }
}
