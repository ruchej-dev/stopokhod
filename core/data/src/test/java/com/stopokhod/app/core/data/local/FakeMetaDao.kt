package com.stopokhod.app.core.data.local

/** In-memory [MetaDao]. */
internal class FakeMetaDao : MetaDao {
    private val values = mutableMapOf<String, String>()

    fun stored(): Map<String, String> = values.toMap()

    override suspend fun get(key: String): String? = values[key]

    override suspend fun put(entity: MetaEntity) {
        values[entity.key] = entity.value
    }

    override suspend fun deleteAll() {
        values.clear()
    }
}
