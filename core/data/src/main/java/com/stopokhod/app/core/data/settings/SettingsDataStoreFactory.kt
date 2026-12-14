package com.stopokhod.app.core.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Builds the single Proto DataStore instance for the user settings.
 *
 * Settings are written as a small protobuf file instead of `SharedPreferences`
 * (docs/REFACTOR_PLAN.md R2.2): typed, atomic `updateData` transactions, no blocking write on the
 * main thread and one migration path for the legacy preferences file.
 */
internal object SettingsDataStoreFactory {
    /** File name inside the private `datastore` directory. */
    const val FILE_NAME = "settings.pb"

    private const val DIRECTORY = "datastore"
    private const val TAG = "SettingsDataStore"

    fun produceFile(context: Context): File = File(context.applicationContext.filesDir, "$DIRECTORY/$FILE_NAME")

    fun create(context: Context): DataStore<Settings> = create(file = produceFile(context))

    /** DataStore over an explicit file. Also used by tests to keep each case isolated. */
    internal fun create(
        file: File,
        scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    ): DataStore<Settings> =
        DataStoreFactory.create(
            serializer = SettingsSerializer,
            corruptionHandler =
                ReplaceFileCorruptionHandler { cause ->
                    // Losing preferences is bad, failing to start is worse. The next write
                    // recreates a valid file, and the legacy migration still has its values.
                    Log.e(TAG, "Settings file is corrupted; falling back to defaults", cause)
                    Settings.getDefaultInstance()
                },
            scope = scope,
            produceFile = { file },
        )
}
