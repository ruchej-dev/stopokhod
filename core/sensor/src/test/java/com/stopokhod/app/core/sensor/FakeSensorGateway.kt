package com.stopokhod.app.core.sensor

import android.os.Handler

internal class FakeSensorGateway(
    private val present: Set<Int> = emptySet(),
) : SensorGateway {
    data class Registration(
        val listener: SensorListener,
        val sensorType: Int,
        val samplingPeriodUs: Int,
        val handler: Handler?,
    )

    val registrations = mutableListOf<Registration>()

    var registerResult: Boolean = true

    override fun hasSensor(sensorType: Int): Boolean = sensorType in present

    override fun sensorName(sensorType: Int): String? = if (sensorType in present) "fake-sensor-$sensorType" else null

    override fun sensorVendor(sensorType: Int): String? = if (sensorType in present) "fake-vendor" else null

    override fun register(
        listener: SensorListener,
        sensorType: Int,
        samplingPeriodUs: Int,
        handler: Handler?,
    ): Boolean {
        if (!registerResult) return false
        registrations += Registration(listener, sensorType, samplingPeriodUs, handler)
        return true
    }

    override fun unregister(listener: SensorListener) {
        registrations.removeAll { it.listener === listener }
    }
}
