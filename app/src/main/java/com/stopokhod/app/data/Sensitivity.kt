package com.stopokhod.app.data

/**
 * Чувствительность (1..100) влияет на:
 *  - фильтр «мусорных» приращений аппаратного счётчика ([maxDelta]);
 *  - порог детектора шагов по акселерометру ([accelThreshold]);
 *  - минимальный интервал между шагами ([minStepIntervalMs]).
 *
 * Чистые функции — покрыты юнит-тестами.
 */
object Sensitivity {

    const val MIN = 1
    const val MAX = 100
    const val DEFAULT = 50

    /** Максимальное правдоподобное приращение счётчика за одно событие: 200..5000 шагов. */
    fun maxDelta(sensitivity: Int): Float = 200f + 48f * clamp(sensitivity)

    /** Порог вертикального ускорения для детектора по акселерометру: 2.4..0.8 м/с². */
    fun accelThreshold(sensitivity: Int): Float = 2.4f - 0.016f * clamp(sensitivity)

    /** Защитный интервал между шагами: ~517 мс при низкой чувствительности, ~220 мс при высокой. */
    fun minStepIntervalMs(sensitivity: Int): Long =
        (520L - 3L * clamp(sensitivity)).coerceAtLeast(180L)

    private fun clamp(value: Int): Int = value.coerceIn(MIN, MAX)
}
