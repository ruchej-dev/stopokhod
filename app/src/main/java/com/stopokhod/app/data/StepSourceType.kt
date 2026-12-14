package com.stopokhod.app.data

/** Что именно даёт шаги на этом телефоне. */
enum class StepSourceType(val title: String, val description: String) {
    STEP_COUNTER(
        title = "Аппаратный счётчик шагов",
        description = "Самый точный вариант: считает сам телефон, энергопотребление минимальное."
    ),
    STEP_DETECTOR(
        title = "Детектор шагов",
        description = "Телефон сообщает о каждом шаге отдельным событием."
    ),
    ACCELEROMETER(
        title = "Акселерометр (расчёт в приложении)",
        description = "Счётчика нет, поэтому шаги считаются по ускорению. Точность ниже, " +
            "на результат влияет чувствительность."
    ),
    NONE(
        title = "Нет подходящего датчика",
        description = "Ни счётчика, ни детектора, ни акселерометра — считать шаги нечем."
    )
}
