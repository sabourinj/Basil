package com.basil.grocyscanner.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.sqrt

/**
 * Calls [onShake] when the phone is shaken: two hard jolts close together, then a pause
 * before it can fire again. It listens only while Basil is in front, to spare the battery.
 */
@Composable
fun OnPhoneShake(onShake: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnShake by rememberUpdatedState(onShake)
    DisposableEffect(context, lifecycle) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val detector = ShakeDetector { currentOnShake() }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                detector.onAcceleration(x, y, z, SystemClock.elapsedRealtime())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        fun start() {
            if (accelerometer != null) sensors.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
        fun stop() = sensors?.unregisterListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> start()
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        // Adding catches up to the current state, so a resumed screen starts listening at once
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }
}

/** Turns accelerometer readings (m/s², gravity included) into shakes. */
class ShakeDetector(private val onShake: () -> Unit) {
    // Null until the first jolt or shake
    private var lastJoltAt: Long? = null
    private var lastShakeAt: Long? = null

    fun onAcceleration(x: Float, y: Float, z: Float, nowMillis: Long) {
        val force = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        if (force < JOLT_G) return
        lastShakeAt?.let { if (nowMillis - it < COOLDOWN_MILLIS) return }
        val sinceJolt = lastJoltAt?.let { nowMillis - it }
        // One jolt is a bump or a drop onto the table; a second soon after is a shake
        if (sinceJolt != null && sinceJolt in JOLT_SPACING_MIN..JOLT_SPACING_MAX) {
            lastShakeAt = nowMillis
            lastJoltAt = null
            onShake()
        } else if (sinceJolt == null || sinceJolt > JOLT_SPACING_MIN) {
            lastJoltAt = nowMillis
        }
    }

    companion object {
        const val JOLT_G = 2.2f
        const val JOLT_SPACING_MIN = 80L
        const val JOLT_SPACING_MAX = 700L
        const val COOLDOWN_MILLIS = 1500L
    }
}
