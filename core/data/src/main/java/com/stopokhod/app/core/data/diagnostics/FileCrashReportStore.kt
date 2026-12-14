package com.stopokhod.app.core.data.diagnostics

import android.util.Log
import java.io.File
import java.io.IOException

/** Reads and writes the single local crash report file (no network, no backups of PII). */
internal class FileCrashReportStore(
    private val file: File,
) {
    fun read(): CrashReport? {
        if (!file.exists()) return null
        return try {
            CrashReport.parse(file.readText())
        } catch (e: IOException) {
            Log.w(TAG, "Cannot read the crash report", e)
            null
        }
    }

    fun write(report: CrashReport) {
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Cannot create the crash report directory")
        }
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(report.format())
        if (!temp.renameTo(file)) {
            file.writeText(report.format())
            temp.delete()
        }
    }

    fun clear() {
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Cannot delete the crash report")
        }
        val temp = File(file.parentFile, "${file.name}.tmp")
        if (temp.exists()) temp.delete()
    }

    private companion object {
        const val TAG = "CrashReportStore"
    }
}
