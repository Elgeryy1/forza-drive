package com.example.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.map.CoordinateCalibration
import java.io.File
import java.time.Instant

object SessionExporter {
    fun exportSessionToGpx(session: SessionEntity, points: List<TrackPointEntity>): String {
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="ForzaDrive" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <trk>")
            appendLine("    <name>${escapeXml(session.destinationName ?: "Sesion ForzaDrive")}</name>")
            appendLine("    <trkseg>")
            points.forEach { pt ->
                val latLng = CoordinateCalibration.gameToLatLng(pt.posX, pt.posZ)
                appendLine("""      <trkpt lat="${latLng.first}" lon="${latLng.second}">""")
                appendLine("        <time>${Instant.ofEpochMilli(pt.timestampMs)}</time>")
                appendLine("        <extensions>")
                appendLine("          <speed>${pt.speedKmh / 3.6f}</speed>")
                appendLine("          <gear>${pt.gear}</gear>")
                appendLine("          <throttle>${pt.throttle}</throttle>")
                appendLine("          <brake>${pt.brake}</brake>")
                appendLine("        </extensions>")
                appendLine("      </trkpt>")
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }

    fun exportSessionToCsv(points: List<TrackPointEntity>): String {
        return buildString {
            appendLine("timestamp_ms,pos_x,pos_z,speed_kmh,gear,throttle,brake")
            points.forEach { pt ->
                appendLine("${pt.timestampMs},${pt.posX},${pt.posZ},${pt.speedKmh},${pt.gear},${pt.throttle},${pt.brake}")
            }
        }
    }

    fun shareTextFile(context: Context, content: String, filename: String, mimeType: String = "text/plain") {
        val file = File(context.cacheDir, filename).apply { writeText(content) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Exportar sesion"))
    }

    private fun escapeXml(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
