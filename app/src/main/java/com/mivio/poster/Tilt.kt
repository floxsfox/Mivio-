package com.mivio.poster

import android.content.Context
import android.hardware.*

/** Gyro dari sensor gravitasi; titik netral mengikuti cara HP dipegang. */
class Tilt(ctx: Context, private val engine: PosterEngine) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var bx = Float.NaN; private var by = 0f
    fun start() { (sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER))?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() = sm.unregisterListener(this)
    override fun onSensorChanged(e: SensorEvent) {
        if (bx.isNaN()) { bx = e.values[0]; by = e.values[1] }
        val x = if (engine.gyro) ((bx - e.values[0]) / 5).coerceIn(-1f, 1f) else 0f
        val y = if (engine.gyro) ((e.values[1] - by) / 5).coerceIn(-1f, 1f) else 0f
        engine.tiltX += (x - engine.tiltX) * .12f; engine.tiltY += (y - engine.tiltY) * .12f
        bx += (e.values[0] - bx) * .01f; by += (e.values[1] - by) * .01f
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
