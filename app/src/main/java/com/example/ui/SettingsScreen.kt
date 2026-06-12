package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.telemetry.TelemetryManager
import com.example.ui.theme.ForzaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    val port by TelemetryManager.port.collectAsState()
    val tileUrl by TelemetryManager.tileUrl.collectAsState()
    val telemetryState by TelemetryManager.state.collectAsState()
    val routingMode by TelemetryManager.routingMode.collectAsState()
    val carPointerStyle by TelemetryManager.carPointerStyle.collectAsState()

    // Form states
    var portInput by remember { mutableStateOf(port.toString()) }
    var tileUrlInput by remember { mutableStateOf(tileUrl) }

    // Calibration Point 1
    var gx1Input by remember { mutableStateOf(TelemetryManager.gameX1.value.toString()) }
    var gz1Input by remember { mutableStateOf(TelemetryManager.gameZ1.value.toString()) }
    var lat1Input by remember { mutableStateOf(TelemetryManager.lat1.value.toString()) }
    var lng1Input by remember { mutableStateOf(TelemetryManager.lng1.value.toString()) }

    // Calibration Point 2
    var gx2Input by remember { mutableStateOf(TelemetryManager.gameX2.value.toString()) }
    var gz2Input by remember { mutableStateOf(TelemetryManager.gameZ2.value.toString()) }
    var lat2Input by remember { mutableStateOf(TelemetryManager.lat2.value.toString()) }
    var lng2Input by remember { mutableStateOf(TelemetryManager.lng2.value.toString()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "FORZADRIVE SETTINGS",
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFFD0BCFF)
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ForzaColors.Background,
                    titleContentColor = Color.White
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ForzaColors.Background)
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            
            // Connection Info Header (Stylized #1C1B1F with #49454F borders)
            Card(
                colors = CardDefaults.cardColors(containerColor = ForzaColors.Surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "UDP telemetry instructions",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "In Forza Horizon 6 (or FH5 V2 format):\n" +
                        "1. Go to Settings -> HUD and Gameplay\n" +
                        "2. Set Data Out = ON\n" +
                        "3. Set Data Out IP = [Your Phone's IP Address]\n" +
                        "4. Set Data Out Port = $port\n" +
                        "5. Set Data Out Format = Car Dash",
                        color = Color(0xFF938F99),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            // Network Configuration
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "NETWORK CONFIG",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD0BCFF),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
                
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it },
                    label = { Text("UDP Port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("port_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFFD0BCFF),
                        unfocusedLabelColor = Color(0xFF938F99),
                        focusedBorderColor = Color(0xFFD0BCFF),
                        unfocusedBorderColor = Color(0xFF49454F)
                    )
                )

                OutlinedTextField(
                    value = tileUrlInput,
                    onValueChange = { tileUrlInput = it },
                    label = { Text("Tile Server URL Pattern") },
                    modifier = Modifier.fillMaxWidth().testTag("tile_url_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFFD0BCFF),
                        unfocusedLabelColor = Color(0xFF938F99),
                        focusedBorderColor = Color(0xFFD0BCFF),
                        unfocusedBorderColor = Color(0xFF49454F)
                    )
                )
            }

            // Preferences Configuration (Routing Profile & Car Pointer Style)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "PREFERENCES",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD0BCFF),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )

                // Routing Mode Selector
                Text(
                    "Routing Profile",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf("Equilibrado", "Solo Asfalto", "Rally")
                    modes.forEachIndexed { index, label ->
                        val isSelected = routingMode == index
                        Button(
                            onClick = { TelemetryManager.saveRoutingMode(context, index) },
                            colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) Color(0xFFD0BCFF) else ForzaColors.Surface,
                        contentColor = if (isSelected) ForzaColors.Background else Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("routing_mode_$index"),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                            border = if (!isSelected) androidx.compose.foundation.BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder) else null
                        ) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Car Pointer Selector
                Text(
                    "Car Pointer Style",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val styles = listOf("Flecha", "Deportivo", "Todoterreno")
                    styles.forEachIndexed { index, label ->
                        val isSelected = carPointerStyle == index
                        Button(
                            onClick = { TelemetryManager.saveCarPointerStyle(context, index) },
                            colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) Color(0xFFD0BCFF) else ForzaColors.Surface,
                        contentColor = if (isSelected) ForzaColors.Background else Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("car_pointer_$index"),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                            border = if (!isSelected) androidx.compose.foundation.BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder) else null
                        ) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2-Point Affine Calibration
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "2-POINT AFFINE TRANSFORMATION",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD0BCFF),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "Maps game space XZ to tile Latitude/Longitude. Drive to a landmark to capture, and click map coordinates to align.",
                    color = Color(0xFF938F99),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                // Point 1
                Card(
                    colors = CardDefaults.cardColors(containerColor = ForzaColors.Surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Calibration Point 1", fontWeight = FontWeight.Bold, color = Color.White)
                            Button(
                                onClick = {
                                    gx1Input = telemetryState.posX.toString()
                                    gz1Input = telemetryState.posZ.toString()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B2930)),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.width(14.dp), tint = Color(0xFFD0BCFF))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Capture Car", fontSize = 10.sp, color = Color.White)
                                }
                            }
                        }
                        
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = gx1Input,
                                onValueChange = { gx1Input = it },
                                label = { Text("Game X") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                            OutlinedTextField(
                                value = gz1Input,
                                onValueChange = { gz1Input = it },
                                label = { Text("Game Z") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = lat1Input,
                                onValueChange = { lat1Input = it },
                                label = { Text("Map Lat") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                            OutlinedTextField(
                                value = lng1Input,
                                onValueChange = { lng1Input = it },
                                label = { Text("Map Lng") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                        }
                    }
                }

                // Point 2
                Card(
                    colors = CardDefaults.cardColors(containerColor = ForzaColors.Surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Calibration Point 2", fontWeight = FontWeight.Bold, color = Color.White)
                            Button(
                                onClick = {
                                    gx2Input = telemetryState.posX.toString()
                                    gz2Input = telemetryState.posZ.toString()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B2930)),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.width(14.dp), tint = Color(0xFFD0BCFF))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Capture Car", fontSize = 10.sp, color = Color.White)
                                }
                            }
                        }
                        
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = gx2Input,
                                onValueChange = { gx2Input = it },
                                label = { Text("Game X") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                            OutlinedTextField(
                                value = gz2Input,
                                onValueChange = { gz2Input = it },
                                label = { Text("Game Z") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = lat2Input,
                                onValueChange = { lat2Input = it },
                                label = { Text("Map Lat") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                            OutlinedTextField(
                                value = lng2Input,
                                onValueChange = { lng2Input = it },
                                label = { Text("Map Lng") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFD0BCFF),
                                    unfocusedBorderColor = Color(0xFF49454F)
                                )
                            )
                        }
                    }
                }
            }

            // Custom Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        // Quick Reset Japan Fictional Presets
                        gx1Input = "-119.49154"
                        gz1Input = "3888.595"
                        lat1Input = "2087415.0"
                        lng1Input = "2089486.0"

                        gx2Input = "-7104.7695"
                        gz2Input = "-1863.08"
                        lat2Input = "2089556.0"
                        lng2Input = "2086885.0"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF321E30)),
                    modifier = Modifier.weight(1f).testTag("reset_calibration_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFFFF497c))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Presets", color = Color(0xFFFF497c), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }

                Button(
                    onClick = {
                        // Save Network configs
                        val pVal = portInput.toIntOrNull() ?: 20440
                        TelemetryManager.savePort(context, pVal)
                        TelemetryManager.saveTileUrl(context, tileUrlInput)
                        
                        // Save Calibration Points safely
                        val gX1 = gx1Input.toFloatOrNull() ?: 0f
                        val gZ1 = gz1Input.toFloatOrNull() ?: 0f
                        val l1 = lat1Input.toDoubleOrNull() ?: 35.3606
                        val ln1 = lng1Input.toDoubleOrNull() ?: 138.7278

                        val gX2 = gx2Input.toFloatOrNull() ?: 1000f
                        val gZ2 = gz2Input.toFloatOrNull() ?: 1000f
                        val l2 = lat2Input.toDoubleOrNull() ?: 35.45
                        val ln2 = lng2Input.toDoubleOrNull() ?: 138.85

                        TelemetryManager.saveCalibration(context, gX1, gZ1, l1, ln1, gX2, gZ2, l2, ln2)
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD0BCFF)),
                    modifier = Modifier.weight(1f).testTag("save_settings_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = ForzaColors.Background)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Config", color = ForzaColors.Background, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
