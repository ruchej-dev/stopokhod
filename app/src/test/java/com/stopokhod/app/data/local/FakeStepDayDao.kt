package com.stopokhod.app.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [StepDayDao] with the same conflict semantics as the Room implementation. */
class FakeStepDayDao : StepDayDao {
    private val rows = MutableStateFlow<Map<String, StepDayEntity>>(emptyMap())

    /** Every `trim` threshold that was requested, newest last. */
    val trimRequests = mutableListOf<String>()

    fun stored(): Map<String, StepDayEntity> = rows.value

    override suspend fun get(date: String): StepDayEntity? = rows.value[date]

    override fun observeAll(): Flow<List<StepDayEntity>> = rows.map { current -> current.values.sortedBy { it.date } }

    override fun observeRange(
        from: String,
        to: String,
    ): Flow<List<StepDayEntity>> =
        rows.map { current ->
            current.values.filter { it.date in from..to }.sortedBy { it.date }
        }

    override suspend fun upsert(entity: StepDayEntity) {
        rows.update { it + (entity.date to entity) }
    }

    override suspend fun upsertAll(entities: List<StepDayEntity>) {
        rows.update { current -> current + entities.associateBy { it.date } }
    }

    override suspend fun insertIfAbsent(entities: List<StepDayEntity>) {
        rows.update { current ->
            entities.fold(current) { acc, entity ->
                if (acc.containsKey(entity.date)) acc else acc + (entity.date to entity)
            }
        }
    }

    override suspend fun trim(olderThan: String): Int {
        trimRequests += olderThan
        val toRemove = rows.value.keys.filter { it < olderThan }
        rows.update { current -> current - toRemove.toSet() }
        return toRemove.size
    }

    override suspend fun deleteAll() {
        rows.value = emptyMap()
    }
}
