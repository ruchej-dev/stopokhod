package com.stopokhod.app.data

/**
 * Чистая логика подсчёта шагов — без Android-зависимостей, покрыта юнит-тестами.
 *
 * Есть два входа:
 *  - [onRaw]   — накопительный счётчик (TYPE_STEP_COUNTER): считаем приращения,
 *                сами отслеживаем сброс счётчика и смену суток;
 *  - [onDelta] — источник уже отдаёт готовое число шагов (детектор шагов,
 *                акселерометр): нужно только учесть смену суток.
 */
class StepCounter {
    data class State(
        val day: String? = null,
        val steps: Int = 0,
        val lastRaw: Float = -1f,
    )

    data class Update(
        val state: State,
        /** День, который был закрыт этим обновлением (для истории), либо null. */
        val closedDay: String? = null,
        val closedSteps: Int = 0,
    )

    fun onRaw(
        state: State,
        raw: Float,
        day: String,
        maxDelta: Float = 5_000f,
    ): Update {
        var steps = state.steps
        var lastRaw = state.lastRaw
        var closedDay: String? = null
        var closedSteps = 0

        // Наступил новый день — предыдущий закрываем.
        if (state.day != null && state.day != day) {
            closedDay = state.day
            closedSteps = steps
            steps = 0
            lastRaw = raw
        }

        val delta: Float =
            when {
                // Самое первое событие: счётчик уже что-то накопил, это не наши шаги.
                lastRaw < 0f -> 0f

                // Перезагрузка устройства: счётчик начался заново, считаем от нуля.
                raw < lastRaw -> raw

                else -> raw - lastRaw
            }

        if (delta > 0f && delta <= maxDelta) {
            steps += delta.toInt()
        }

        return Update(
            state = State(day = day, steps = steps, lastRaw = raw),
            closedDay = closedDay,
            closedSteps = closedSteps,
        )
    }

    fun onDelta(
        state: State,
        delta: Int,
        day: String,
        maxDelta: Int = 5_000,
    ): Update {
        var steps = state.steps
        var closedDay: String? = null
        var closedSteps = 0

        if (state.day != null && state.day != day) {
            closedDay = state.day
            closedSteps = steps
            steps = 0
        }

        steps += delta.coerceIn(0, maxDelta)

        return Update(
            state = State(day = day, steps = steps, lastRaw = state.lastRaw),
            closedDay = closedDay,
            closedSteps = closedSteps,
        )
    }
}
