package com.example.map

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.telemetry.TelemetryManager
import com.example.telemetry.TelemetryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class MapTile(val z: Int, val x: Int, val y: Int)

@Composable
fun ForzaMapView(
    telemetryState: TelemetryState,
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    autoCenter: Boolean,
    onManualPan: () -> Unit,
    isCalibrationMode: Boolean = false,
    onMapTap: ((pixelX: Double, pixelY: Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val composableScope = rememberCoroutineScope()
    val imageLoader = remember { ImageLoader(context) }
    
    // In-memory web-mercator tile cache
    val tileCache = remember {
        val maxMemoryKB = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        val cacheSizeKB = (maxMemoryKB / 8).coerceAtMost(65_536)
        object : LruCache<String, ImageBitmap>(cacheSizeKB) {
            override fun sizeOf(key: String, value: ImageBitmap): Int {
                return (256 * 256 * 4) / 1024
            }
        }
    }
    var tileCacheVersion by remember { mutableStateOf(0) }
    
    // Breadcrumbs path history
    val breadcrumbs = remember { mutableStateOf<List<Offset>>(emptyList()) }
    
    // Live tile URL configuration
    val tileUrlPattern by TelemetryManager.tileUrl.collectAsState(
        initial = "https://basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png"
    )

    val activeRoute by NavigationManager.activeRoute.collectAsState(initial = emptyList())
    val carPointerStyle by TelemetryManager.carPointerStyle.collectAsState(initial = 0)

    // Current calibrated Lat/Lng of character
    val carLatLng = remember(telemetryState.posX, telemetryState.posZ) {
        CoordinateCalibration.gameToLatLng(telemetryState.posX, telemetryState.posZ)
    }

    var manualOffset by remember { mutableStateOf(Offset.Zero) }

    // Reset manual offset when auto-centering is re-enabled or car relocates
    LaunchedEffect(autoCenter, carLatLng) {
        if (autoCenter) {
            manualOffset = Offset.Zero
        }
    }

    // Capture breadcrumb points
    LaunchedEffect(carLatLng) {
        if (telemetryState.isActive && (telemetryState.posX != 0f || telemetryState.posZ != 0f)) {
            val list = breadcrumbs.value.toMutableList()
            val pt = Offset(telemetryState.posX, telemetryState.posZ)
            if (list.isEmpty() || list.last().minus(pt).getDistance() > 5f) {
                list.add(pt)
                if (list.size > 200) {
                    list.removeAt(0)
                }
                breadcrumbs.value = list
            }
        }
    }

    // Convert flat pixel coordinates (lng=pixelX, lat=pixelY at zoom 14) to tile fractional indices at configured zoom level z
    fun getTileFractionX(lng: Double, z: Int): Double {
        return (lng * java.lang.Math.pow(2.0, (z - 14).toDouble())) / 256.0
    }

    fun getTileFractionY(lat: Double, z: Int): Double {
        return (lat * java.lang.Math.pow(2.0, (z - 14).toDouble())) / 256.0
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        
        // Target map center
        val centerLat = carLatLng.first
        val centerLng = carLatLng.second

        val maxNativeZoom = 14
        val effectiveZoom = if (zoom > maxNativeZoom) maxNativeZoom else zoom.toInt()
        val zoomDiff = zoom - effectiveZoom
        val scaleFactor = java.lang.Math.pow(2.0, zoomDiff.toDouble())
        val renderTileSize = (256.0 * scaleFactor).toFloat()

        val centerFractionX = getTileFractionX(centerLng, effectiveZoom)
        val centerFractionY = getTileFractionY(centerLat, effectiveZoom)

        // Calculate tile range to load and render around the center
        val visibleTiles = remember(centerFractionX, centerFractionY, effectiveZoom, width, height, renderTileSize) {
            val list = mutableListOf<MapTile>()
            val maxTilesH = (width / renderTileSize).toInt() + 3
            val maxTilesV = (height / renderTileSize).toInt() + 3
            
            val centerXInt = centerFractionX.toInt()
            val centerYInt = centerFractionY.toInt()

            for (dx in -maxTilesH / 2..maxTilesH / 2) {
                for (dy in -maxTilesV / 2..maxTilesV / 2) {
                    val tx = centerXInt + dx
                    val ty = centerYInt + dy
                    if (tx >= 0 && ty >= 0) {
                        list.add(MapTile(effectiveZoom, tx, ty))
                    }
                }
            }
            list
        }

        // Asynchronously load tiles that are currently visible
        LaunchedEffect(visibleTiles, tileUrlPattern) {
            visibleTiles.forEach { tile ->
                val key = "${tile.z}_${tile.x}_${tile.y}"
                if (tileCache.get(key) == null) {
                    val url = tileUrlPattern
                        .replace("{z}", tile.z.toString())
                        .replace("{x}", tile.x.toString())
                        .replace("{y}", tile.y.toString())

                    composableScope.launch(Dispatchers.IO) {
                        try {
                            val request = ImageRequest.Builder(context)
                                .data(url)
                                .allowHardware(false)
                                .bitmapConfig(Bitmap.Config.ARGB_8888)
                                .build()
                            val result = (imageLoader.execute(request) as? SuccessResult)?.drawable
                            if (result is BitmapDrawable) {
                                val bitmap = result.bitmap.asImageBitmap()
                                withContext(Dispatchers.Main) {
                                    tileCache.put(key, bitmap)
                                    tileCacheVersion++
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
        }

        key(tileCacheVersion) {
            val cx = width / 2f + manualOffset.x
            val centerYOffset = if (autoCenter) -height * 0.15f else 0f
            val cy = height / 2f + manualOffset.y + centerYOffset
            val rotationDegrees = telemetryState.yaw * (180f / Math.PI.toFloat())
            val carScreenOffset = Offset(cx, cy)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF121212))
                    .pointerInput(autoCenter, isCalibrationMode, zoom, centerFractionX, centerFractionY, renderTileSize) {
                        if (isCalibrationMode) {
                            detectTapGestures { offset ->
                                val unrotated = rotateAround(offset, carScreenOffset, rotationDegrees)
                                val tapFractionX = centerFractionX + (unrotated.x - cx) / renderTileSize
                                val tapFractionY = centerFractionY + (unrotated.y - cy) / renderTileSize
                                val pixelScale = java.lang.Math.pow(2.0, (effectiveZoom - 14).toDouble())
                                onMapTap?.invoke(
                                    tapFractionX * 256.0 / pixelScale,
                                    tapFractionY * 256.0 / pixelScale
                                )
                            }
                        } else {
                            detectTransformGestures { _, pan, zoomMultiplier, _ ->
                                if (autoCenter) {
                                    onManualPan()
                                }
                                manualOffset += pan
                                val newZoom = (zoom * zoomMultiplier).coerceIn(11f, 18f)
                                onZoomChange(newZoom)
                            }
                        }
                    }
            ) {

                // Helper to translate Game XZ coordinate to screen offsets
                fun gameCoordsToScreenOffset(gx: Float, gz: Float): Offset {
                    val targetLatLng = CoordinateCalibration.gameToLatLng(gx, gz)
                    val tFractionX = getTileFractionX(targetLatLng.second, effectiveZoom)
                    val tFractionY = getTileFractionY(targetLatLng.first, effectiveZoom)

                    val dx = (tFractionX - centerFractionX).toFloat() * renderTileSize
                    val dy = (tFractionY - centerFractionY).toFloat() * renderTileSize

                    return Offset(cx + dx, cy + dy)
                }

                val actualCarScreenOffset = if (autoCenter) Offset(cx, cy) else gameCoordsToScreenOffset(telemetryState.posX, telemetryState.posZ)

                // Rotate the entire map around the car position for a "Heading Up" view
                rotate(degrees = -rotationDegrees, pivot = actualCarScreenOffset) {
                // 1. Draw grid backdrop (cyber sci-fi atmospheric effect if offline or grid fallback)
                val gridSpacing = 64f
                val startX = (manualOffset.x % gridSpacing)
                val startY = (manualOffset.y % gridSpacing)
                
                for (x in 0..(width / gridSpacing).toInt() + 1) {
                    val px = startX + x * gridSpacing
                    drawLine(
                        color = Color(0xFF49454F).copy(alpha = 0.25f),
                        start = Offset(px, 0f),
                        end = Offset(px, height),
                        strokeWidth = 1f
                    )
                }
                for (y in 0..(height / gridSpacing).toInt() + 1) {
                    val py = startY + y * gridSpacing
                    drawLine(
                        color = Color(0xFF49454F).copy(alpha = 0.25f),
                        start = Offset(0f, py),
                        end = Offset(width, py),
                        strokeWidth = 1f
                    )
                }

                // 2. Draw map tiles
                val size = renderTileSize.roundToInt()
                val centerXInt = centerFractionX.toInt()
                val centerYInt = centerFractionY.toInt()

                val centerTileTx = (cx + (centerXInt - centerFractionX).toFloat() * renderTileSize).roundToInt()
                val centerTileTy = (cy + (centerYInt - centerFractionY).toFloat() * renderTileSize).roundToInt()

                visibleTiles.forEach { tile ->
                    val key = "${tile.z}_${tile.x}_${tile.y}"
                    val keyBitmap = tileCache.get(key)

                    val tx = centerTileTx + (tile.x - centerXInt) * size
                    val ty = centerTileTy + (tile.y - centerYInt) * size

                    if (keyBitmap != null) {
                        drawImage(
                            image = keyBitmap,
                            dstOffset = androidx.compose.ui.unit.IntOffset(tx, ty),
                            dstSize = androidx.compose.ui.unit.IntSize(size, size),
                            alpha = 1.0f
                        )
                    } else {
                        // Draw clean dark themed placeholder for loading state
                        drawRect(
                            color = Color(0xFF1C1B1F),
                            topLeft = Offset(tx.toFloat(), ty.toFloat()),
                            size = Size(size.toFloat(), size.toFloat())
                        )
                    }
                }

                // 3. Draw Breadcrumbs (vector history route with glowing cyber gradient)
                if (breadcrumbs.value.size > 1) {
                    val routePath = Path()
                    var first = true
                    breadcrumbs.value.forEach { pt ->
                        val sPt = gameCoordsToScreenOffset(pt.x, pt.y)
                        if (first) {
                            routePath.moveTo(sPt.x, sPt.y)
                            first = false
                        } else {
                            routePath.lineTo(sPt.x, sPt.y)
                        }
                    }
                    drawPath(
                        path = routePath,
                        color = Color(0xFFD0BCFF).copy(alpha = 0.7f),
                        style = Stroke(width = 8f)
                    )
                }

                // 3b. Draw Active Navigation Route Line (Google Maps blue route)
                if (activeRoute.size > 1) {
                    val navPath = Path()
                    var first = true
                    activeRoute.forEach { node ->
                        val sPt = gameCoordsToScreenOffset(node.x, node.z)
                        if (first) {
                            navPath.moveTo(sPt.x, sPt.y)
                            first = false
                        } else {
                            navPath.lineTo(sPt.x, sPt.y)
                        }
                    }
                    drawPath(
                        path = navPath,
                        color = Color(0xFF0B84FF),
                        style = Stroke(
                            width = 8f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                        )
                    )
                }
                }

                // 4. Draw player car pointer pointing straight UP (no rotation needed relative to screen)
                when (carPointerStyle) {
                1 -> {
                    // Deportivo (Sports Car outline)
                    val bodyPath = Path().apply {
                        val cx = actualCarScreenOffset.x
                        val cy = actualCarScreenOffset.y
                        moveTo(cx, cy - 24f)
                        lineTo(cx + 8f, cy - 20f)
                        lineTo(cx + 12f, cy - 14f)
                        lineTo(cx + 12f, cy - 8f)
                        lineTo(cx + 9f, cy - 4f)
                        lineTo(cx + 13f, cy + 6f)
                        lineTo(cx + 13f, cy + 14f)
                        lineTo(cx + 10f, cy + 18f)
                        lineTo(cx + 6f, cy + 16f)
                        lineTo(cx, cy + 18f)
                        lineTo(cx - 6f, cy + 16f)
                        lineTo(cx - 10f, cy + 18f)
                        lineTo(cx - 13f, cy + 14f)
                        lineTo(cx - 13f, cy + 6f)
                        lineTo(cx - 9f, cy - 4f)
                        lineTo(cx - 12f, cy - 8f)
                        lineTo(cx - 12f, cy - 14f)
                        lineTo(cx - 8f, cy - 20f)
                        close()
                    }
                    val windshieldPath = Path().apply {
                        val cx = actualCarScreenOffset.x
                        val cy = actualCarScreenOffset.y
                        moveTo(cx - 5f, cy - 6f)
                        lineTo(cx + 5f, cy - 6f)
                        lineTo(cx + 4f, cy - 12f)
                        lineTo(cx - 4f, cy - 12f)
                        close()
                    }
                    val rearWindowPath = Path().apply {
                        val cx = actualCarScreenOffset.x
                        val cy = actualCarScreenOffset.y
                        moveTo(cx - 5f, cy + 4f)
                        lineTo(cx + 5f, cy + 4f)
                        lineTo(cx + 4f, cy + 10f)
                        lineTo(cx - 4f, cy + 10f)
                        close()
                    }
                    // Glow
                    drawPath(
                        path = bodyPath,
                        color = Color(0xFFFF497B).copy(alpha = 0.3f),
                        style = Stroke(width = 12f)
                    )
                    // Body
                    drawPath(
                        path = bodyPath,
                        color = Color(0xFFFF497B)
                    )
                    // Windows
                    drawPath(
                        path = windshieldPath,
                        color = Color(0xFF121212)
                    )
                    drawPath(
                        path = rearWindowPath,
                        color = Color(0xFF121212)
                    )
                }
                2 -> {
                    // Todoterreno (SUV/4x4 outline)
                    val bodyPath = Path().apply {
                        val cx = actualCarScreenOffset.x
                        val cy = actualCarScreenOffset.y
                        moveTo(cx - 9f, cy - 24f)
                        lineTo(cx + 9f, cy - 24f)
                        lineTo(cx + 12f, cy - 20f)
                        lineTo(cx + 12f, cy - 10f)
                        lineTo(cx + 11f, cy - 6f)
                        lineTo(cx + 13f, cy + 4f)
                        lineTo(cx + 13f, cy + 14f)
                        lineTo(cx + 10f, cy + 18f)
                        lineTo(cx + 4f, cy + 18f)
                        lineTo(cx + 4f, cy + 22f)
                        lineTo(cx - 4f, cy + 22f)
                        lineTo(cx - 4f, cy + 18f)
                        lineTo(cx - 10f, cy + 18f)
                        lineTo(cx - 13f, cy + 14f)
                        lineTo(cx - 13f, cy + 4f)
                        lineTo(cx - 11f, cy - 6f)
                        lineTo(cx - 12f, cy - 10f)
                        lineTo(cx - 12f, cy - 20f)
                        close()
                    }
                    val windshieldPath = Path().apply {
                        val cx = actualCarScreenOffset.x
                        val cy = actualCarScreenOffset.y
                        moveTo(cx - 7f, cy - 8f)
                        lineTo(cx + 7f, cy - 8f)
                        lineTo(cx + 6f, cy - 13f)
                        lineTo(cx - 6f, cy - 13f)
                        close()
                    }
                    val roofRackPath = Path().apply {
                        val cx = actualCarScreenOffset.x
                        val cy = actualCarScreenOffset.y
                        moveTo(cx - 6f, cy - 3f)
                        lineTo(cx + 6f, cy - 3f)
                        lineTo(cx + 6f, cy + 10f)
                        lineTo(cx - 6f, cy + 10f)
                        close()
                    }
                    // Glow
                    drawPath(
                        path = bodyPath,
                        color = Color(0xFF8AB4F8).copy(alpha = 0.3f),
                        style = Stroke(width = 12f)
                    )
                    // Body
                    drawPath(
                        path = bodyPath,
                        color = Color(0xFF8AB4F8)
                    )
                    // Windshield
                    drawPath(
                        path = windshieldPath,
                        color = Color(0xFF121212)
                    )
                    // Roof rack
                    drawPath(
                        path = roofRackPath,
                        color = Color(0xFF1C1B1F),
                        style = Stroke(width = 2f)
                    )
                }
                else -> {
                    // Standard Flecha (arrowPath)
                    val arrowPath = Path().apply {
                        moveTo(actualCarScreenOffset.x, actualCarScreenOffset.y - 24f)
                        lineTo(actualCarScreenOffset.x - 16f, actualCarScreenOffset.y + 16f)
                        lineTo(actualCarScreenOffset.x, actualCarScreenOffset.y + 6f)
                        lineTo(actualCarScreenOffset.x + 16f, actualCarScreenOffset.y + 16f)
                        close()
                    }
                    
                    // Neon glow effect (M3 brutalist cyber styling)
                    drawPath(
                        path = arrowPath,
                        color = Color(0xFFD0BCFF).copy(alpha = 0.3f),
                        style = Stroke(width = 12f)
                    )
                    drawPath(
                        path = arrowPath,
                        color = Color(0xFFD0BCFF)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 4f,
                        center = actualCarScreenOffset
                    )
                }
            }
        }
        }
    }
}

private fun rotateAround(point: Offset, pivot: Offset, degrees: Float): Offset {
    val radians = degrees * (Math.PI.toFloat() / 180f)
    val dx = point.x - pivot.x
    val dy = point.y - pivot.y
    val c = cos(radians)
    val s = sin(radians)
    return Offset(
        x = pivot.x + dx * c - dy * s,
        y = pivot.y + dx * s + dy * c,
    )
}
