package br.edu.utfpr.roadifylogger.data.repository

/** Suppresses stationary GPS noise; thresholds are in metres per second. */
internal class GpsSpeedFilter {
    private var moving = false
    private var movementSamples = 0

    fun update(speed: Float?, accuracy: Float?): Float {
        val uncertainty = accuracy?.takeIf { it.isFinite() && it >= 0f } ?: 0f
        if (speed == null || !speed.isFinite() || speed <= 0.4f || speed <= uncertainty) {
            moving = false
            movementSamples = 0
            return 0f
        }
        if (!moving) {
            if (speed < 0.8f) {
                movementSamples = 0
                return 0f
            }
            movementSamples++
            if (movementSamples < 2) return 0f
            moving = true
        }
        return speed
    }
}
