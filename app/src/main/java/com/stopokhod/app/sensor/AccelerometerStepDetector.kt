package com.stopokhod.app.sensor

import kotlin.math.sqrt

/**
 * Считает шаги по акселерометру, если в телефоне нет аппаратного счётчика.
 *
 * Алгоритм: оцениваем проекцию гравитации низкочастотным фильтром, получаем
 * «динамическое» ускорение и ловим пик выше порога с гистерезисом и защитным
 * интервалом. Порог и интервал задаются чувствительностью (см. [com.stopokhod.app.data.Sensitivity]).
 *
 * Чистый Kotlin без Android-зависимостей — покрыт юнит-тестами.
 */
class AccelerometerStepDetector(
    private val threshold: Float,
    private val minIntervalMs: Long,
    private val gravityAlpha: Float = 0.1f,
) {
    private var gravity = GRAVITY
    private var lastStepMs: Long? = null
    private var armed = false

    /** Возвращает true, если на этом отсчёте распознан шаг. */
    fun onSample(
        timestampMs: Long,
        x: Float,
        y: Float,
        z: Float,
    ): Boolean {
        val magnitude = sqrt(x * x + y * y + z * z)
        gravity += (magnitude - gravity) * gravityAlpha
        val dynamic = magnitude - gravity

        if (!armed) {
            if (dynamic > threshold) armed = true
            return false
        }

        // Пик прошёл, вернулись к спокойному уровню — фиксируем шаг.
        if (dynamic < threshold * 0.5f) {
            armed = false
            val previous = lastStepMs
            if (previous == null || timestampMs - previous >= minIntervalMs) {
                lastStepMs = timestampMs
                return true
            }
        }
        return false
    }

    fun reset() {
        gravity = GRAVITY
        lastStepMs = null
        armed = false
    }

    private companion object {
        const val GRAVITY = 9.81f
    }
}
