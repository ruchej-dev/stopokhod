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
        stops: List<RouteStop> = emptyList(),
    ): String = formatMultiple(listOf(Track(name, startedAtEpochMs, route, stops)))

    /** One named track in a multi-track GPX file. */
    data class Track(
        val name: String,
        val startedAtEpochMs: Long,
        val route: List<RoutePoint>,
        val stops: List<RouteStop> = emptyList(),
    )

    /** Serializes several routes as separate `<trk>` elements of one GPX 1.1 file. */
    fun formatMultiple(tracks: List<Track>): String =
        buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Stopokhod" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <metadata><name>$DEFAULT_NAME</name></metadata>")
            tracks.forEachIndexed { trackIndex, track ->
                track.stops.forEachIndexed { stopIndex, stop ->
                    val time = Instant.ofEpochMilli(track.startedAtEpochMs + stop.startElapsedMs).toString()
                    val minutes = (stop.durationMs / MILLIS_PER_MINUTE).coerceAtLeast(1L)
                    appendLine("""  <wpt lat="${stop.latitude}" lon="${stop.longitude}">""")
                    appendLine("    <name>Stop ${trackIndex + 1}.${stopIndex + 1}</name>")
                    appendLine("    <desc>Stop $minutes min</desc>")
                    appendLine("    <time>$time</time>")
                    appendLine("  </wpt>")
                }
            }
            tracks.forEach { track ->
                val trackName = escape(track.name.trim().ifEmpty { DEFAULT_NAME })
                appendLine("  <trk>")
                appendLine("    <name>$trackName</name>")
                RouteGeometry
                    .splitSegments(track.route)
                    .filter { it.isNotEmpty() }
                    .forEach { segment ->
                        val points =
                            segment.joinToString(separator = "\n") { point ->
                                val time = Instant.ofEpochMilli(track.startedAtEpochMs + point.elapsedMs).toString()
                                """      <trkpt lat="${point.latitude}" lon="${point.longitude}"><time>$time</time></trkpt>"""
                            }
                        appendLine("    <trkseg>")
                        appendLine(points)
                        appendLine("    </trkseg>")
                    }
                appendLine("  </trk>")
            }
            appendLine("</gpx>")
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

    private const val MILLIS_PER_MINUTE = 60_000L
}
