package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ForzaDatabase
import com.example.data.SessionEntity
import com.example.data.SessionExporter
import com.example.data.TrackPointEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SavedSessionsPanel(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val database = remember(context) { ForzaDatabase.get(context) }
    val sessions by database.sessionDao().getAllSessions().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var compareA by remember { mutableStateOf<List<TrackPointEntity>>(emptyList()) }
    var compareB by remember { mutableStateOf<List<TrackPointEntity>>(emptyList()) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xF0202124)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF3C4043), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "SESIONES GUARDADAS",
                color = Color(0xFF9BCBFF),
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )

            if (compareA.size > 1 || compareB.size > 1) {
                SessionComparePreview(compareA, compareB)
            }

            if (sessions.isEmpty()) {
                Text(
                    text = "Aun no hay sesiones grabadas. Conduce con telemetria activa y se guardaran automaticamente.",
                    color = Color(0xFFBDC1C6),
                    fontSize = 12.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions) { session ->
                        SessionRow(
                            session = session,
                            onLoadA = {
                                scope.launch { compareA = database.sessionDao().getTrackPoints(session.id) }
                            },
                            onLoadB = {
                                scope.launch { compareB = database.sessionDao().getTrackPoints(session.id) }
                            },
                            onExportGpx = {
                                scope.launch {
                                    val points = database.sessionDao().getTrackPoints(session.id)
                                    SessionExporter.shareTextFile(
                                        context,
                                        SessionExporter.exportSessionToGpx(session, points),
                                        "forzadrive_session_${session.id}.gpx",
                                        "application/gpx+xml"
                                    )
                                }
                            },
                            onExportCsv = {
                                scope.launch {
                                    val points = database.sessionDao().getTrackPoints(session.id)
                                    SessionExporter.shareTextFile(
                                        context,
                                        SessionExporter.exportSessionToCsv(points),
                                        "forzadrive_session_${session.id}.csv",
                                        "text/csv"
                                    )
                                }
                            },
                            onDelete = {
                                scope.launch { database.sessionDao().deleteSession(session.id) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionRow(
    session: SessionEntity,
    onLoadA: () -> Unit,
    onLoadB: () -> Unit,
    onExportGpx: () -> Unit,
    onExportCsv: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF181A1F)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatSessionTitle(session),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = "Max ${session.maxSpeedKmh.roundToInt()} km/h  ·  ${(session.totalDistanceM / 1000f).format1()} km  ·  ${formatDuration(session)}",
                color = Color(0xFFBDC1C6),
                fontSize = 11.sp
            )
            session.destinationName?.let {
                Text(text = "Destino: $it", color = Color(0xFF34A853), fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallAction("A", onLoadA)
                SmallAction("B", onLoadB)
                SmallAction("GPX", onExportGpx)
                SmallAction("CSV", onExportCsv)
                SmallAction("DEL", onDelete, danger = true)
            }
        }
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit, danger: Boolean = false) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) Color(0xFF3A1C1C) else Color(0xFF2B2930),
            contentColor = if (danger) Color(0xFFFF8A80) else Color.White
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.height(32.dp)
    ) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SessionComparePreview(
    trackA: List<TrackPointEntity>,
    trackB: List<TrackPointEntity>
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .background(Color(0xFF101114), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF3C4043), RoundedCornerShape(10.dp))
    ) {
        Canvas(modifier = Modifier.padding(10.dp).matchParentSize()) {
            val all = trackA + trackB
            if (all.size < 2) return@Canvas
            val minX = all.minOf { it.posX }
            val maxX = all.maxOf { it.posX }
            val minZ = all.minOf { it.posZ }
            val maxZ = all.maxOf { it.posZ }
            fun toScreen(point: TrackPointEntity): Offset {
                val xRatio = ((point.posX - minX) / (maxX - minX).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val zRatio = ((point.posZ - minZ) / (maxZ - minZ).coerceAtLeast(1f)).coerceIn(0f, 1f)
                return Offset(xRatio * size.width, size.height - zRatio * size.height)
            }
            fun drawTrack(points: List<TrackPointEntity>, color: Color) {
                for (i in 0 until points.size - 1) {
                    drawLine(
                        color = color,
                        start = toScreen(points[i]),
                        end = toScreen(points[i + 1]),
                        strokeWidth = 4f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
            drawRect(Color(0xFF15171C), style = Stroke(width = 1f))
            drawTrack(trackA, Color(0xFF8AB4F8))
            drawTrack(trackB, Color(0xFFFFAB40))
        }
    }
}

private fun formatSessionTitle(session: SessionEntity): String {
    val date = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(session.startTimestamp))
    return "Sesion ${session.id} · $date"
}

private fun formatDuration(session: SessionEntity): String {
    val end = session.endTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
    val seconds = ((end - session.startTimestamp) / 1000L).coerceAtLeast(0L)
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

private fun Float.format1(): String = String.format(Locale.US, "%.1f", this)
