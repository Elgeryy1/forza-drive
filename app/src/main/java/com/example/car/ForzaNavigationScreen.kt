package com.example.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.Surface
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.map.CoordinateCalibration
import com.example.map.NavigationManager
import com.example.telemetry.TelemetryManager
import com.example.telemetry.TelemetryState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

class ForzaNavigationScreen(carContext: CarContext) : Screen(carContext), SurfaceCallback {

    private val screenScope = CoroutineScope(Dispatchers.Main)
    private var updateJob: Job? = null
    private var surface: Surface? = null
    private var visibleArea: Rect? = null

    private var currentZoom = 16.8f
    private var targetZoom = 16.8f
    private var autoZoom = true
    private val breadcrumbs = mutableListOf<android.graphics.PointF>()

    // Coil ImageLoader and Tile Cache for Android Auto rendering
    private val imageLoader = ImageLoader(carContext)
    private val tileCache = ConcurrentHashMap<String, Bitmap>()
    private val loadingTiles = ConcurrentHashMap.newKeySet<String>()

    private data class CarMapTile(val z: Int, val x: Int, val y: Int)

    init {
        // Register surface callback to start drawing when car screen is ready
        carContext.getCarService(androidx.car.app.AppManager::class.java)
            .setSurfaceCallback(this)
    }

    override fun onGetTemplate(): Template {
        // Build the AA navigation template with customizable Action Strips
        val actionStripBuilder = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle("+")
                    .setOnClickListener {
                        autoZoom = false
                        if (targetZoom < 19f) {
                            targetZoom = (targetZoom + 0.6f).coerceAtMost(19f)
                            checkAnimation()
                            invalidate()
                        }
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("-")
                    .setOnClickListener {
                        autoZoom = false
                        if (targetZoom > 13f) {
                            targetZoom = (targetZoom - 0.6f).coerceAtLeast(13f)
                            checkAnimation()
                            invalidate()
                        }
                    }
                    .build()
            )

        if (!autoZoom) {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Auto")
                    .setOnClickListener {
                        autoZoom = true
                        checkAnimation()
                        invalidate()
                    }
                    .build()
            )
        }

        return NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())
            .build()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        surface = surfaceContainer.surface
        drawOnCarScreen(lastState)
        startDrawLoop()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        surface = null
        stopDrawLoop()
    }

    override fun onVisibleAreaChanged(area: Rect) {
        visibleArea = area
        drawOnCarScreen(lastState)
        invalidate()
    }

    private var lastState: TelemetryState = TelemetryState()
    private var isAnimating = false
    private var rpmFlickerAlpha = 1.0f
    private var rpmFlickerDir = -1f
    private var speedColorFraction = 0f
    private var smoothGX = 0f
    private var smoothGY = 0f
    private var smoothGZ = 0f
    private val density = carContext.resources.displayMetrics.density

    private fun checkAnimation() {
        if (isAnimating) return
        if (kotlin.math.abs(targetZoom - currentZoom) > 0.005f) {
            isAnimating = true
            screenScope.launch {
                val smoothingFactor = 0.015f
                while (kotlin.math.abs(targetZoom - currentZoom) > 0.005f) {
                    currentZoom = currentZoom + smoothingFactor * (targetZoom - currentZoom)
                    drawOnCarScreen(lastState)
                    kotlinx.coroutines.delay(16)
                }
                currentZoom = targetZoom
                drawOnCarScreen(lastState)
                isAnimating = false
            }
        }
    }

    private fun updateAnimations(state: TelemetryState, deltaMs: Long = 16L) {
        val rpmPct = if (state.maxRpm > state.idleRpm) {
            ((state.rpm - state.idleRpm) / (state.maxRpm - state.idleRpm)).coerceIn(0f, 1f)
        } else {
            0f
        }
        if (rpmPct > 0.9f) {
            val step = deltaMs / 80f
            rpmFlickerAlpha += rpmFlickerDir * step
            if (rpmFlickerAlpha <= 0.7f) {
                rpmFlickerAlpha = 0.7f
                rpmFlickerDir = 1f
            }
            if (rpmFlickerAlpha >= 1.0f) {
                rpmFlickerAlpha = 1.0f
                rpmFlickerDir = -1f
            }
        } else {
            rpmFlickerAlpha = 1.0f
        }

        val target = if (state.speedKmh >= 200f) 1f else 0f
        val step = deltaMs / 200f
        speedColorFraction = (speedColorFraction + if (target > speedColorFraction) step else -step).coerceIn(0f, 1f)
        smoothGX += (state.accelX - smoothGX) * 0.15f
        smoothGY += (state.accelY - smoothGY) * 0.15f
        smoothGZ += (state.accelZ - smoothGZ) * 0.15f
    }

    private fun startDrawLoop() {
        stopDrawLoop()
        updateJob = screenScope.launch {
            // Collect live stream and repaint the car dashboard on canvas
            TelemetryManager.state.collect { state ->
                lastState = state
                if (autoZoom) {
                    val speed = state.speedKmh
                    targetZoom = when {
                        speed < 60f -> 17.4f
                        speed < 180f -> 17.4f - ((speed - 60f) / 120f) * 0.9f
                        else -> (16.5f - ((speed - 180f) / 180f) * 0.7f).coerceAtLeast(15.8f)
                    }
                }
                if (kotlin.math.abs(targetZoom - currentZoom) > 0.005f) {
                    checkAnimation()
                } else {
                    currentZoom = targetZoom
                    drawOnCarScreen(state)
                }
            }
        }
    }

    private fun stopDrawLoop() {
        updateJob?.cancel()
        updateJob = null
    }

    private fun getTileFractionX(lng: Double, z: Int): Double {
        return (lng * java.lang.Math.pow(2.0, (z - 14).toDouble())) / 256.0
    }

    private fun getTileFractionY(lat: Double, z: Int): Double {
        return (lat * java.lang.Math.pow(2.0, (z - 14).toDouble())) / 256.0
    }

    private fun drawOnCarScreen(state: TelemetryState) {
        val activeSurface = surface ?: return
        if (!activeSurface.isValid) return

        try {
            val canvas = activeSurface.lockCanvas(null) ?: return
            val area = visibleArea ?: Rect(0, 0, canvas.width, canvas.height)
            updateAnimations(state)
            val width = area.width().toFloat()
            val height = area.height().toFloat()
            val cx = area.left + width / 2f
            val cy = area.top + (if (width <= height) height * 0.52f else height * 0.62f)

            // Calibrated location coordinates
            val carLatLng = CoordinateCalibration.gameToLatLng(state.posX, state.posZ)
            val centerLat = carLatLng.first   // pixelY
            val centerLng = carLatLng.second  // pixelX

            val maxNativeZoom = 14
            val effectiveZoom = if (currentZoom > maxNativeZoom) maxNativeZoom else currentZoom.toInt()
            val zoomDiff = currentZoom - effectiveZoom
            val scaleFactor = java.lang.Math.pow(2.0, zoomDiff.toDouble())
            val renderTileSize = (256.0 * scaleFactor).toFloat()

            val centerFractionX = getTileFractionX(centerLng, effectiveZoom)
            val centerFractionY = getTileFractionY(centerLat, effectiveZoom)

            // 1. Gather visible tiles
            val maxTilesH = (width / renderTileSize).toInt() + 3
            val maxTilesV = (height / renderTileSize).toInt() + 3
            
            val centerXInt = centerFractionX.toInt()
            val centerYInt = centerFractionY.toInt()

            val visibleTiles = mutableListOf<CarMapTile>()
            for (dx in -maxTilesH / 2..maxTilesH / 2) {
                for (dy in -maxTilesV / 2..maxTilesV / 2) {
                    val tx = centerXInt + dx
                    val ty = centerYInt + dy
                    if (tx >= 0 && ty >= 0) {
                        visibleTiles.add(CarMapTile(effectiveZoom, tx, ty))
                    }
                }
            }

            // 2. Fetch missing tiles asynchronously
            val tileUrlPattern = TelemetryManager.tileUrl.value
            visibleTiles.forEach { tile ->
                val key = "${tile.z}_${tile.x}_${tile.y}"
                val isNew = loadingTiles.add(key)
                if (tileCache.containsKey(key) || !isNew) {
                    if (isNew) {
                        loadingTiles.remove(key)
                    }
                    return@forEach
                }

                screenScope.launch(Dispatchers.IO) {
                    try {
                        val url = tileUrlPattern
                            .replace("{z}", tile.z.toString())
                            .replace("{x}", tile.x.toString())
                            .replace("{y}", tile.y.toString())

                        val request = ImageRequest.Builder(carContext)
                            .data(url)
                            .allowHardware(false)
                            .bitmapConfig(Bitmap.Config.ARGB_8888)
                            .build()
                        val result = (imageLoader.execute(request) as? SuccessResult)?.drawable
                        if (result is BitmapDrawable) {
                            if (tileCache.size > 200) {
                                tileCache.keys.take(50).forEach { tileCache.remove(it) }
                            }
                            tileCache[key] = result.bitmap
                            invalidate()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                        loadingTiles.remove(key)
                    }
                }
            }



            // Helper to translate Game XZ coordinate to screen offsets
            fun gameCoordsToScreenOffset(gx: Float, gz: Float): android.graphics.PointF {
                val targetLatLng = CoordinateCalibration.gameToLatLng(gx, gz)
                val tFractionX = getTileFractionX(targetLatLng.second, effectiveZoom)
                val tFractionY = getTileFractionY(targetLatLng.first, effectiveZoom)

                val dx = (tFractionX - centerFractionX).toFloat() * renderTileSize
                val dy = (tFractionY - centerFractionY).toFloat() * renderTileSize

                return android.graphics.PointF(cx + dx, cy + dy)
            }

            // Store breadcrumb trails
            if (state.isActive && (state.posX != 0f || state.posZ != 0f)) {
                val pt = android.graphics.PointF(state.posX, state.posZ)
                if (breadcrumbs.isEmpty() || distance(breadcrumbs.last(), pt) > 5f) {
                    breadcrumbs.add(pt)
                    if (breadcrumbs.size > 150) {
                        breadcrumbs.removeAt(0)
                    }
                }
            }

            val headingDegrees = state.yaw * (180f / Math.PI.toFloat())

            val bgCx = area.exactCenterX()
            val bgCy = area.exactCenterY()
            val bgRadius = maxOf(area.width(), area.height()).toFloat()
            val bgGradient = android.graphics.RadialGradient(
                bgCx,
                bgCy,
                bgRadius,
                intArrayOf(AndroidColor.parseColor("#0A0F1E"), AndroidColor.parseColor("#060B14")),
                null,
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(area, Paint().apply { shader = bgGradient })

            // Save canvas to apply rotation to the map elements only (tiles + breadcrumbs)
            canvas.save()
            canvas.rotate(-headingDegrees, cx, cy)

            // 4. Render map tiles on AA screen (inside rotated canvas)
            val size = renderTileSize.roundToInt()
            val centerTileTx = (cx + (centerXInt - centerFractionX).toFloat() * renderTileSize).roundToInt()
            val centerTileTy = (cy + (centerYInt - centerFractionY).toFloat() * renderTileSize).roundToInt()

            val srcRect = Rect(0, 0, 256, 256)
            visibleTiles.forEach { tile ->
                val key = "${tile.z}_${tile.x}_${tile.y}"
                val bitmap = tileCache[key]

                val tx = centerTileTx + (tile.x - centerXInt) * size
                val ty = centerTileTy + (tile.y - centerYInt) * size
                val destRect = Rect(tx, ty, tx + size, ty + size)

                if (bitmap != null) {
                    canvas.drawBitmap(bitmap, srcRect, destRect, null)
                } else {
                    val placeholderPaint = Paint().apply {
                        color = AndroidColor.parseColor("#1C1B1F")
                    }
                    canvas.drawRect(
                        tx.toFloat(),
                        ty.toFloat(),
                        (tx + size).toFloat(),
                        (ty + size).toFloat(),
                        placeholderPaint
                    )
                }
            }

            // 5. Draw breadcrumbs path trail (inside rotated canvas)
            if (breadcrumbs.size > 1) {
                val neonPaint = Paint().apply {
                    color = AndroidColor.argb(120, 0, 229, 255)
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                    isAntiAlias = true
                    strokeCap = Paint.Cap.ROUND
                }
                val path = Path()
                var first = true
                breadcrumbs.forEach { pt ->
                    val sPt = gameCoordsToScreenOffset(pt.x, pt.y)
                    if (first) {
                        path.moveTo(sPt.x, sPt.y)
                        first = false
                    } else {
                        path.lineTo(sPt.x, sPt.y)
                    }
                }
                canvas.drawPath(path, neonPaint)
            }

            // 5b. Draw active route navigation path (inside rotated canvas)
            val activeRoute = NavigationManager.activeRoute.value
            if (activeRoute.size > 1) {
                val path = Path()
                var first = true
                activeRoute.forEach { node ->
                    val sPt = gameCoordsToScreenOffset(node.x, node.z)
                    if (first) {
                        path.moveTo(sPt.x, sPt.y)
                        first = false
                    } else {
                        path.lineTo(sPt.x, sPt.y)
                    }
                }
                canvas.drawPath(path, Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 22f
                    color = AndroidColor.argb(60, 11, 132, 255)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
                canvas.drawPath(path, Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 16f
                    color = AndroidColor.argb(150, 0, 0, 0)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
                canvas.drawPath(path, Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 10f
                    color = AndroidColor.parseColor("#0B84FF")
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
            }

            // Restore canvas rotation so player arrow and UI overlays remain upright
            canvas.restore()

            val vigRadius = minOf(area.width(), area.height()) * 0.7f
            val vigGradient = android.graphics.RadialGradient(
                area.exactCenterX(),
                area.exactCenterY(),
                vigRadius,
                intArrayOf(AndroidColor.TRANSPARENT, AndroidColor.argb(160, 6, 11, 20)),
                null,
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(area, Paint().apply { shader = vigGradient })

            canvas.drawCircle(cx, cy + 2f, 38f * density, Paint().apply {
                isAntiAlias = true
                color = AndroidColor.argb(100, 0, 229, 255)
            })

            val pointerStyle = TelemetryManager.carPointerStyle.value
            val bodyPath = Path()
            val windshieldPath = Path()
            val extraPath = Path() // For rear window (sports car) or roof rack (SUV)
            var hasExtraOutline = false

            when (pointerStyle) {
                1 -> {
                    // Deportivo (Sports Car)
                    bodyPath.apply {
                        moveTo(cx, cy - 42f)
                        lineTo(cx + 14f, cy - 35f)
                        lineTo(cx + 20f, cy - 24f)
                        lineTo(cx + 20f, cy - 14f)
                        lineTo(cx + 15f, cy - 7f)
                        lineTo(cx + 22f, cy + 10f)
                        lineTo(cx + 22f, cy + 24f)
                        lineTo(cx + 17f, cy + 30f)
                        lineTo(cx + 10f, cy + 27f)
                        lineTo(cx, cy + 30f)
                        lineTo(cx - 10f, cy + 27f)
                        lineTo(cx - 17f, cy + 30f)
                        lineTo(cx - 22f, cy + 24f)
                        lineTo(cx - 22f, cy + 10f)
                        lineTo(cx - 15f, cy - 7f)
                        lineTo(cx - 20f, cy - 14f)
                        lineTo(cx - 20f, cy - 24f)
                        lineTo(cx - 14f, cy - 35f)
                        close()
                    }
                    windshieldPath.apply {
                        moveTo(cx - 8f, cy - 10f)
                        lineTo(cx + 8f, cy - 10f)
                        lineTo(cx + 7f, cy - 20f)
                        lineTo(cx - 7f, cy - 20f)
                        close()
                    }
                    extraPath.apply {
                        moveTo(cx - 8f, cy + 7f)
                        lineTo(cx + 8f, cy + 7f)
                        lineTo(cx + 7f, cy + 17f)
                        lineTo(cx - 7f, cy + 17f)
                        close()
                    }
                    hasExtraOutline = false
                }
                2 -> {
                    // Todoterreno (SUV/4x4)
                    bodyPath.apply {
                        moveTo(cx - 15f, cy - 42f)
                        lineTo(cx + 15f, cy - 42f)
                        lineTo(cx + 20f, cy - 35f)
                        lineTo(cx + 20f, cy - 18f)
                        lineTo(cx + 18f, cy - 10f)
                        lineTo(cx + 22f, cy + 7f)
                        lineTo(cx + 22f, cy + 24f)
                        lineTo(cx + 17f, cy + 30f)
                        lineTo(cx + 7f, cy + 30f)
                        lineTo(cx + 7f, cy + 37f)
                        lineTo(cx - 7f, cy + 37f)
                        lineTo(cx - 7f, cy + 30f)
                        lineTo(cx - 17f, cy + 30f)
                        lineTo(cx - 22f, cy + 24f)
                        lineTo(cx - 22f, cy + 7f)
                        lineTo(cx - 18f, cy - 10f)
                        lineTo(cx - 20f, cy - 18f)
                        lineTo(cx - 20f, cy - 35f)
                        close()
                    }
                    windshieldPath.apply {
                        moveTo(cx - 12f, cy - 14f)
                        lineTo(cx + 12f, cy - 14f)
                        lineTo(cx + 10f, cy - 22f)
                        lineTo(cx - 10f, cy - 22f)
                        close()
                    }
                    extraPath.apply {
                        moveTo(cx - 10f, cy - 5f)
                        lineTo(cx + 10f, cy - 5f)
                        lineTo(cx + 10f, cy + 17f)
                        lineTo(cx - 10f, cy + 17f)
                        close()
                    }
                    hasExtraOutline = true
                }
                else -> {
                    // Standard Arrow
                    bodyPath.apply {
                        moveTo(cx, cy - 42f)
                        lineTo(cx - 25f, cy + 28f)
                        lineTo(cx, cy + 15f)
                        lineTo(cx + 25f, cy + 28f)
                        close()
                    }
                }
            }

            canvas.drawPath(bodyPath, Paint().apply {
                isAntiAlias = true
                color = AndroidColor.WHITE
            })
            canvas.drawPath(bodyPath, Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 2.5f * density
                color = AndroidColor.parseColor("#00E5FF")
            })

            // Draw windshield/rear/roof details
            if (pointerStyle == 1 || pointerStyle == 2) {
                val detailPaint = Paint().apply {
                    color = AndroidColor.parseColor("#121212")
                    style = Paint.Style.FILL
                    isAntiAlias = true
                }
                canvas.drawPath(windshieldPath, detailPaint)
                
                if (hasExtraOutline) {
                    val roofPaint = Paint().apply {
                        color = AndroidColor.parseColor("#1C1B1F")
                        style = Paint.Style.STROKE
                        strokeWidth = 3f
                        isAntiAlias = true
                    }
                    canvas.drawPath(extraPath, roofPaint)
                } else {
                    canvas.drawPath(extraPath, detailPaint)
                }
            } else {
                canvas.drawCircle(cx, cy + 2f, 7f, Paint().apply {
                    color = AndroidColor.WHITE
                    style = Paint.Style.FILL
                    isAntiAlias = true
                })
            }

            val destination = NavigationManager.destination.value
            val currentInstruction = NavigationManager.currentInstruction.value
            val distanceToDestination = NavigationManager.distanceToDestination.value

            drawRacingHud(
                canvas = canvas,
                state = state,
                area = area,
                destinationName = destination?.name,
                instruction = currentInstruction,
                distanceToDestination = distanceToDestination
            )

            activeSurface.unlockCanvasAndPost(canvas)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun distance(p1: android.graphics.PointF, p2: android.graphics.PointF): Float {
        val dx = p1.x - p2.x
        val dy = p1.y - p2.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun drawRacingHud(
        canvas: Canvas,
        state: TelemetryState,
        area: Rect,
        destinationName: String?,
        instruction: String,
        distanceToDestination: Float
    ) {
        val w = area.width().toFloat()
        val h = area.height().toFloat()
        val isNarrow = w < 600f

        val dividerY = area.top + h * 0.65f
        canvas.drawLine(
            area.left.toFloat(),
            dividerY,
            area.right.toFloat(),
            dividerY,
            Paint().apply {
                color = AndroidColor.argb(60, 0, 229, 255)
                strokeWidth = density
            }
        )

        if (destinationName != null || instruction.isNotEmpty()) {
            val panelL = area.left + w * 0.04f
            val panelT = area.top + h * 0.03f
            val panelW = w * (if (isNarrow) 0.88f else 0.54f)
            val panelH = h * 0.18f
            val rr = 16f * density
            val panelRect = android.graphics.RectF(panelL, panelT, panelL + panelW, panelT + panelH)

            canvas.drawRoundRect(panelRect, rr, rr, Paint().apply {
                isAntiAlias = true
                color = AndroidColor.argb(200, 10, 15, 30)
            })
            canvas.drawRoundRect(panelRect, rr, rr, Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = AndroidColor.argb(80, 0, 229, 255)
            })
            canvas.drawRoundRect(
                android.graphics.RectF(panelL, panelT, panelL + 3f * density, panelT + panelH),
                rr,
                rr,
                Paint().apply {
                    isAntiAlias = true
                    color = AndroidColor.parseColor("#00E5FF")
                }
            )

            val distText = if (distanceToDestination > 0f) {
                String.format(java.util.Locale.US, "%.1f km", distanceToDestination / 1000f)
            } else {
                ""
            }
            canvas.drawText(
                distText,
                panelL + 12f * density,
                panelT + panelH * 0.48f,
                Paint().apply {
                    isAntiAlias = true
                    color = AndroidColor.parseColor("#00E5FF")
                    textSize = panelH * 0.38f
                    letterSpacing = -0.01f
                    typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
                }
            )

            val instrDisplay = destinationName?.let { instruction } ?: "Selecciona destino en el móvil"
            drawFittedText(
                canvas,
                instrDisplay,
                panelL + 12f * density,
                panelT + panelH * 0.80f,
                panelW - 24f * density,
                Paint().apply {
                    isAntiAlias = true
                    color = AndroidColor.WHITE
                    textSize = panelH * 0.24f
                },
                panelH * 0.15f
            )
        }

        val rpmRatio = if (state.maxRpm > state.idleRpm) {
            ((state.rpm - state.idleRpm) / (state.maxRpm - state.idleRpm)).coerceIn(0f, 1f)
        } else {
            0f
        }
        val speed = state.speedKmh.roundToInt()
        val speedTextSz = if (isNarrow) 54f * density else 72f * density
        val speedCx = area.right - w * 0.14f
        val hudMid = dividerY + (area.bottom - dividerY) * 0.42f

        val t = speedColorFraction
        val speedR = 255
        val speedG = (255 * (1f - t) + 59 * t).toInt()
        val speedB = (255 * (1f - t) + 48 * t).toInt()
        canvas.drawText(
            speed.toString(),
            speedCx,
            hudMid + speedTextSz * 0.35f,
            Paint().apply {
                isAntiAlias = true
                color = AndroidColor.rgb(speedR, speedG, speedB)
                textSize = speedTextSz
                letterSpacing = -0.02f
                textAlign = Paint.Align.CENTER
                typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            }
        )
        canvas.drawText(
            "KM/H",
            speedCx,
            hudMid + speedTextSz * 0.72f,
            Paint().apply {
                isAntiAlias = true
                color = AndroidColor.parseColor("#A8B3C2")
                textSize = 16f * density
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.1f
            }
        )

        val gearLabel = state.gearDisplay
        val gearCx = area.left + w * 0.76f
        val gearCy = dividerY + (area.bottom - dividerY) * 0.40f
        val hexR = h * 0.09f
        val hexPath = android.graphics.Path()
        for (i in 0..5) {
            val a = Math.toRadians(60.0 * i - 30.0).toFloat()
            val px = gearCx + hexR * kotlin.math.cos(a)
            val py = gearCy + hexR * kotlin.math.sin(a)
            if (i == 0) hexPath.moveTo(px, py) else hexPath.lineTo(px, py)
        }
        hexPath.close()
        canvas.drawPath(hexPath, Paint().apply {
            isAntiAlias = true
            color = AndroidColor.parseColor("#1A1A2E")
        })
        canvas.drawPath(hexPath, Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            color = AndroidColor.parseColor("#00E5FF")
        })
        val gearTextSz = hexR * 1.1f
        val gearPaint = Paint().apply {
            isAntiAlias = true
            color = AndroidColor.parseColor("#00E5FF")
            textSize = gearTextSz
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
        }
        val tb = android.graphics.Rect()
        gearPaint.getTextBounds(gearLabel, 0, gearLabel.length, tb)
        canvas.drawText(gearLabel, gearCx, gearCy + tb.height() / 2f, gearPaint)

        val totalSegs = 20
        val activeSegs = (rpmRatio * totalSegs).toInt()
        val barL = area.left + w * 0.04f
        val barR = area.right - w * 0.04f
        val barT = area.top + h * 0.88f
        val barBot = area.top + h * 0.96f
        val barW = barR - barL
        val gapPx = 2f * density
        val segW = (barW - gapPx * (totalSegs - 1)) / totalSegs
        val cornerR = 3f * density
        for (i in 0 until totalSegs) {
            val left = barL + i * (segW + gapPx)
            val segRect = android.graphics.RectF(left, barT, left + segW, barBot)
            val baseColor = when {
                i >= 18 -> "#FF3B30"
                i >= 14 -> "#FFD23F"
                else -> "#00E5FF"
            }
            val alpha = when {
                i >= activeSegs -> (255 * 0.12f).toInt()
                rpmRatio > 0.9f && i >= 18 -> (255f * rpmFlickerAlpha).toInt()
                else -> 255
            }
            canvas.drawRoundRect(segRect, cornerR, cornerR, Paint().apply {
                isAntiAlias = true
                color = AndroidColor.parseColor(baseColor)
                this.alpha = alpha
            })
        }

        val nearTrap = NavigationManager.nearSpeedTrap.value
        if (nearTrap != null) {
            val badgeW = w * 0.12f
            val badgeH = h * 0.12f
            val bR = area.right - w * 0.03f
            val bT = area.top + h * 0.03f
            val badgeRect = android.graphics.RectF(bR - badgeW, bT, bR, bT + badgeH)
            val br = 6f * density
            canvas.drawRoundRect(badgeRect, br, br, Paint().apply {
                isAntiAlias = true
                color = AndroidColor.parseColor("#FF3B30")
            })
            canvas.drawRoundRect(badgeRect, br, br, Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = density
                color = AndroidColor.WHITE
            })
            canvas.drawText(
                nearTrap.limitKmh.toString(),
                badgeRect.centerX(),
                badgeRect.centerY() + badgeH * 0.14f,
                Paint().apply {
                    isAntiAlias = true
                    color = AndroidColor.WHITE
                    textSize = badgeH * 0.38f
                    textAlign = Paint.Align.CENTER
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
            )
            canvas.drawText(
                "KM/H",
                badgeRect.centerX(),
                badgeRect.bottom - badgeH * 0.14f,
                Paint().apply {
                    isAntiAlias = true
                    color = AndroidColor.WHITE
                    textSize = badgeH * 0.18f
                    textAlign = Paint.Align.CENTER
                    alpha = 200
                }
            )
        }
    }

    private fun drawTextWithShadow(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) {
        val oldColor = paint.color
        paint.color = AndroidColor.BLACK
        paint.alpha = 180
        canvas.drawText(text, x + 3f, y + 3f, paint)
        paint.color = oldColor
        paint.alpha = 255
        canvas.drawText(text, x, y, paint)
    }

    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        paint: Paint,
        minTextSize: Float
    ) {
        val originalSize = paint.textSize
        while (paint.textSize > minTextSize && paint.measureText(text) > maxWidth) {
            paint.textSize -= 1f
        }
        val fittedText = if (paint.measureText(text) <= maxWidth) {
            text
        } else {
            android.text.TextUtils.ellipsize(
                text,
                android.text.TextPaint(paint),
                maxWidth,
                android.text.TextUtils.TruncateAt.END
            ).toString()
        }
        canvas.drawText(fittedText, x, y, paint)
        paint.textSize = originalSize
    }
}
