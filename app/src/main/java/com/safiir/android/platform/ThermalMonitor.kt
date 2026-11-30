package com.safiir.android.platform

import android.content.Context
import android.os.Build
import android.os.PowerManager

class ThermalMonitor(private val context: Context) {

    private var listener: PowerManager.OnThermalStatusChangedListener? = null

    fun start(onSevere: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (listener != null) return
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val l = PowerManager.OnThermalStatusChangedListener { status ->
            if (status >= PowerManager.THERMAL_STATUS_SEVERE) onSevere()
        }
        power.addThermalStatusListener(context.mainExecutor, l)
        listener = l
    }

    fun stop() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val l = listener ?: return
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        power.removeThermalStatusListener(l)
        listener = null
    }
}
