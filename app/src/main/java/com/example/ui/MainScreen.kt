package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.map.ForzaMapView
import com.example.map.NavigationManager
import com.example.map.RouteNode
import com.example.map.SpeedTrap
import com.example.telemetry.TelemetryManager
import com.example.telemetry.TelemetryState
import com.example.ui.theme.ForzaColors
import com.example.ui.theme.ForzaShapes
import com.example.ui.theme.ForzaType
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MainScreen(
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetryState by TelemetryManager.state.collectAsState()

    val allNodes by NavigationManager.allNodes.collectAsState()
    val activeDestination by NavigationManager.destination.collectAsState()
    val currentInstruction by NavigationManager.currentInstruction.collectAsState()
    val distanceToDestination by NavigationManager.distanceToDestination.collectAsState()
    val nearSpeedTrap by NavigationManager.nearSpeedTrap.collectAsState()
    val currentSpeedLimit by NavigationManager.currentSpeedLimit.collectAsState()
    val lapTimes by NavigationManager.lapTimes.collectAsState()
    val currentLapElapsedMs by NavigationManager.currentLapElapsedMs.collectAsState()

    var zoomLevel by remember { mutableStateOf(15f) }
    var autoCenter by remember { mutableStateOf(true) }
    var showSearchDropdown by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedBottomTab by remember { mutableStateOf(0) }
    var isCalibrationMode by remember { mutableStateOf(false) }
    var calibrationStep by remember { mutableStateOf(1) }
    var capturedGameCoords by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var capturedMapCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var calibrationPoint1Game by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var calibrationPoint1Map by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var calibrationMessage by remember { mutableStateOf("") }
    var showAddPoiDialog by remember { mutableStateOf(false) }
    var poiName by remember { mutableStateOf("") }

    val targetZoom = remember(telemetryState.speedKmh, autoCenter, zoomLevel) {
        if (autoCenter) {
            val speed = telemetryState.speedKmh
            when {
                speed < 50f -> 16.2f
                speed < 150f -> 16.2f - ((speed - 50f) / 100f) * 1.2f
                else -> (15.0f - ((speed - 150f) / 150f) * 1.5f).coerceAtLeast(13.5f)
            }
        } else {
            zoomLevel
        }
    }

    val animatedZoom by animateFloatAsState(
        targetValue = targetZoom,
        animationSpec = tween(
            durationMillis = 2500,
            easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
        ),
        label = "MapZoom"
    )

    Box(modifier = modifier.fillMaxSize().background(ForzaColors.Background)) {
        ForzaMapView(
            telemetryState = telemetryState,
            zoom = animatedZoom,
            onZoomChange = { newZoom ->
                zoomLevel = newZoom
                autoCenter = false
            },
            autoCenter = autoCenter,
            onManualPan = { autoCenter = false },
            isCalibrationMode = isCalibrationMode,
            onMapTap = { pixelX, pixelY ->
                capturedMapCoords = pixelX to pixelY
                calibrationMessage = "Mapa capturado: X=${pixelX.toInt()}, Y=${pixelY.toInt()}"
            },
            modifier = Modifier.fillMaxSize()
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, ForzaColors.Vignette),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = min(size.width, size.height) * 0.75f,
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeDestination != null) {
                    NavigationBanner(
                        currentInstruction = currentInstruction,
                        distanceToDestination = distanceToDestination,
                    )
                } else {
                    SearchBar(
                        query = searchQuery,
                        onQueryChange = {
                            searchQuery = it
                            showSearchDropdown = true
                        },
                        onOpenSearch = { showSearchDropdown = true },
                        onClear = { searchQuery = "" },
                        onSettings = onNavigateToSettings,
                    )
                    ConnectionStatusPill(connected = telemetryState.isActive)

                    if (showSearchDropdown) {
                        DestinationDropdown(
                            query = searchQuery,
                            nodes = allNodes,
                            onClose = { showSearchDropdown = false },
                            onSelect = { poi ->
                                NavigationManager.selectDestination(poi.id)
                                showSearchDropdown = false
                                searchQuery = ""
                                autoCenter = true
                            },
                        )
                    }
                }
            }

            if (activeDestination != null) {
                DrivingPanel(
                    telemetryState = telemetryState,
                    distanceToDestination = distanceToDestination,
                    currentSpeedLimit = currentSpeedLimit,
                    nearSpeedTrap = nearSpeedTrap,
                    autoCenter = autoCenter,
                    onSettings = onNavigateToSettings,
                    onExitNavigation = { NavigationManager.selectDestination(null) },
                )
            } else {
                BottomTabs(
                    selectedBottomTab = selectedBottomTab,
                    onSelected = { selectedBottomTab = it },
                )
            }
        }

        if (activeDestination == null && selectedBottomTab == 2) {
            SavedSessionsPanel(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
            )
        }

        if (activeDestination == null && selectedBottomTab == 3) {
            ContributePanel(
                telemetryState = telemetryState,
                isCalibrationMode = isCalibrationMode,
                onToggleCalibration = {
                    val nextCalibrationMode = !isCalibrationMode
                    isCalibrationMode = nextCalibrationMode
                    selectedBottomTab = 3
                    calibrationStep = 1
                    capturedGameCoords = null
                    capturedMapCoords = null
                    calibrationPoint1Game = null
                    calibrationPoint1Map = null
                    calibrationMessage = if (nextCalibrationMode) "Captura punto 1: coche y mapa" else ""
                    autoCenter = true
                },
                onAddPoi = { showAddPoiDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
            )
        }

        if (isCalibrationMode) {
            CalibrationOverlay(
                step = calibrationStep,
                capturedGameCoords = capturedGameCoords,
                capturedMapCoords = capturedMapCoords,
                message = calibrationMessage,
                onCaptureCar = {
                    capturedGameCoords = telemetryState.posX to telemetryState.posZ
                    calibrationMessage = "Coche capturado: X=${telemetryState.posX.roundToInt()}, Z=${telemetryState.posZ.roundToInt()}"
                },
                onCommitStep = {
                    val game = capturedGameCoords
                    val map = capturedMapCoords
                    if (game == null || map == null) {
                        calibrationMessage = "Captura coche y toca el mapa antes de continuar"
                    } else if (calibrationStep == 1) {
                        calibrationPoint1Game = game
                        calibrationPoint1Map = map
                        capturedGameCoords = null
                        capturedMapCoords = null
                        calibrationStep = 2
                        calibrationMessage = "Punto 1 listo. Captura un landmark distinto"
                    } else {
                        val p1Game = calibrationPoint1Game
                        val p1Map = calibrationPoint1Map
                        if (p1Game == null || p1Map == null) {
                            calibrationStep = 1
                            calibrationMessage = "Falta el punto 1"
                        } else if (abs(game.first - p1Game.first) < 50f && abs(game.second - p1Game.second) < 50f) {
                            calibrationMessage = "Los puntos de calibracion estan demasiado cerca"
                        } else {
                            TelemetryManager.saveCalibration(
                                context,
                                p1Game.first,
                                p1Game.second,
                                p1Map.second,
                                p1Map.first,
                                game.first,
                                game.second,
                                map.second,
                                map.first
                            )
                            isCalibrationMode = false
                            calibrationStep = 1
                            calibrationMessage = "Calibracion guardada"
                            capturedGameCoords = null
                            capturedMapCoords = null
                        }
                    }
                },
                onCancel = {
                    isCalibrationMode = false
                    calibrationMessage = ""
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 96.dp, start = 16.dp, end = 16.dp)
            )
        }

        if (lapTimes.isNotEmpty() || currentLapElapsedMs > 0L) {
            LapTimingPanel(
                currentLapElapsedMs = currentLapElapsedMs,
                lapTimes = lapTimes,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 92.dp, end = 16.dp)
            )
        }

        if (showAddPoiDialog) {
            AlertDialog(
                onDismissRequest = { showAddPoiDialog = false },
                title = { Text("Guardar destino", color = ForzaColors.OnSurface) },
                text = {
                    OutlinedTextField(
                        value = poiName,
                        onValueChange = { poiName = it },
                        label = { Text("Nombre del POI") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        if (poiName.isNotBlank()) {
                            NavigationManager.addCustomPoi(context, poiName, telemetryState.posX, telemetryState.posZ)
                            poiName = ""
                            showAddPoiDialog = false
                            showSearchDropdown = true
                        }
                    }) { Text("Guardar") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddPoiDialog = false }) { Text("Cancelar") }
                },
                containerColor = ForzaColors.Surface
            )
        }

        FloatingControls(
            telemetryState = telemetryState,
            activeDestination = activeDestination,
            autoCenter = autoCenter,
            onRecenter = { autoCenter = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = if (activeDestination != null) 190.dp else 100.dp, end = 16.dp)
        )
    }
}

@Composable
private fun NavigationBanner(
    currentInstruction: String,
    distanceToDestination: Float,
    modifier: Modifier = Modifier,
) {
    var visibleInstruction by remember { mutableStateOf(currentInstruction) }
    var bannerVisible by remember { mutableStateOf(true) }

    LaunchedEffect(currentInstruction) {
        if (currentInstruction != visibleInstruction) {
            bannerVisible = false
            delay(80)
            visibleInstruction = currentInstruction
            bannerVisible = true
        }
    }

    val bannerAlpha by animateFloatAsState(
        targetValue = if (bannerVisible) 1f else 0f,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "bannerAlpha"
    )
    val bannerOffset by animateDpAsState(
        targetValue = if (bannerVisible) 0.dp else (-8).dp,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "bannerOffset"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .offset(y = bannerOffset)
            .graphicsLayer { alpha = bannerAlpha }
            .clip(RoundedCornerShape(ForzaShapes.CardRadius))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xE6081628), Color(0xCC060B14))
                )
            )
            .border(
                BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder),
                RoundedCornerShape(ForzaShapes.CardRadius)
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(maneuverFromInstruction(visibleInstruction)),
            contentDescription = null,
            tint = ForzaColors.Primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatRouteDistance(distanceToDestination),
                style = ForzaType.NavDistance,
                maxLines = 1,
            )
            Text(
                text = visibleInstruction,
                style = ForzaType.NavInstruction,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onClear: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(ForzaShapes.PillRadius))
            .background(ForzaColors.SurfaceGlass)
            .border(
                BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder),
                RoundedCornerShape(ForzaShapes.PillRadius)
            )
            .clickable { onOpenSearch() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = "Buscar",
            tint = ForzaColors.OnSurfaceMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "Buscar destino",
                    color = ForzaColors.OnSurfaceMuted,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                textStyle = TextStyle(
                    color = ForzaColors.OnSurface,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(ForzaColors.Primary),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("search_text_field")
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Limpiar",
                tint = ForzaColors.OnSurfaceMuted,
                modifier = Modifier
                    .size(22.dp)
                    .clickable { onClear() }
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(ForzaColors.Primary)
                .clickable { onSettings() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "F",
                color = ForzaColors.Background,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun DestinationDropdown(
    query: String,
    nodes: List<RouteNode>,
    onClose: () -> Unit,
    onSelect: (RouteNode) -> Unit,
) {
    val filteredPois = remember(query, nodes) {
        nodes.filter {
            it.isPoi && (query.isEmpty() || it.name.contains(query, ignoreCase = true))
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ForzaColors.SurfaceGlass),
        shape = RoundedCornerShape(ForzaShapes.CardRadius),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder),
                RoundedCornerShape(ForzaShapes.CardRadius)
            )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DESTINOS DE FORZA",
                    color = ForzaColors.Primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cerrar",
                    tint = ForzaColors.OnSurfaceMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onClose() }
                )
            }
            if (filteredPois.isEmpty()) {
                Text(
                    text = "No se encontraron destinos",
                    color = ForzaColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                )
            } else {
                filteredPois.forEach { poi ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ForzaShapes.ChipRadius))
                            .clickable { onSelect(poi) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = ForzaColors.OnSurfaceMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (poi.isCustom) "${poi.name} - custom" else poi.name,
                            color = ForzaColors.OnSurface,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrivingPanel(
    telemetryState: TelemetryState,
    distanceToDestination: Float,
    currentSpeedLimit: Int,
    nearSpeedTrap: SpeedTrap?,
    autoCenter: Boolean,
    onSettings: () -> Unit,
    onExitNavigation: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp),
        shape = RoundedCornerShape(
            topStart = ForzaShapes.PanelRadius,
            topEnd = ForzaShapes.PanelRadius
        ),
        color = ForzaColors.Surface2,
        border = BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PedalBars(
                    accelPct = telemetryState.throttle / 255f,
                    brakePct = telemetryState.brake / 255f,
                    modifier = Modifier.testTag("pedals_widget")
                )
                Spacer(modifier = Modifier.weight(1f))
                SpeedometerDisplay(telemetryState = telemetryState)
                Spacer(modifier = Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GForceCircle(
                        accelX = telemetryState.accelX,
                        accelZ = telemetryState.accelZ,
                        modifier = Modifier.testTag("g_force_widget")
                    )
                    SpeedLimitSign(limitKmh = currentSpeedLimit)
                    GearIndicator(gear = telemetryState.gearDisplay)
                }
            }

            EtaRow(
                telemetryState = telemetryState,
                distanceToDestination = distanceToDestination,
                autoCenter = autoCenter,
                nearSpeedTrap = nearSpeedTrap,
                onSettings = onSettings,
                onExitNavigation = onExitNavigation,
            )

            RpmBar(telemetryState = telemetryState)
        }
    }
}

@Composable
private fun PedalBars(
    accelPct: Float,
    brakePct: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PedalBar(label = "ACCEL", value = accelPct, color = ForzaColors.PedalAccel)
        PedalBar(label = "BRAKE", value = brakePct, color = ForzaColors.PedalBrake)
    }
}

@Composable
private fun PedalBar(label: String, value: Float, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ForzaColors.Surface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp * value.coerceIn(0f, 1f))
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(color.copy(alpha = 0.5f), color)
                        )
                    )
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, style = ForzaType.PedalLabel)
    }
}

@Composable
private fun SpeedometerDisplay(telemetryState: TelemetryState) {
    val speedColor by animateColorAsState(
        targetValue = if (telemetryState.speedKmh >= 200f) ForzaColors.Error else ForzaColors.OnSurface,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "speedColor"
    )
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = telemetryState.speedKmh.roundToInt().toString(),
            style = ForzaType.SpeedLarge.copy(color = speedColor),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "KM/H",
            style = ForzaType.SpeedUnit,
            modifier = Modifier.padding(bottom = 13.dp)
        )
    }
}

@Composable
private fun GForceCircle(
    accelX: Float,
    accelZ: Float,
    modifier: Modifier = Modifier,
) {
    val smoothX by animateFloatAsState(
        targetValue = (accelX / 15f).coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 80f
        ),
        label = "smoothGX"
    )
    val smoothZ by animateFloatAsState(
        targetValue = (accelZ / 15f).coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 80f
        ),
        label = "smoothGZ"
    )

    Canvas(modifier = modifier.size(80.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f - 1.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
        drawCircle(
            color = ForzaColors.SurfaceGlassBorder,
            radius = radius,
            center = center,
            style = Stroke(1.dp.toPx())
        )
        drawCircle(
            color = ForzaColors.SurfaceGlassBorder.copy(alpha = 0.4f),
            radius = radius * 0.5f,
            center = center,
            style = Stroke(1.dp.toPx(), pathEffect = dash)
        )
        drawCircle(
            color = ForzaColors.SurfaceGlassBorder.copy(alpha = 0.6f),
            radius = radius * 0.9f,
            center = center,
            style = Stroke(1.dp.toPx(), pathEffect = dash)
        )
        drawLine(
            color = ForzaColors.SurfaceGlassBorder.copy(alpha = 0.3f),
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = ForzaColors.SurfaceGlassBorder.copy(alpha = 0.3f),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius),
            strokeWidth = 1.dp.toPx()
        )
        val bubbleCenter = Offset(
            x = center.x + smoothX * (radius - 8.dp.toPx()),
            y = center.y + smoothZ * (radius - 8.dp.toPx())
        )
        drawCircle(
            color = ForzaColors.PrimaryGlow,
            radius = 14.dp.toPx(),
            center = bubbleCenter,
        )
        drawCircle(
            color = ForzaColors.Primary,
            radius = 7.dp.toPx(),
            center = bubbleCenter,
        )
    }
}

@Composable
private fun GearIndicator(gear: String) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 2.dp.toPx()
            val hexPath = Path()
            for (i in 0..5) {
                val angle = Math.toRadians((60.0 * i) - 30.0)
                val x = center.x + radius * cos(angle).toFloat()
                val y = center.y + radius * sin(angle).toFloat()
                if (i == 0) hexPath.moveTo(x, y) else hexPath.lineTo(x, y)
            }
            hexPath.close()
            drawPath(hexPath, color = Color(0xFF1A1A2E))
            drawPath(
                hexPath,
                color = ForzaColors.Primary,
                style = Stroke(2.dp.toPx())
            )
        }
        Text(text = gear, style = ForzaType.GearDigit)
    }
}

@Composable
private fun RpmBar(telemetryState: TelemetryState) {
    val rpmPct = if (telemetryState.maxRpm > telemetryState.idleRpm) {
        ((telemetryState.rpm - telemetryState.idleRpm) / (telemetryState.maxRpm - telemetryState.idleRpm)).coerceIn(0f, 1f)
    } else {
        0f
    }
    val isRedline = rpmPct > 0.9f
    val inf = rememberInfiniteTransition(label = "flicker")
    val rawFlicker by inf.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(80, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flickerAlpha"
    )
    val flickerAlpha = if (isRedline) rawFlicker else 1f

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val totalSegments = 20
        val gap = 2.dp.toPx()
        val segmentWidth = (size.width - gap * (totalSegments - 1)) / totalSegments
        val activeSegments = (rpmPct * totalSegments).roundToInt().coerceIn(0, totalSegments)
        val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        for (i in 0 until totalSegments) {
            val color = when {
                i >= 18 -> ForzaColors.RpmDanger
                i >= 14 -> ForzaColors.RpmWarn
                else -> ForzaColors.RpmCool
            }
            val active = i < activeSegments
            val alpha = when {
                !active -> 0.12f
                i >= 18 -> flickerAlpha
                else -> 1f
            }
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(i * (segmentWidth + gap), 0f),
                size = androidx.compose.ui.geometry.Size(segmentWidth, size.height),
                cornerRadius = corner
            )
        }
    }
}

@Composable
private fun SpeedLimitSign(limitKmh: Int) {
    Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outer = size.minDimension / 2f
            val inner = outer - 5.dp.toPx()
            drawCircle(color = ForzaColors.SpeedLimitRing, radius = outer)
            drawCircle(color = ForzaColors.SpeedLimitBg, radius = inner)
        }
        Text(text = limitKmh.toString(), style = ForzaType.SpeedLimitDigit)
    }
}

@Composable
private fun EtaRow(
    telemetryState: TelemetryState,
    distanceToDestination: Float,
    autoCenter: Boolean,
    nearSpeedTrap: SpeedTrap?,
    onSettings: () -> Unit,
    onExitNavigation: () -> Unit,
) {
    val distKm = distanceToDestination / 1000f
    val speed = if (telemetryState.speedKmh > 10f) telemetryState.speedKmh else 50f
    val remainingMin = (distKm / speed * 60f).roundToInt().coerceIn(1, 99)
    val remainingDist = String.format(java.util.Locale.US, "%.1f km", distKm)
    val etaTime = remember(remainingMin, telemetryState.timestampMs) {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.MINUTE, remainingMin)
        String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "$remainingMin min",
            color = ForzaColors.Success,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = remainingDist,
            color = ForzaColors.OnSurfaceMuted,
            fontSize = 12.sp,
            maxLines = 1,
        )
        Text(
            text = "ETA $etaTime",
            color = ForzaColors.OnSurfaceMuted,
            fontSize = 12.sp,
            maxLines = 1,
        )
        Text(
            text = if (autoCenter) "AUTO" else "MANUAL",
            color = if (autoCenter) ForzaColors.Primary else ForzaColors.Warning,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
        AnimatedVisibility(visible = nearSpeedTrap != null) {
            RadarTrapBadge(limit = nearSpeedTrap?.limitKmh ?: 0)
        }
        Spacer(modifier = Modifier.weight(1f))
        HudIconButton(onClick = onSettings) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Configuracion",
                tint = ForzaColors.OnSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        HudIconButton(onClick = onExitNavigation, danger = true) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Salir",
                tint = ForzaColors.OnSurface,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RadarTrapBadge(limit: Int) {
    Surface(
        modifier = Modifier.height(24.dp).testTag("speed_trap_card"),
        shape = RoundedCornerShape(ForzaShapes.ChipRadius),
        color = ForzaColors.Error,
        border = BorderStroke(1.dp, ForzaColors.OnSurface.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("RADAR", color = ForzaColors.OnSurface, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(limit.toString(), color = ForzaColors.OnSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HudIconButton(
    onClick: () -> Unit,
    danger: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(32.dp),
        shape = RoundedCornerShape(ForzaShapes.ChipRadius),
        color = if (danger) ForzaColors.Error else ForzaColors.SurfaceGlass,
        border = BorderStroke(1.dp, if (danger) ForzaColors.Error else ForzaColors.SurfaceGlassBorder),
        content = { Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) { content() } }
    )
}

@Composable
private fun BottomTabs(
    selectedBottomTab: Int,
    onSelected: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp),
        shape = RoundedCornerShape(topStart = ForzaShapes.PanelRadius, topEnd = ForzaShapes.PanelRadius),
        color = ForzaColors.Surface,
        border = BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tabs = listOf(
                Pair("Explorar", Icons.Default.LocationOn),
                Pair("Ir", Icons.AutoMirrored.Filled.ArrowBack),
                Pair("Guardados", Icons.Default.Check),
                Pair("Contribuir", Icons.Default.Add),
                Pair("Ajustes", Icons.Default.Settings)
            )

            tabs.forEachIndexed { index, tab ->
                val isSelected = index == selectedBottomTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelected(index) }
                ) {
                    Icon(
                        imageVector = tab.second,
                        contentDescription = tab.first,
                        tint = if (isSelected) ForzaColors.Primary else ForzaColors.OnSurfaceMuted,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tab.first,
                        color = if (isSelected) ForzaColors.Primary else ForzaColors.OnSurfaceMuted,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusPill(connected: Boolean) {
    val bgColor = if (connected) Color(0xFF1A2E1A) else Color(0xFF2E1A1A)
    val dotColor = if (connected) ForzaColors.Success else ForzaColors.Error
    val label = if (connected) "FORZA CONECTADO" else "ESPERANDO FORZA"
    val inf = rememberInfiniteTransition(label = "dot")
    val dotAlpha by inf.animateFloat(
        initialValue = if (connected) 0.4f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(600, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )
    Surface(
        modifier = Modifier.wrapContentWidth().height(24.dp),
        shape = RoundedCornerShape(ForzaShapes.PillRadius),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(6.dp)) {
                drawCircle(color = dotColor.copy(alpha = if (connected) dotAlpha else 1f), radius = 3.dp.toPx())
            }
            Text(text = label, style = ForzaType.StatusLabel.copy(color = dotColor))
        }
    }
}

@Composable
private fun FloatingControls(
    telemetryState: TelemetryState,
    activeDestination: RouteNode?,
    autoCenter: Boolean,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FloatingControlButton(onClick = { }) {
            val degrees = telemetryState.yaw * (180f / Math.PI.toFloat())
            Box(
                modifier = Modifier.graphicsLayer { rotationZ = -degrees }
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val northPath = Path().apply {
                        moveTo(size.width / 2f, 0f)
                        lineTo(size.width * 0.22f, size.height * 0.5f)
                        lineTo(size.width * 0.78f, size.height * 0.5f)
                        close()
                    }
                    drawPath(northPath, ForzaColors.Error)
                    val southPath = Path().apply {
                        moveTo(size.width / 2f, size.height)
                        lineTo(size.width * 0.22f, size.height * 0.5f)
                        lineTo(size.width * 0.78f, size.height * 0.5f)
                        close()
                    }
                    drawPath(southPath, ForzaColors.OnSurfaceMuted)
                }
            }
        }

        FloatingControlButton(onClick = { }) {
            Canvas(modifier = Modifier.size(20.dp)) {
                val p1 = Path().apply {
                    moveTo(size.width / 2f, size.height * 0.1f)
                    lineTo(size.width * 0.9f, size.height * 0.4f)
                    lineTo(size.width / 2f, size.height * 0.7f)
                    lineTo(size.width * 0.1f, size.height * 0.4f)
                    close()
                }
                drawPath(p1, ForzaColors.OnSurface, style = Stroke(width = 2f))
                val p2 = Path().apply {
                    moveTo(size.width * 0.1f, size.height * 0.6f)
                    lineTo(size.width / 2f, size.height * 0.9f)
                    lineTo(size.width * 0.9f, size.height * 0.6f)
                }
                drawPath(p2, ForzaColors.OnSurface, style = Stroke(width = 2f))
            }
        }

        AnimatedVisibility(
            visible = !autoCenter,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            FloatingControlButton(onClick = onRecenter) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .border(2.dp, ForzaColors.Primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ForzaColors.Primary)
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawLine(ForzaColors.Primary, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height * 0.25f), strokeWidth = 2f)
                        drawLine(ForzaColors.Primary, Offset(size.width / 2f, size.height), Offset(size.width / 2f, size.height * 0.75f), strokeWidth = 2f)
                        drawLine(ForzaColors.Primary, Offset(0f, size.height / 2f), Offset(size.width * 0.25f, size.height / 2f), strokeWidth = 2f)
                        drawLine(ForzaColors.Primary, Offset(size.width, size.height / 2f), Offset(size.width * 0.75f, size.height / 2f), strokeWidth = 2f)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingControlButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(40.dp),
        shape = RoundedCornerShape(ForzaShapes.ChipRadius),
        color = ForzaColors.SurfaceGlass,
        border = BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder),
        content = { Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) { content() } }
    )
}

@Composable
private fun CalibrationOverlay(
    step: Int,
    capturedGameCoords: Pair<Float, Float>?,
    capturedMapCoords: Pair<Double, Double>?,
    message: String,
    onCaptureCar: () -> Unit,
    onCommitStep: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ForzaColors.SurfaceGlass),
        shape = RoundedCornerShape(ForzaShapes.CardRadius),
        modifier = modifier.border(
            BorderStroke(1.dp, ForzaColors.Primary),
            RoundedCornerShape(ForzaShapes.CardRadius)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "CALIBRACION PUNTO $step/2",
                color = ForzaColors.Primary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Text(
                text = "Captura la posicion del coche y toca el mapa sobre el mismo landmark.",
                color = ForzaColors.OnSurface,
                fontSize = 12.sp
            )
            capturedGameCoords?.let {
                Text("Juego X=${it.first.roundToInt()} Z=${it.second.roundToInt()}", color = ForzaColors.Success, fontSize = 11.sp)
            }
            capturedMapCoords?.let {
                Text("Mapa X=${it.first.toInt()} Y=${it.second.toInt()}", color = ForzaColors.Success, fontSize = 11.sp)
            }
            if (message.isNotEmpty()) {
                Text(message, color = ForzaColors.OnSurfaceMuted, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCaptureCar,
                    colors = ButtonDefaults.buttonColors(containerColor = ForzaColors.Surface),
                    shape = RoundedCornerShape(ForzaShapes.ChipRadius)
                ) { Text("Capturar coche", fontSize = 11.sp) }
                Button(
                    onClick = onCommitStep,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ForzaColors.Success,
                        contentColor = ForzaColors.Background
                    ),
                    shape = RoundedCornerShape(ForzaShapes.ChipRadius)
                ) { Text(if (step == 1) "Siguiente" else "Guardar", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                TextButton(onClick = onCancel) { Text("Salir") }
            }
        }
    }
}

@Composable
private fun LapTimingPanel(
    currentLapElapsedMs: Long,
    lapTimes: List<com.example.map.LapTime>,
    modifier: Modifier = Modifier
) {
    val lastLap = lapTimes.lastOrNull()
    val bestLap = lapTimes.minByOrNull { it.timeMs }
    val delta = lastLap?.let { lap -> bestLap?.let { lap.timeMs - it.timeMs } }
    Card(
        colors = CardDefaults.cardColors(containerColor = ForzaColors.SurfaceGlass),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(
            BorderStroke(1.dp, ForzaColors.SurfaceGlassBorder),
            RoundedCornerShape(12.dp)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("VUELTA", color = ForzaColors.Primary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text(
                text = if (currentLapElapsedMs > 0L) formatLapTime(currentLapElapsedMs) else "--:--.--",
                color = ForzaColors.OnSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            lastLap?.let {
                Text("Ultima ${formatLapTime(it.timeMs)}", color = ForzaColors.OnSurfaceMuted, fontSize = 11.sp)
            }
            bestLap?.let {
                Text("Mejor ${formatLapTime(it.timeMs)}", color = ForzaColors.Success, fontSize = 11.sp)
            }
            delta?.let {
                Text(
                    text = if (it <= 0L) "-${formatLapTime(-it)}" else "+${formatLapTime(it)}",
                    color = if (it <= 0L) ForzaColors.Success else ForzaColors.Error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun maneuverFromInstruction(text: String): Int {
    return when {
        text.contains("izquierda cerrado", ignoreCase = true) ||
                text.contains("giro cerrado a la izquierda", ignoreCase = true) -> R.drawable.ic_turn_sharp_left
        text.contains("derecha cerrado", ignoreCase = true) ||
                text.contains("giro cerrado a la derecha", ignoreCase = true) -> R.drawable.ic_turn_sharp_right
        text.contains("izquierda", ignoreCase = true) -> R.drawable.ic_turn_left
        text.contains("derecha", ignoreCase = true) -> R.drawable.ic_turn_right
        text.contains("llegando", ignoreCase = true) -> R.drawable.ic_turn_arriving
        else -> R.drawable.ic_turn_straight
    }
}

private fun formatRouteDistance(meters: Float): String {
    return if (meters >= 950f) {
        String.format(java.util.Locale.US, "%.1f km", meters / 1000f)
    } else {
        "${((meters / 10f).toInt() * 10).coerceAtLeast(10)} m"
    }
}

private fun formatLapTime(ms: Long): String {
    val minutes = ms / 60_000
    val seconds = (ms % 60_000) / 1000
    val centis = (ms % 1000) / 10
    return "%d:%02d.%02d".format(minutes, seconds, centis)
}
