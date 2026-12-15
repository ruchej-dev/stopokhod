package com.stopokhod.app.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
internal interface StepDayDao {
    @Query("SELECT * FROM steps_day WHERE date = :date")
    suspend fun get(date: String): StepDayEntity?

    @Query("SELECT * FROM steps_day ORDER BY date")
    fun observeAll(): Flow<List<StepDayEntity>>

    @Query("SELECT * FROM steps_day ORDER BY date")
    suspend fun getAll(): List<StepDayEntity>

    @Query("SELECT * FROM steps_day WHERE date BETWEEN :from AND :to ORDER BY date")
    fun observeRange(
        from: String,
        to: String,
    ): Flow<List<StepDayEntity>>

    @Upsert
    suspend fun upsert(entity: StepDayEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StepDayEntity>)

    /** Import path: an existing row always wins, so re-running an import cannot overwrite data. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entities: List<StepDayEntity>)

    @Query("DELETE FROM steps_day WHERE date < :olderThan")
    suspend fun trim(olderThan: String): Int

    @Query("SELECT COUNT(*) FROM steps_day")
    suspend fun countAll(): Int

    @Query("SELECT MIN(date) FROM steps_day")
    suspend fun oldestDate(): String?

    @Query("SELECT COUNT(*) FROM steps_day WHERE date BETWEEN :from AND :to")
    suspend fun countRange(
        from: String,
        to: String,
    ): Int

    @Query("DELETE FROM steps_day WHERE date BETWEEN :from AND :to")
    suspend fun deleteRange(
        from: String,
        to: String,
    ): Int

    @Query("DELETE FROM steps_day")
    suspend fun deleteAll()
}
