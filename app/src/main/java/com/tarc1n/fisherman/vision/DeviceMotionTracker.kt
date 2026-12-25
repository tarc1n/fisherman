package com.tarc1n.fisherman.vision

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sqrt

/**
 * Lightweight, zero-permission motion and tilt tracker backed by Android [SensorManager].
 *
 * - Uses [Sensor.TYPE_GYROSCOPE] for EMA-smoothed angular speed (motion-blur guard).
 * - Uses [Sensor.TYPE_GRAVITY] (or low-pass-filtered [Sensor.TYPE_ACCELEROMETER]) to estimate
 *   camera pitch relative to the horizon (0° = vertical monitor, 90° = flat facing table).
 * - Uses [Sensor.TYPE_ROTATION_VECTOR] when available for true physical azimuth diversity.
 */
class DeviceMotionTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelSensor = if (gravitySensor == null) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    } else null
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private var registered = false
    private var smoothedAngularSpeed = 0f
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var hasGravitySample = false
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    @Volatile
    private var currentSnapshot = DeviceMotionSnapshot(
        hasGyro = gyroSensor != null,
        hasTilt = gravitySensor != null || accelSensor != null
    )

    fun start() {
        val sm = sensorManager ?: return
        if (registered) return
        registered = true
        smoothedAngularSpeed = 0f
        hasGravitySample = false
        gyroSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gravitySensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        accelSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        rotationSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        val sm = sensorManager ?: return
        if (!registered) return
        registered = false
        runCatching { sm.unregisterListener(this) }
        smoothedAngularSpeed = 0f
        hasGravitySample = false
    }

    fun snapshot(): DeviceMotionSnapshot = currentSnapshot

    override fun onSensorChanged(event: SensorEvent) {
        var speed = currentSnapshot.angularSpeedRadPerSec
        var pitch = currentSnapshot.pitchFromHorizontalDeg
        var azimuth = currentSnapshot.azimuthDeg
        var hasTilt = currentSnapshot.hasTilt

        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val raw = sqrt(gx * gx + gy * gy + gz * gz)
                val alpha = if (raw > smoothedAngularSpeed) 0.55f else 0.25f
                smoothedAngularSpeed = smoothedAngularSpeed * (1f - alpha) + raw * alpha
                speed = if (smoothedAngularSpeed < 0.02f) 0f else smoothedAngularSpeed
            }
            Sensor.TYPE_GRAVITY -> {
                gravityX = event.values[0]
                gravityY = event.values[1]
                gravityZ = event.values[2]
                hasGravitySample = true
                val gMag = sqrt(gravityX * gravityX + gravityY * gravityY + gravityZ * gravityZ)
                if (gMag > 1e-3f) {
                    val sinPitch = (abs(gravityZ) / gMag).coerceIn(0f, 1f)
                    pitch = Math.toDegrees(asin(sinPitch.toDouble())).toFloat()
                    hasTilt = true
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val alpha = 0.8f
                if (!hasGravitySample) {
                    gravityX = event.values[0]
                    gravityY = event.values[1]
                    gravityZ = event.values[2]
                    hasGravitySample = true
                } else {
                    gravityX = alpha * gravityX + (1f - alpha) * event.values[0]
                    gravityY = alpha * gravityY + (1f - alpha) * event.values[1]
                    gravityZ = alpha * gravityZ + (1f - alpha) * event.values[2]
                }
                val gMag = sqrt(gravityX * gravityX + gravityY * gravityY + gravityZ * gravityZ)
                if (gMag > 1e-3f) {
                    val sinPitch = (abs(gravityZ) / gMag).coerceIn(0f, 1f)
                    pitch = Math.toDegrees(asin(sinPitch.toDouble())).toFloat()
                    hasTilt = true
                }
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val deg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                azimuth = ((deg % 360f) + 360f) % 360f
            }
        }

        currentSnapshot = DeviceMotionSnapshot(
            angularSpeedRadPerSec = speed,
            pitchFromHorizontalDeg = pitch,
            azimuthDeg = azimuth,
            hasGyro = gyroSensor != null,
            hasTilt = hasTilt
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
