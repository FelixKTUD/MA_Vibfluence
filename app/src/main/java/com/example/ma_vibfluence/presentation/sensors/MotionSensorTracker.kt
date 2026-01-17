package com.example.ma_vibfluence.presentation.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.util.concurrent.atomic.AtomicReference
import com.example.ma_vibfluence.presentation.model.Vec3
import com.example.ma_vibfluence.presentation.model.RotQuat


class MotionSensorTracker(context: Context) : SensorEventListener {

    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accS = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroS = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val rotS = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val latestAcc = AtomicReference<Vec3?>(null)
    private val latestGyro = AtomicReference<Vec3?>(null)
    private val latestRot = AtomicReference<RotQuat?>(null)

    //Funktion startet die Erfassung von Bewegungssensor, Gysrokop und Rotation
    fun start() {
        accS?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyroS?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        rotS?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    //Stoppt alle registrierten Sensoren gleichzeitig
    fun stop() = sm.unregisterListener(this)

    //Gibt den zuletzt empfangenen Beschleunigungsvektor zurück
    fun getLatestAcc(): Vec3? = latestAcc.get()
    //Gibt den zuletzt empfangenen Gyroskop-Vektor zurück
    fun getLatestGyro(): Vec3? = latestGyro.get()
    //Gibt die zuletzt empfangenen Rotationsvektoren zurück
    fun getLatestRot(): RotQuat? = latestRot.get()

    //Erfasst und speichert den aktuellesten Messwert pro Sensortyp
    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER ->
                latestAcc.set(Vec3(event.values[0], event.values[1], event.values[2]))

            Sensor.TYPE_GYROSCOPE ->
                latestGyro.set(Vec3(event.values[0], event.values[1], event.values[2]))

            Sensor.TYPE_ROTATION_VECTOR -> {
                val x = event.values.getOrNull(0) ?: 0f
                val y = event.values.getOrNull(1) ?: 0f
                val z = event.values.getOrNull(2) ?: 0f
                val w = event.values.getOrNull(3) ?: 0f
                latestRot.set(RotQuat(x, y, z, w))
            }
        }
    }
    //Funktion wird aufgerufen, wenn sich die Genauigkeit eines Sensors ändert
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}