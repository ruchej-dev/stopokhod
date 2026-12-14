package com.stopokhod.app.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Small key/value table for one-shot markers such as "the legacy import already ran". */
@Entity(tableName = "meta")
internal data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Dao
internal interface MetaDao {
    @Query("SELECT value FROM meta WHERE key = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun put(entity: MetaEntity)

    @Query("DELETE FROM meta")
    suspend fun deleteAll()
}
