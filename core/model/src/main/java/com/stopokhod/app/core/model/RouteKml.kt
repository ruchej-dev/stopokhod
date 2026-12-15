package com.stopokhod.app.core.model

/**
 * KML 2.2 serializer for a recorded route: opens the exact track in Google Earth, Google My Maps,
 * Organic Maps, OsmAnd and other map tools without any road routing.
 */
object RouteKml {
    const val DEFAULT_NAME = "Stopokhod route"

    private const val LINE_COLOR = "ff1aa316"
    private const val LINE_WIDTH = 4

    @Suppress("UNUSED_PARAMETER")
    fun format(
        route: List<RoutePoint>,
        name: String,
        startedAtEpochMs: Long,
    ): String {
        val trackName = escape(name.trim().ifEmpty { DEFAULT_NAME })
        val coordinates =
            route.joinToString(separator = " ") { point ->
                String.format(java.util.Locale.US, "%.7f,%.7f,0", point.longitude, point.latitude)
            }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
            appendLine("  <Document>")
            appendLine("    <name>$trackName</name>")
            appendLine("""    <Style id="route">""")
            appendLine("""      <LineStyle><color>$LINE_COLOR</color><width>$LINE_WIDTH</width></LineStyle>""")
            appendLine("    </Style>")
            appendLine("    <Placemark>")
            appendLine("      <name>$trackName</name>")
            appendLine("      <styleUrl>#route</styleUrl>")
            appendLine("      <LineString>")
            appendLine("        <tessellate>1</tessellate>")
            appendLine("        <coordinates>$coordinates</coordinates>")
            appendLine("      </LineString>")
            appendLine("    </Placemark>")
            appendLine("  </Document>")
            appendLine("</kml>")
        }
    }

    /** Safe `.kml` file name for the system save dialog and share sheets. */
    fun fileName(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "stopokhod-route.kml"
        val slug =
            trimmed
                .lowercase()
                .map { ch -> if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-' }
                .joinToString("")
                .replace(Regex("-+"), "-")
                .trim('-')
                .take(MAX_SLUG_LENGTH)
        return "stopokhod-${slug.ifEmpty { "route" }}.kml"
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
