package com.example.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.telemetry.TelemetryState
import java.util.Locale

@Composable
fun ContributePanel(
    telemetryState: TelemetryState,
    isCalibrationMode: Boolean,
    onToggleCalibration: () -> Unit,
    onAddPoi: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                text = "CONTRIBUIR AL MAPA",
                color = Color(0xFF9BCBFF),
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
            Text(
                text = "Coche: X=${telemetryState.posX.format1()}, Z=${telemetryState.posZ.format1()}",
                color = Color(0xFFBDC1C6),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleCalibration,
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCalibrationMode) Color(0xFF34A853) else Color(0xFF2B2930),
                        contentColor = if (isCalibrationMode) Color(0xFF101114) else Color.White
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (isCalibrationMode) "Calibrando" else "Calibrar mapa", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onAddPoi,
                    enabled = telemetryState.isActive,
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B2930), contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Guardar POI", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun Float.format1(): String = String.format(Locale.US, "%.1f", this)
