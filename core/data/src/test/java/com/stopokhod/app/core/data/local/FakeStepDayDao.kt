package com.stopokhod.app.core.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.IOException

/** In-memory [StepDayDao] with the same conflict semantics as the Room implementation. */
internal class FakeStepDayDao : StepDayDao {
    private val rows = MutableStateFlow<Map<String, StepDayEntity>>(emptyMap())

    /** Every `trim` threshold that was requested, newest last. */
    val trimRequests = mutableListOf<String>()

    /** Number of successful row writes, including rewrites of an identical value. */
    var writes = 0
        private set

    /** Upcoming writes that must fail, to reproduce a full disk or a locked database. */
    var failuresRemaining = 0

    fun stored(): Map<String, StepDayEntity> = rows.value

    override suspend fun get(date: String): StepDayEntity? = rows.value[date]

    override fun observeAll(): Flow<List<StepDayEntity>> = rows.map { current -> current.values.sortedBy { it.date } }

    override suspend fun getAll(): List<StepDayEntity> = rows.value.values.sortedBy { it.date }

    override fun observeRange(
        from: String,
        to: String,
    ): Flow<List<StepDayEntity>> =
        rows.map { current ->
            current.values.filter { it.date in from..to }.sortedBy { it.date }
        }

    override suspend fun upsert(entity: StepDayEntity) {
        failIfRequested()
        writes++
        rows.update { it + (entity.date to entity) }
    }

    override suspend fun upsertAll(entities: List<StepDayEntity>) {
        failIfRequested()
        writes += entities.size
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

    override suspend fun countAll(): Int = rows.value.size

    override suspend fun oldestDate(): String? = rows.value.keys.minOrNull()

    override suspend fun countRange(
        from: String,
        to: String,
    ): Int = rows.value.keys.count { it in from..to }

    override suspend fun deleteRange(
        from: String,
        to: String,
    ): Int {
        val toRemove = rows.value.keys.filter { it in from..to }
        rows.update { current -> current - toRemove.toSet() }
        return toRemove.size
    }

    override suspend fun deleteAll() {
        rows.value = emptyMap()
    }

    private fun failIfRequested() {
        if (failuresRemaining <= 0) return
        failuresRemaining--
        throw IOException("Simulated storage failure")
    }
}
