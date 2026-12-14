package com.stopokhod.app.core.data.settings

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/**
 * Reads and writes the settings proto file.
 *
 * A malformed file is reported as [CorruptionException] so that the corruption handler installed
 * by [SettingsDataStoreFactory] can replace it instead of crashing the app on every start.
 */
internal object SettingsSerializer : Serializer<Settings> {
    override val defaultValue: Settings = Settings.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): Settings =
        try {
            Settings.parseFrom(input)
        } catch (e: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse the settings file", e)
        }

    override suspend fun writeTo(
        t: Settings,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
