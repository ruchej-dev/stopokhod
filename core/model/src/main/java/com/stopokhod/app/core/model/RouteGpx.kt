package com.stopokhod.app.core.model

import java.time.Instant

/**
 * GPX 1.1 serializer for a recorded workout route: the standard file format accepted by map
 * apps and messengers (OsmAnd, Organic Maps, Locus, Garmin, etc.). Pure Kotlin, unit-tested.
 */
object RouteGpx {
    /** Default track name when the user leaves the field empty. */
    const val DEFAULT_NAME = "Stopokhod route"

    fun format(
        route: List<RoutePoint>,
        name: String,
        startedAtEpochMs: Long,
    ): String {
        val trackName = escape(name.trim().ifEmpty { DEFAULT_NAME })
        val points =
            route.joinToString(separator = "\n") { point ->
                val time = Instant.ofEpochMilli(startedAtEpochMs + point.elapsedMs).toString()
                """      <trkpt lat="${point.latitude}" lon="${point.longitude}"><time>$time</time></trkpt>"""
            }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Stopokhod" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <metadata><name>$trackName</name></metadata>")
            appendLine("  <trk>")
            appendLine("    <name>$trackName</name>")
            appendLine("    <trkseg>")
            if (points.isNotEmpty()) appendLine(points)
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }

    /** Safe `.gpx` file name for the system save dialog and share sheets. */
    fun fileName(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "stopokhod-route.gpx"
        val slug =
            trimmed
                .lowercase()
                .map { ch -> if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-' }
                .joinToString("")
                .replace(Regex("-+"), "-")
                .trim('-')
                .take(MAX_SLUG_LENGTH)
        return "stopokhod-${slug.ifEmpty { "route" }}.gpx"
    }

    private fun escape(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private const val MAX_SLUG_LENGTH = 48
}
